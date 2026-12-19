package com.family.remote.support

/**
 * Pure, SDK-free model and helpers for the remote "Find My Device" emergency
 * ring/sound trigger feature.
 *
 * A ring alert is created by one participant of an ACTIVE family relationship
 * to ring the connected family member's device loudly with a clear stop button.
 * Alerts always carry a bounded server-checked expiry so a dropped network
 * connection can never leave a phone ringing indefinitely.
 */
data class RingAlertView(
    val id: String,
    /** Relationship doc id == pairKey == helperUid_recipientUid. */
    val relId: String,
    val senderUid: String,
    /** Sender's public display name / username (never raw personal email). */
    val senderName: String,
    val targetUid: String,
    /** RINGING | STOPPED | EXPIRED */
    val status: String,
    val kind: String = "family",
    val createdAtMillis: Long,
    val expiresAtMillis: Long,
    val stoppedBy: String? = null,
    val stoppedAtMillis: Long = 0L,
)

/** Maximum time an emergency ring alert may sound before auto-stopping (2 minutes). */
const val RING_MAX_DURATION_MILLIS = 120_000L

/** Client-side cooldown between consecutive ring triggers for the same device (15 s). */
const val RING_COOLDOWN_MILLIS = 15_000L

/** Clock-skew grace window when classifying stale RINGING alerts. */
const val RING_STALE_GRACE_MILLIS = 4_000L

/**
 * True when this alert is currently RINGING and has not passed its expiry window.
 * If [expiresAtMillis] is missing/zero (corrupt legacy doc), falls back to
 * [createdAtMillis] + [RING_MAX_DURATION_MILLIS].
 */
fun RingAlertView.isActiveAt(nowMillis: Long): Boolean {
    if (status != "RINGING") return false
    return when {
        expiresAtMillis > 0L -> nowMillis < expiresAtMillis
        createdAtMillis > 0L -> nowMillis < createdAtMillis + RING_MAX_DURATION_MILLIS
        else -> false
    }
}

/**
 * True when a RINGING alert has passed its expiry + skew grace and should be
 * lazily marked EXPIRED (or ignored on playback).
 */
fun RingAlertView.isStaleRinging(nowMillis: Long): Boolean {
    if (status != "RINGING") return false
    return when {
        expiresAtMillis > 0L -> nowMillis > expiresAtMillis + RING_STALE_GRACE_MILLIS
        createdAtMillis > 0L -> nowMillis > createdAtMillis + RING_MAX_DURATION_MILLIS + RING_STALE_GRACE_MILLIS
        else -> true
    }
}

/** Remaining ring duration in milliseconds (clamped to [0, RING_MAX_DURATION_MILLIS]). */
fun RingAlertView.remainingMillis(nowMillis: Long): Long {
    val endMillis = when {
        expiresAtMillis > 0L -> expiresAtMillis
        createdAtMillis > 0L -> createdAtMillis + RING_MAX_DURATION_MILLIS
        else -> return 0L
    }
    return (endMillis - nowMillis).coerceIn(0L, RING_MAX_DURATION_MILLIS)
}

/** Returns remaining cooldown milliseconds before another ring can be sent, or 0 if ready. */
fun ringCooldownRemainingMillis(lastSentAtMillis: Long, nowMillis: Long): Long {
    if (lastSentAtMillis <= 0L) return 0L
    val elapsed = nowMillis - lastSentAtMillis
    return (RING_COOLDOWN_MILLIS - elapsed).coerceAtLeast(0L)
}
