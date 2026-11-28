// ═══════════════════════════════════════════════════════════════════════
// v2 (Phase 7) — the Worker /claim error-code contract (T1, frozen table
// NEW_BACKEND_ARCHITECTURE §5/§6). Pure JVM: only R constants (int holders)
// are touched; the HTTP surface is never loaded.
// ═══════════════════════════════════════════════════════════════════════
package com.family.remote.support

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ClaimApiTest {

    @Test
    fun `authoritative worker verdicts map to their frozen message keys`() {
        assertEquals(R.string.err_code_not_found, ClaimApi.errorToRes(404))
        assertEquals(R.string.err_own_code, ClaimApi.errorToRes(400))
        assertEquals(R.string.err_wrong_code, ClaimApi.errorToRes(401))
        assertEquals(R.string.err_already_used, ClaimApi.errorToRes(409))
        assertEquals(R.string.err_expired, ClaimApi.errorToRes(410))
        assertEquals(R.string.err_claim_rate, ClaimApi.errorToRes(429))
    }

    @Test
    fun `transport-level codes have no verdict - caller shows the conflict line`() {
        assertNull(ClaimApi.errorToRes(500))
        assertNull(ClaimApi.errorToRes(502))
        assertNull(ClaimApi.errorToRes(200))
    }
}
