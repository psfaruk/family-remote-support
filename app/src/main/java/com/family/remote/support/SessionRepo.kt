package com.family.remote.support

import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.ListenerRegistration
import java.util.Date
import kotlinx.coroutines.CancellationException

/**
 * Phase 6 — support session data layer.
 *
 * Pairing is only a record; it NEVER grants access. Every act of help needs
 * its own session, and every session needs a fresh, live "yes" from the
 * phone that is being helped:
 *
 *   helper: "Start session"  ->  supportSessions doc (REQUESTED, 2-min answer
 *   deadline)  ->  recipient taps Allow (status ACTIVE for 15 minutes) or
 *   Deny  ->  either side can End early; the session also auto-ends when the
 *   15 minutes pass.
 *
 * The state machine lives in TWO places that must stay in agreement:
 *  - here (client transactions: read -> validate -> write, never write-then-read)
 *  - firestore.rules (the server re-checks every transition and rejects
 *    anything else, including wrong callers, changed field sets and
 *    over-long sessions)
 *
 * Firestore collection: supportSessions
 */

/**
 * M8 (v0.34.0) — user-visible failures carry a stable [code] (+ [args]) so
 * the UI can render them through localizedMessage(context) in the app
 * language; [message] stays the honest English fallback for logs and any
 * caller that has not migrated yet.
 */
class SessionException(
    message: String,
    val code: String? = null,
    val args: List<String> = emptyList()
) : Exception(message)

/**
 * M8 (v0.34.0) — map a SessionException's stable code to the matching
 * values/strings.xml key (app language via the LangPrefBus-wrapped Activity
 * context the UI already holds). Unknown/no code falls back to the raw
 * English message (v0.64: the request-blocked bilingual messages now carry
 * codes of their own and resolve through the 15-locale resources).
 */
fun SessionException.localizedMessage(context: android.content.Context): String {
    val res = when (code) {
        "session_gone" -> R.string.err_session_gone
        "session_unreadable" -> R.string.err_session_unreadable
        "session_unreadable_resend" -> R.string.err_session_unreadable_resend
        "only_recipient_allow" -> R.string.err_only_recipient_allow
        "only_recipient_deny" -> R.string.err_only_recipient_deny
        "only_helper_cancel" -> R.string.err_only_helper_cancel
        "already_answered" -> R.string.err_already_answered
        "already_answered_status" -> R.string.err_already_answered_status
        "session_expired_resend" -> R.string.err_session_expired_resend
        // v0.64 (usability phase 6): the request-blocked bilingual texts.
        "rel_not_yours" -> R.string.err_rel_not_yours
        "guest_one_way" -> R.string.err_guest_one_way
        "open_unreadable" -> R.string.err_open_unreadable
        "ask_waiting" -> R.string.err_ask_waiting
        "session_active_end" -> R.string.err_session_active_end
        "cleanup_retry" -> R.string.err_cleanup_retry
        // Exception.message is nullable (String?) — the honest fallback for
        // code-less messages (bilingual request-blocked text) is safe here.
        else -> return message ?: ""
    }
    return context.getString(res, *args.toTypedArray())
}

internal const val SESSION_COLLECTION = "supportSessions"

/** How long the recipient has to answer an ask before it expires.
 *
 * v0.45.0 (audit P1): 2 → 4 minutes. Two minutes left no room at all for
 * Doze/OEM delivery latency on the recipient's (usually elderly) phone —
 * a kill-push that lands 90 s late left 30 s to answer. Four minutes is
 * still under the rules' hard ceiling (firestore.rules requires
 * respondDeadline < request.time + 5 m) with a full minute of skew +
 * latency headroom. */
const val SESSION_RESPONSE_TTL_MILLIS = 4 * 60 * 1000L
/** How long an ALLOWED session stays active before it auto-ends. */
const val SESSION_ACTIVE_TTL_MILLIS = 15 * 60 * 1000L

/*
 * v0.56.0 (§103): [SessionView], [isStaleOpen] and the STALE_* constants
 * moved to SessionModel.kt (SDK-free, JVM-testable). Same package, so every
 * existing reference keeps compiling unchanged.
 */

private fun DocumentSnapshot.toSessionView(): SessionView? {
    val helperUid = getString("helperUid") ?: return null
    val recipientUid = getString("recipientUid") ?: return null
    return SessionView(
        id = id,
        relId = getString("relId") ?: "",
        helperUid = helperUid,
        helperEmail = getString("helperEmail") ?: "",
        recipientUid = recipientUid,
        recipientEmail = getString("recipientEmail") ?: "",
        recipientDeviceModel = getString("recipientDeviceModel") ?: "",
        status = getString("status") ?: "REQUESTED",
        requestedAtMillis = getTimestamp("requestedAt")?.toDate()?.time ?: 0L,
        respondDeadlineMillis = getTimestamp("respondDeadline")?.toDate()?.time ?: 0L,
        sessionEndsAtMillis = getTimestamp("sessionEndsAt")?.toDate()?.time ?: 0L,
        endedBy = getString("endedBy"),
        kind = getString("kind") ?: "family"
    )
}

/**
 * v0.56.0 (§103): the same cleanup the ask performs, now decided by the
 * HARDENED isStaleOpen (SessionModel.kt): server clock via ServerClock, and
 * a doc whose deadline/end timestamp is missing is stale by its own age
 * instead of being immune forever.
 */

/** One cleanup attempt per stale doc, bounded so a hostile doc set cannot loop. */
private const val STALE_CLEANUP_ROUNDS = 4

/**
 * Asker side: ask permission to start a support session on the paired
 * counterpart's phone. The duplicate-check runs as plain queries (the
 * Android Firestore SDK does not support query reads inside transactions);
 * the write itself is one atomic set whose conditions the security rules
 * re-verify. The UI keeps this action single-shot, so the check + write gap
 * is not a realistic race: only a link participant can start a session.
 *
 * v0.54.0 (worklog §101 — the Owner's "উভয় সাইড থেকে স্ক্রিন শেয়ার ও
 * কন্ট্রোল করা যাবে"): FAMILY links are TWO-WAY. The asker may be the
 * relationship's helper (forward — the original pairing direction) or its
 * recipient (reverse — asking "back"). The ASKER is always the session's
 * helper and the OTHER side its recipient, so grant/deny, screen share and
 * touch control are symmetric by construction downstream. Guest links
 * stay one-way (the guest is by definition the outsider who helps).
 */
suspend fun requestSession(user: FirebaseUser, rel: RelationshipView): SessionView {
    val db = Fb.db
    // ---------- clock (v0.56.0 §103) ----------
    // Every time comparison below (stale cleanup + the deadline write) must
    // run on SERVER time. At process start the offset may still be the raw
    // device clock — a 5–10-min-slow phone then wrote a deadline outside the
    // rules' server window (PERMISSION_DENIED on the ask itself) and saw
    // long-dead asks as "still waiting" forever. The ping is two bounded
    // round-trips, once per process, best effort.
    syncServerClockBestEffort(user.uid)
    // ---------- direction (v0.54.0 §101 — both-ways family) ----------
    val reverse = user.uid == rel.recipientUid && user.uid != rel.helperUid
    if (user.uid != rel.helperUid && user.uid != rel.recipientUid) {
        throw SessionException(
            "This link does not belong to this account. " +
                "(এই লিংকটি এই অ্যাকাউন্টের নয়।)",
            code = "rel_not_yours"
        )
    }
    if (reverse && rel.kind == REL_KIND_GUEST) {
        throw SessionException(
            "Guest links work one way only — the guest asks, the owner allows. " +
                "(গেস্ট লিংক একমুখী — শুধু গেস্টই সেশন চাইতে পারে, মালিক অনুমতি দেন।)",
            code = "guest_one_way"
        )
    }
    val counterpartEmail = if (reverse) rel.helperEmail else rel.recipientEmail
    // ---------- duplicate-check: one open session per pair ----------
    // Each query MUST constrain helperUid or recipientUid to the caller: the
    // security rules can only prove `list` permission for queries that pin
    // one of those roles to request.auth.uid (a bare relId filter proves
    // nothing to the rules engine and would fail with PERMISSION_DENIED
    // even with correct rules).
    //
    // v0.22.0 (Phase 18.1): stale open docs are cleaned here (the same
    // transitions the rules already allow either participant to perform)
    // instead of blocking the ask forever.
    var blockedMessage: String? = null
    var round = 0
    while (round < STALE_CLEANUP_ROUNDS) {
        round += 1
        // v0.54.0 §101: BOTH directions are checked — a reverse ask must
        // never stack on an open forward session (or vice versa): one open
        // session per PAIR, any direction. Each query pins one session
        // role to the caller so the rules can prove `list` permission (a
        // bare relId filter proves nothing — see the note above).
        val openDocs = listOf(
            db.collection(SESSION_COLLECTION)
                .whereEqualTo("relId", rel.id)
                .whereEqualTo("helperUid", user.uid),
            db.collection(SESSION_COLLECTION)
                .whereEqualTo("relId", rel.id)
                .whereEqualTo("recipientUid", user.uid),
        ).flatMap { q ->
            q.whereIn("status", listOf("REQUESTED", "ACTIVE"))
                .limit(10)
                .get()
                .awaitWithTimeout("checking for an open session")
                .documents
        }.distinctBy { it.id }
        if (openDocs.isEmpty()) {
            blockedMessage = null
            break // nothing open — proceed to the write below
        }

        val views = openDocs.mapNotNull { it.toSessionView() }
        if (views.isEmpty()) {
            // Docs exist but are unreadable — do NOT write a duplicate on top.
            blockedMessage = null
            // v0.64 (usability phase 6): the bilingual request-blocked texts
            // now carry stable codes so localizedMessage maps them to
            // resources x15 (en+bn keep the pair by design).
            throw SessionException(
                "An old session record is unreadable — please try again in a moment.",
                code = "open_unreadable"
            )
        }
        // v0.56.0 (§103): SERVER time — the deadlines were written from a
        // server-corrected clock and the rules re-check them server-side;
        // the raw device clock let a slow phone block on a zombie forever.
        val now = ServerClock.now()
        val stale = views.filter { it.isStaleOpen(now) }
        if (stale.isEmpty()) {
            // Genuinely open: a live ask is pending, or a live session runs.
            // Point the Owner at the escape hatch that always exists — the
            // session card's Cancel / End buttons.
            val existing = views.first()
            blockedMessage = null
            if (existing.status == "REQUESTED") {
                throw SessionException(
                    "A request is already waiting for $counterpartEmail — " +
                        "wait for the answer or cancel it from the card below.",
                    code = "ask_waiting",
                    args = listOf(counterpartEmail),
                )
            } else {
                throw SessionException(
                    "A support session is already active with $counterpartEmail — " +
                        "end it from the card below.",
                    code = "session_active_end",
                    args = listOf(counterpartEmail),
                )
            }
        }
        // Clean every stale doc in this batch, then re-check (a cleanup can
        // fail silently when a real grant/deny raced it — the next round's
        // re-query then sees the truth).
        blockedMessage = null
        stale.forEach { s ->
            try {
                if (s.status == "REQUESTED") expireSession(s.id)
                else endSession(s.id, user.uid, byTimeout = true)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // best effort — the UI lazy expiry and the server sweep also
                // perform exactly these transitions
            }
        }
        if (round == STALE_CLEANUP_ROUNDS) {
            // Exhausted: cleanups kept failing (network/rules) — never write
            // a duplicate on top of a half-cleaned set; ask for a retry.
            blockedMessage = null
            throw SessionException(
                "An old session is still being cleaned up — please try again in a moment.",
                code = "cleanup_retry"
            )
        }
    }
    blockedMessage?.let { throw SessionException(it) }

    // ---------- write ----------
    // v0.45.0 (audit P7): the deadline is computed from the SERVER-corrected
    // clock (ServerClock) — a phone whose "Automatic date & time" is off by
    // a few minutes used to push respondDeadline outside the rules' server
    //-time window and the ask write itself failed with PERMISSION_DENIED.
    val deadline = Date(ServerClock.now() + SESSION_RESPONSE_TTL_MILLIS)
    // v0.54.0 §101 — the ask's OWN direction fills the session roles: the
    // asker is the helper, the counterpart the recipient. A reverse ask on
    // a family link therefore produces a session whose recipient is the
    // RELATIONSHIP's helper — every engine/UI surface reads the SESSION's
    // roles, so share/control simply point the other way.
    val sessRecipientUid = if (reverse) rel.helperUid else rel.recipientUid
    val sessRecipientEmail = if (reverse) rel.helperEmail else rel.recipientEmail
    // A reverse ask cannot take the model from the rel doc (that field is
    // the pairing-recipient's phone) — best-effort read of the
    // counterpart's live presence doc instead; any failure degrades
    // honestly to "" (the UIs render without the model chip).
    val sessRecipientModel =
        if (reverse) counterpartDeviceModel(rel.helperUid) else rel.recipientDeviceModel
    val sessKind = if (reverse) REL_KIND_FAMILY else rel.kind
    val ref = db.collection(SESSION_COLLECTION).document()
    ref.set(
        mapOf(
            "relId" to rel.id,
            "helperUid" to user.uid,
            "helperEmail" to (user.email ?: ""),
            "recipientUid" to sessRecipientUid,
            "recipientEmail" to sessRecipientEmail,
            "recipientDeviceModel" to sessRecipientModel,
            "status" to "REQUESTED",
            "kind" to sessKind,
            "requestedAt" to FieldValue.serverTimestamp(),
            "respondDeadline" to Timestamp(deadline),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
    ).awaitWithTimeout("asking for permission to help")
    // v0.45.0 (audit P1) — event-driven push: tell the Worker the moment
    // the ask exists so the recipient's KILLED app still rings. Best effort:
    // the alive-process listener path keeps working regardless.
    SessionPush.notify(ref.id, "asked")
    return SessionView(
        id = ref.id,
        relId = rel.id,
        helperUid = user.uid,
        helperEmail = user.email ?: "",
        recipientUid = sessRecipientUid,
        recipientEmail = sessRecipientEmail,
        recipientDeviceModel = sessRecipientModel,
        status = "REQUESTED",
        requestedAtMillis = System.currentTimeMillis(),
        respondDeadlineMillis = deadline.time,
        sessionEndsAtMillis = 0L,
        endedBy = null,
        kind = sessKind
    )
}

/**
 * Recipient side: allow the ask. One atomic transaction:
 *   read  - the session doc; caller must be the asked recipient, the status
 *           must still be REQUESTED and the 2-minute deadline not passed
 *   write - status ACTIVE with a sessionEndsAt lifetime
 *
 * Phase 10 — a GUEST session can never outlive its guest link's window:
 * when the session kind is guest, the relationship's guestExpiresAt is read
 * in the same transaction and the session end is capped at min(15 min,
 * guest window). The rules re-verify this cap server-side.
 */
suspend fun grantSession(sessionId: String, uid: String): SessionView {
    val db = Fb.db
    // v0.56.0 (§103): the grant writes sessionEndsAt inside the rules'
    // server-time window — make sure the offset is real before trusting it.
    syncServerClockBestEffort(uid)
    val grantResult = db.runTransaction { tx ->
        // ---------- read ----------
        val ref = db.collection(SESSION_COLLECTION).document(sessionId)
        val snap = tx.get(ref)
        if (!snap.exists()) {
            throw SessionException("This request no longer exists.", "session_gone")
        }
        val session = snap.toSessionView()
            ?: throw SessionException(
                "This request is unreadable — ask the helper to resend.",
                "session_unreadable_resend"
            )
        if (session.recipientUid != uid) {
            throw SessionException(
                "Only the phone that was asked can allow this session.",
                "only_recipient_allow"
            )
        }
        if (session.status != "REQUESTED") {
            throw SessionException(
                "This request was already answered (${session.status}).",
                "already_answered_status",
                listOf(session.status)
            )
        }
        // 5 s of grace for small clock skew; the rules re-check with server time.
        // v0.45.0 (audit P7): SERVER-corrected clock (a slow phone used to
        // think a live ask was already expired and refuse to grant).
        if (ServerClock.now() > session.respondDeadlineMillis + 5000) {
            throw SessionException(
                "This request already expired — ask the helper to send a new one.",
                "session_expired_resend"
            )
        }

        // ---------- lifetime: 15 min, capped by a live guest window ----------
        var endsAtMillis = ServerClock.now() + SESSION_ACTIVE_TTL_MILLIS
        if (session.kind == "guest" && session.relId.isNotBlank()) {
            val relSnap = tx.get(
                db.collection(RELATIONSHIP_COLLECTION).document(session.relId)
            )
            val guestEnds = relSnap.getTimestamp("guestExpiresAt")?.toDate()?.time ?: 0L
            if (guestEnds in 1 until endsAtMillis) endsAtMillis = guestEnds
        }
        val endsAt = Timestamp(Date(endsAtMillis))

        // ---------- write ----------
        tx.update(
            ref,
            mapOf(
                "status" to "ACTIVE",
                "respondedAt" to FieldValue.serverTimestamp(),
                "grantedAt" to FieldValue.serverTimestamp(),
                "sessionEndsAt" to endsAt,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )
        session.copy(status = "ACTIVE", sessionEndsAtMillis = endsAt.toDate().time)
    }.awaitWithTimeout("allowing the session")
    // v0.45.0 (audit P1/৪-ক): the helper's app may be CLOSED — push the
    // answer so their tray says "allowed" instead of silence.
    SessionPush.notify(sessionId, "answered")
    return grantResult
}

/** Recipient side: refuse the ask (REQUESTED -> DENIED). */
suspend fun denySession(sessionId: String, uid: String) {
    val db = Fb.db
    db.runTransaction { tx ->
        // ---------- read ----------
        val ref = db.collection(SESSION_COLLECTION).document(sessionId)
        val snap = tx.get(ref)
        if (!snap.exists()) {
            throw SessionException("This request no longer exists.", "session_gone")
        }
        val session = snap.toSessionView()
            ?: throw SessionException("This request is unreadable.", "session_unreadable")
        if (session.recipientUid != uid) {
            throw SessionException(
                "Only the phone that was asked can deny this request.",
                "only_recipient_deny"
            )
        }
        if (session.status != "REQUESTED") {
            throw SessionException("This request was already answered.", "already_answered")
        }

        // ---------- write ----------
        tx.update(
            ref,
            mapOf(
                "status" to "DENIED",
                "respondedAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )
        Unit
    }.awaitWithTimeout("denying the request")
    // v0.45.0 (audit P1): the helper's closed app learns the denial.
    SessionPush.notify(sessionId, "answered")
}

/** Helper side: take back their own unanswered ask (REQUESTED -> CANCELLED). */
suspend fun cancelSession(sessionId: String, uid: String) {
    val db = Fb.db
    db.runTransaction { tx ->
        // ---------- read ----------
        val ref = db.collection(SESSION_COLLECTION).document(sessionId)
        val snap = tx.get(ref)
        if (!snap.exists()) {
            throw SessionException("This request no longer exists.", "session_gone")
        }
        val session = snap.toSessionView()
            ?: throw SessionException("This request is unreadable.", "session_unreadable")
        if (session.helperUid != uid) {
            throw SessionException(
                "Only the helper can cancel their own request.",
                "only_helper_cancel"
            )
        }
        if (session.status != "REQUESTED") {
            throw SessionException("This request was already answered.", "already_answered")
        }

        // ---------- write ----------
        tx.update(
            ref,
            mapOf(
                "status" to "CANCELLED",
                "respondedAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )
        Unit
    }.awaitWithTimeout("cancelling the request")
    // v0.45.0 (audit P8/catalog #8): the recipient's closed app learns the
    // cancellation instead of discovering a dead ask on next open.
    SessionPush.notify(sessionId, "answered")
}

/**
 * Either side ends an active session (ACTIVE -> ENDED). With [byTimeout] the
 * client writes endedBy="timeout" — the lazy auto-end any participant's app
 * performs once the 15 minutes are over. Idempotent: ending an already
 * ended session does nothing.
 */
suspend fun endSession(sessionId: String, uid: String, byTimeout: Boolean = false) {
    val db = Fb.db
    db.runTransaction { tx ->
        // ---------- read ----------
        val ref = db.collection(SESSION_COLLECTION).document(sessionId)
        val snap = tx.get(ref)
        val session = if (snap.exists()) snap.toSessionView() else null

        // ---------- write (only when still active AND we are a participant —
        // v0.21.0 (audit): the participant check is defense in depth; the
        // rules already enforce it server-side) ----------
        if (session != null && session.status == "ACTIVE" &&
            (session.helperUid == uid || session.recipientUid == uid)
        ) {
            tx.update(
                ref,
                mapOf(
                    "status" to "ENDED",
                    "endedAt" to FieldValue.serverTimestamp(),
                    "endedBy" to if (byTimeout) "timeout" else uid,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
        }
        Unit
    }.awaitWithTimeout("ending the session")
}

/**
 * Lazy cleanup of a stale ask (REQUESTED past its deadline -> EXPIRED).
 * Best effort from whichever client sees the staleness first — the rules let
 * either participant perform exactly this transition, and a race with a real
 * answer simply fails here without harm.
 *
 * v0.21.0 (audit): now a read-validate-write transaction — the old BLIND
 * unconditional update could race a just-granted session (helper-side lazy
 * expire flipping an ACTIVE session straight to EXPIRED seconds after
 * consent) if the rules were ever stale/loose.
 *
 * v0.56.0 (§103): the guard is the hardened isStaleOpen on SERVER time —
 * previously the raw device clock, so a slow phone refused the expiry of a
 * long-dead ask forever (the zombie that blocked every new session), and a
 * REQUESTED doc with a missing respondDeadline could never expire at all.
 */
suspend fun expireSession(sessionId: String) {
    val db = Fb.db
    db.runTransaction { tx ->
        val ref = db.collection(SESSION_COLLECTION).document(sessionId)
        val snap = tx.get(ref)
        val session = if (snap.exists()) snap.toSessionView() else null
        if (session != null && session.status == "REQUESTED" &&
            session.isStaleOpen(ServerClock.now())
        ) {
            tx.update(
                ref,
                mapOf(
                    "status" to "EXPIRED",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
        }
        Unit
    }.awaitWithTimeout("expiring the old request")
}

/**
 * One-shot read of one session's final state. Used by the UI when an open
 * session closes, so the "Last session: ended/denied…" line survives even
 * though the live watches below only track open sessions.
 */
suspend fun getSession(sessionId: String): SessionView? {
    val snap = Fb.db
        .collection(SESSION_COLLECTION)
        .document(sessionId)
        .get()
        .awaitWithTimeout("loading the session result")
    return if (snap.exists()) snap.toSessionView() else null
}

/**
 * Live list of this account's OPEN sessions (both roles), newest first.
 *
 * Deliberately equality-only — helperUid/recipientUid + status-in, no orderBy:
 *   - runs on single-field automatic indexes, so NO composite index is needed
 *     (an orderBy(requestedAt) query would require one and fail with
 *     FAILED_PRECONDITION until it exists),
 *   - and it is provable against the security rules, which only allow listing
 *     sessions whose helperUid/recipientUid is the caller.
 *
 * The result set is complete: every REQUESTED/ACTIVE session of this account
 * is returned, which is exactly what the consent UI needs. Finished sessions
 * are fetched one-shot when an open one closes (see getSession + MainActivity).
 */
fun watchSessions(
    user: FirebaseUser,
    onUpdate: (List<SessionView>) -> Unit,
    onError: (Exception) -> Unit = {}
): () -> Unit {
    val db = Fb.db
    var helperSide: List<SessionView> = emptyList()
    var recipientSide: List<SessionView> = emptyList()
    fun emit() = onUpdate(
        (helperSide + recipientSide)
            .distinctBy { it.id }
            .sortedByDescending { it.requestedAtMillis }
    )

    val regHelper = db.collection(SESSION_COLLECTION)
        .whereEqualTo("helperUid", user.uid)
        .whereIn("status", listOf("REQUESTED", "ACTIVE"))
        .limit(10)
        .addSnapshotListener { snap, error ->
            if (error != null) {
                onError(error)
                return@addSnapshotListener
            }
            helperSide = snap?.documents?.mapNotNull { it.toSessionView() } ?: emptyList()
            emit()
        }
    val regRecipient = db.collection(SESSION_COLLECTION)
        .whereEqualTo("recipientUid", user.uid)
        .whereIn("status", listOf("REQUESTED", "ACTIVE"))
        .limit(10)
        .addSnapshotListener { snap, error ->
            if (error != null) {
                onError(error)
                return@addSnapshotListener
            }
            recipientSide = snap?.documents?.mapNotNull { it.toSessionView() } ?: emptyList()
            emit()
        }
    return {
        regHelper.remove()
        regRecipient.remove()
    }
}
