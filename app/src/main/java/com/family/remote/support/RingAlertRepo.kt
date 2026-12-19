package com.family.remote.support

import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.ListenerRegistration
import java.util.Date
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await

/**
 * Firestore repository for emergency remote "Find My Device" ring alerts.
 *
 * Security invariants (enforced identically in firestore.rules):
 *  - Only participants of an ACTIVE *family* relationship may ring each other.
 *  - `senderName` carries the sanitized public username only (never raw email).
 *  - Every alert carries a server-bounded expiry (max 2 min) so no phone rings forever.
 *  - Either the target phone owner OR the sender may stop a ringing alert at any time.
 */
const val RING_ALERTS_COLLECTION = "ringAlerts"

class RingAlertException(
    message: String,
    val code: String? = null,
) : Exception(message)

private fun DocumentSnapshot.toRingAlertView(): RingAlertView? {
    val relId = getString("relId") ?: return null
    val senderUid = getString("senderUid") ?: return null
    val targetUid = getString("targetUid") ?: return null
    val status = getString("status") ?: return null
    return RingAlertView(
        id = id,
        relId = relId,
        senderUid = senderUid,
        senderName = UserIdentity.sanitizeCounterpart(raw = getString("senderName").orEmpty(), fallback = ""),
        targetUid = targetUid,
        status = status,
        kind = getString("kind") ?: "family",
        createdAtMillis = getTimestamp("createdAt")?.toDate()?.time ?: 0L,
        expiresAtMillis = getTimestamp("expiresAt")?.toDate()?.time ?: 0L,
        stoppedBy = getString("stoppedBy"),
        stoppedAtMillis = getTimestamp("stoppedAt")?.toDate()?.time ?: 0L,
    )
}

/**
 * Triggers a loud emergency ring alert on the connected family member's device.
 * Fails cleanly with [Result.failure] on invalid state or Firestore errors.
 */
suspend fun triggerRingAlert(
    sender: FirebaseUser,
    rel: RelationshipView,
    senderPublicName: String,
): Result<RingAlertView> {
    if (rel.status != "ACTIVE") {
        return Result.failure(RingAlertException("Relationship is not active", "not_active"))
    }
    if (rel.kind == REL_KIND_GUEST) {
        return Result.failure(RingAlertException("Find My Device is only for family devices", "family_only"))
    }
    val targetUid = when (sender.uid) {
        rel.helperUid -> rel.recipientUid
        rel.recipientUid -> rel.helperUid
        else -> return Result.failure(RingAlertException("Caller is not part of this relationship", "not_participant"))
    }
    if (targetUid.isBlank() || targetUid == sender.uid) {
        return Result.failure(RingAlertException("Invalid target device", "invalid_target"))
    }

    val safeSenderName = UserIdentity.sanitizeCounterpart(raw = senderPublicName, fallback = "Family").take(120)
    try {
        syncServerClockBestEffort(sender.uid)
    } catch (_: Exception) {
    }
    val now: Long = ServerClock.now()
    val expiresMillis = now + RING_MAX_DURATION_MILLIS
    val docRef = Fb.db.collection(RING_ALERTS_COLLECTION).document()
    val payload = hashMapOf<String, Any>(
        "relId" to rel.id,
        "senderUid" to sender.uid,
        "senderName" to safeSenderName,
        "targetUid" to targetUid,
        "status" to "RINGING",
        "kind" to "family",
        "createdAt" to FieldValue.serverTimestamp(),
        "expiresAt" to Timestamp(Date(expiresMillis)),
    )

    return try {
        docRef.set(payload).await()
        Result.success(
            RingAlertView(
                id = docRef.id,
                relId = rel.id,
                senderUid = sender.uid,
                senderName = safeSenderName,
                targetUid = targetUid,
                status = "RINGING",
                kind = "family",
                createdAtMillis = now,
                expiresAtMillis = expiresMillis,
            )
        )
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }
}

/**
 * Stops a ringing alert (callable by either the target phone owner or the sender).
 */
suspend fun stopRingAlert(alertId: String, actorUid: String): Result<Unit> {
    if (alertId.isBlank() || actorUid.isBlank()) return Result.success(Unit)
    return try {
        Fb.db.collection(RING_ALERTS_COLLECTION).document(alertId)
            .update(
                mapOf(
                    "status" to "STOPPED",
                    "stoppedBy" to actorUid,
                    "stoppedAt" to FieldValue.serverTimestamp(),
                )
            )
            .await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }
}

/**
 * Lazily marks a timed-out RINGING alert as EXPIRED.
 */
suspend fun expireRingAlert(alertId: String, actorUid: String): Result<Unit> {
    if (alertId.isBlank() || actorUid.isBlank()) return Result.success(Unit)
    return try {
        Fb.db.collection(RING_ALERTS_COLLECTION).document(alertId)
            .update(
                mapOf(
                    "status" to "EXPIRED",
                    "stoppedBy" to actorUid,
                    "stoppedAt" to FieldValue.serverTimestamp(),
                )
            )
            .await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }
}

/**
 * Watches RINGING alerts targeting [user] (single-field query — zero composite index needed).
 */
fun watchIncomingRingAlerts(
    user: FirebaseUser,
    onUpdate: (List<RingAlertView>) -> Unit,
    onError: (Exception) -> Unit,
): () -> Unit {
    val reg: ListenerRegistration = Fb.db.collection(RING_ALERTS_COLLECTION)
        .whereEqualTo("targetUid", user.uid)
        .addSnapshotListener { snap, err ->
            if (err != null) {
                onError(err)
                return@addSnapshotListener
            }
            val list = snap?.documents
                ?.mapNotNull { it.toRingAlertView() }
                ?.filter { it.status == "RINGING" }
                ?.sortedByDescending { it.createdAtMillis }
                ?: emptyList()
            onUpdate(list)
        }
    return { reg.remove() }
}

/**
 * Watches RINGING alerts sent by [user] so the sender sees live ringing status & stop control.
 */
fun watchOutgoingRingAlerts(
    user: FirebaseUser,
    onUpdate: (List<RingAlertView>) -> Unit,
    onError: (Exception) -> Unit,
): () -> Unit {
    val reg: ListenerRegistration = Fb.db.collection(RING_ALERTS_COLLECTION)
        .whereEqualTo("senderUid", user.uid)
        .addSnapshotListener { snap, err ->
            if (err != null) {
                onError(err)
                return@addSnapshotListener
            }
            val list = snap?.documents
                ?.mapNotNull { it.toRingAlertView() }
                ?.filter { it.status == "RINGING" }
                ?.sortedByDescending { it.createdAtMillis }
                ?: emptyList()
            onUpdate(list)
        }
    return { reg.remove() }
}
