package com.family.remote.support

/**
 * v2 (Phase 3, B4) — the session-doc watchdog DECISION (pure JVM).
 *
 * The audit's finding: neither the share service nor the engine observed
 * the session DOC — capture stopped only when the composed UI reacted to a
 * status flip. With the app backgrounded, the mediaProjection foreground
 * service could keep capturing past `sessionEndsAt` (the rules only block
 * NEW signaling; the capture itself was fenced by nothing).
 *
 * The decision is deliberately SERVICE-TIER and PURE (ADR-10: the WebRTC
 * engine is untouched; the test suite stays zero-Firebase by construction —
 * the Fb-backed listener factory lives in ScreenShareService, which owns
 * the FGS lifetime):
 *   • status ≠ ACTIVE (ENDED / DENIED / CANCELLED / EXPIRED — either side,
 *     the timeout sweep, or the rules themselves decided) → stop NOW;
 *   • `sessionEndsAt` + the same 60 s grace the SERVER sweep uses (T3)
 *     lapsed → stop (a slow phone clock can never cut a live share early,
 *     and a backgrounded capture can never outlive its window by >60 s);
 *   • unreadable/missing doc or status → NEVER stop (the rules still fence
 *     every new signal server-side; the stop is best-effort, like the rest
 *     of the honest-state doctrine).
 */
object SessionWatchdog {

    /** The server sweep's EXPIRE_GRACE (WORKFLOW_STATE_MACHINES §8 / T3). */
    const val EXPIRY_GRACE_MILLIS = 60_000L

    /**
     * Pure decision: should the recipient's capture stop right now?
     * @param status the session doc's `status` (null = unreadable → keep)
     * @param sessionEndsAtMillis the doc's `sessionEndsAt` (null = unbounded)
     * @param nowMillis the caller's clock (server-corrected on the watch path)
     */
    fun shouldStop(status: String?, sessionEndsAtMillis: Long?, nowMillis: Long): Boolean {
        if (status == null) return false
        if (status != "ACTIVE") return true
        val ends = sessionEndsAtMillis ?: return false
        return nowMillis - ends > EXPIRY_GRACE_MILLIS
    }
}
