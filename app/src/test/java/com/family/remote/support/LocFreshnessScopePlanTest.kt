package com.family.remote.support

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * v0.59 (usability phase 2) — pins the shared freshness classifier
 * [locationFreshnessKind]: the ONE definition the map surface, the
 * Tracking tab info panel, and the detail screen all render from. The
 * absolute rule under test: an old coordinate is NEVER labeled LIVE.
 */
class LocFreshnessTest {

    @Test fun `under 90s is LIVE`() {
        assertEquals(LocFreshness.LIVE, locationFreshnessKind(100_000L, 100_000L))
        assertEquals(LocFreshness.LIVE, locationFreshnessKind(100_000L, 190_000L))
    }

    @Test fun `90s boundary is LIVE, 90s+1ms is not`() {
        // updatedAt=0 is the NO-DATA sentinel (OFFLINE by design), so the
        // boundary math runs on a real (non-zero) timestamp.
        assertEquals(LocFreshness.LIVE, locationFreshnessKind(1_000_000L, 1_090_000L))
        assertEquals(LocFreshness.STALE, locationFreshnessKind(1_000_000L, 1_090_001L))
    }

    @Test fun `90s to 10min is STALE`() {
        assertEquals(LocFreshness.STALE, locationFreshnessKind(1_000_000L, 1_600_000L))
        assertEquals(LocFreshness.STALE, locationFreshnessKind(1_000_000L, 1_300_000L))
    }

    @Test fun `past 10min is OFFLINE`() {
        assertEquals(LocFreshness.OFFLINE, locationFreshnessKind(0L, 10 * 60_001L))
        assertEquals(LocFreshness.OFFLINE, locationFreshnessKind(0L, 3600_000L))
    }

    @Test fun `zero or negative timestamp is OFFLINE - never LIVE`() {
        assertEquals(LocFreshness.OFFLINE, locationFreshnessKind(0L, 0L))
        assertEquals(LocFreshness.OFFLINE, locationFreshnessKind(-1L, 0L))
        // A doc with a FUTURE timestamp (clock skew): still not LIVE-able
        // beyond the window; treat as fresh-eligible only within 90s.
        assertEquals(LocFreshness.LIVE, locationFreshnessKind(60_000L, 0L))
    }
}

/**
 * v0.59 (usability phase 2) — pins [scopePlanFor], the scope picker's pure
 * decision core: a radio choice maps to the exact LocationSharingPrefs
 * writes (the service reads these at start; ONCE auto-stops, TEMPORARY
 * arms the expiry alarm, WITH_HISTORY + retention records the journey).
 */
class ScopePlanTest {

    private val now = 1_700_000_000_000L

    @Test fun `once maps to ONCE with no expiry and no retention`() {
        val p = scopePlanFor("once", now, 0L, LocationSharingPrefs.RETENTION_NONE)
        assertEquals(LocationSharingPrefs.SCOPE_ONCE, p.scopeKind)
        assertEquals(0L, p.scopeExpiresAt)
        assertEquals(LocationSharingPrefs.RETENTION_NONE, p.retentionKind)
    }

    @Test fun `temporary maps expiry to now plus duration`() {
        val p = scopePlanFor("temporary", now, 8L * 3_600_000, "NONE")
        assertEquals(LocationSharingPrefs.SCOPE_TEMPORARY, p.scopeKind)
        assertEquals(now + 8L * 3_600_000, p.scopeExpiresAt)
        assertEquals(LocationSharingPrefs.RETENTION_NONE, p.retentionKind)
    }

    @Test fun `until stop maps to the shipped default`() {
        val p = scopePlanFor("until_stop", now, 0L, "NONE")
        assertEquals(LocationSharingPrefs.SCOPE_UNTIL_STOP, p.scopeKind)
        assertEquals(0L, p.scopeExpiresAt)
        assertEquals(LocationSharingPrefs.RETENTION_NONE, p.retentionKind)
    }

    @Test fun `with history carries the retention choice`() {
        listOf(
            LocationSharingPrefs.RETENTION_H24,
            LocationSharingPrefs.RETENTION_D7,
            LocationSharingPrefs.RETENTION_D30,
        ).forEach { ret ->
            val p = scopePlanFor("with_history", now, 0L, ret)
            assertEquals(LocationSharingPrefs.SCOPE_WITH_HISTORY, p.scopeKind)
            assertEquals(0L, p.scopeExpiresAt)
            assertEquals(ret, p.retentionKind)
        }
    }

    @Test fun `unknown choice falls back to the shipped default`() {
        val p = scopePlanFor("garbage", now, 123L, LocationSharingPrefs.RETENTION_D7)
        assertEquals(LocationSharingPrefs.SCOPE_UNTIL_STOP, p.scopeKind)
        assertEquals(0L, p.scopeExpiresAt)
        assertEquals(LocationSharingPrefs.RETENTION_NONE, p.retentionKind)
    }
}
