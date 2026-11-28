// ═══════════════════════════════════════════════════════════════════════
// v2 (Phase 3, B4) — SessionWatchdog decision tests.
//
// The audit's B4: the recipient's mediaProjection FGS could keep capturing
// past sessionEndsAt with the app backgrounded (only NEW signaling is
// rules-fenced; nothing stopped the capture itself). The watchdog stops it
// when the session is no longer honestly ACTIVE, with the SERVER sweep's
// 60 s grace so a slow clock never cuts a live share early.
//
// These tests pin the pure decision contract. Pure JVM, no Android/Firebase
// dependency (only shouldStop is exercised — watch() is the Fb-backed
// factory and is never touched here).
// ═══════════════════════════════════════════════════════════════════════
package com.family.remote.support

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionWatchdogTest {

    private val endsAt = 1_000_000L

    @Test
    fun `active session inside its window keeps sharing`() {
        assertFalse(SessionWatchdog.shouldStop("ACTIVE", endsAt, endsAt - 1))
        assertFalse(SessionWatchdog.shouldStop("ACTIVE", endsAt, endsAt))
    }

    @Test
    fun `any terminal status stops capture immediately`() {
        for (s in listOf("ENDED", "DENIED", "CANCELLED", "EXPIRED", "REQUESTED", "")) {
            assertTrue("status $s must stop", SessionWatchdog.shouldStop(s, endsAt, endsAt - 10_000))
        }
    }

    @Test
    fun `expiry only trips after the 60s grace`() {
        assertFalse(SessionWatchdog.shouldStop("ACTIVE", endsAt, endsAt + 60_000))
        assertTrue(SessionWatchdog.shouldStop("ACTIVE", endsAt, endsAt + 60_001))
    }

    @Test
    fun `unreadable doc or missing status never stops the share`() {
        // rules still fence every new signal; the watchdog is best-effort
        assertFalse(SessionWatchdog.shouldStop(null, endsAt, endsAt + 999_999))
    }

    @Test
    fun `unbounded active session keeps watching for status flips only`() {
        // no sessionEndsAt (malformed/legacy) — time must not decide
        assertFalse(SessionWatchdog.shouldStop("ACTIVE", null, 999_999_999))
        assertTrue(SessionWatchdog.shouldStop("ENDED", null, 0))
    }
}
