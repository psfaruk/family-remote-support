package com.family.remote.support

/**
 * v0.59 (usability phase 2) — the SCOPE PICKER's pure decision core.
 *
 * The picker UI (LocationSharingControls) lets the owner choose, IN PLAIN
 * LANGUAGE and BEFORE sharing turns on, how the share behaves:
 * share once / share for a set time / share until stopped / share with
 * journey history. The service already honors all four kinds
 * (LocationShareService reads scopeKind + scopeExpiresAt at start; ONCE
 * auto-stops after the first durable write; TEMPORARY arms the expiry
 * alarm; WITH_HISTORY + retention records journey points).
 *
 * This file only maps a picker choice to the EXACT prefs writes — pure and
 * SDK-free so ScopePlanTest pins it on the JVM. No new backend surface:
 * every write goes through LocationSharingPrefs.setScopeKind /
 * setScopeExpiresAt / setRetentionKind, the functions that existed since
 * the location v2 wave with zero callers.
 */
data class ScopePlan(
    val scopeKind: String,
    /** TEMPORARY expiry in epoch-millis; 0 for every other kind. */
    val scopeExpiresAt: Long,
    /** NONE unless the choice was WITH_HISTORY. */
    val retentionKind: String,
)

/**
 * Map a picker radio choice to the prefs plan.
 *
 * @param choice "once" | "temporary" | "until_stop" | "with_history"
 * @param nowMillis epoch-millis "now" (server-corrected by the caller when
 *        available; the picker uses System.currentTimeMillis — the expiry
 *        alarm re-checks against the local clock it actually runs on)
 * @param tempMillis the picked TEMPORARY duration in millis (0 otherwise)
 * @param retention "H24" | "D7" | "D30" (ignored unless with_history)
 */
fun scopePlanFor(
    choice: String,
    nowMillis: Long,
    tempMillis: Long,
    retention: String,
): ScopePlan = when (choice) {
    "once" -> ScopePlan(
        LocationSharingPrefs.SCOPE_ONCE, 0L, LocationSharingPrefs.RETENTION_NONE
    )
    "temporary" -> ScopePlan(
        LocationSharingPrefs.SCOPE_TEMPORARY,
        nowMillis + tempMillis,
        LocationSharingPrefs.RETENTION_NONE,
    )
    "with_history" -> ScopePlan(
        LocationSharingPrefs.SCOPE_WITH_HISTORY, 0L, retention
    )
    // "until_stop" and anything unknown: the pre-existing shipped default.
    else -> ScopePlan(
        LocationSharingPrefs.SCOPE_UNTIL_STOP, 0L, LocationSharingPrefs.RETENTION_NONE
    )
}
