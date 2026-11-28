// ═══════════════════════════════════════════════════════════════════════
// v2 (Phase 4) — WorkflowValidator matrix tests (ADR-08).
//
// The deliberately-small "workflow engine": a deep link landing on a
// destination whose business state has moved on must land on that state's
// HONEST next screen. Pure JVM (string math + lambdas; the validator holds
// no Android/Firebase type — the same gate discipline as NotifCenter's
// suite). Route constants come from AppRoutes (pure strings).
// ═══════════════════════════════════════════════════════════════════════
package com.family.remote.support.ui.nav

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkflowValidatorTest {

    private val sessionId = "ses123abc"
    private val relId = "uidA_uidB"

    private val sessions = mapOf(
        sessionId to "ENDED",
        "sesLIVE" to "ACTIVE",
        "sesASK" to "REQUESTED",
    )
    private val rels = mapOf(
        relId to "REVOKED",
        "relOK" to "ACTIVE",
    )

    private fun validate(route: String) = WorkflowValidator.validate(
        route,
        sessionStatusById = { sessions[it] },
        relStatusById = { rels[it] },
    )

    @Test
    fun `ended session deep link lands on the summary not the consent flow`() {
        val v = validate(AppRoutes.sessionFlow(sessionId))
        assertTrue(v is WorkflowValidator.Verdict.Redirect)
        assertEquals(AppRoutes.homeSession(sessionId), (v as WorkflowValidator.Verdict.Redirect).route)
    }

    @Test
    fun `live or freshly-asked session keeps the flow`() {
        assertEquals(WorkflowValidator.Verdict.Allow, validate(AppRoutes.sessionFlow("sesLIVE")))
        assertEquals(WorkflowValidator.Verdict.Allow, validate(AppRoutes.sessionFlow("sesASK")))
    }

    @Test
    fun `cold deep link with unknown session is allowed (one-shot fetch owns it)`() {
        assertEquals(WorkflowValidator.Verdict.Allow, validate(AppRoutes.sessionFlow("unknownId")))
    }

    @Test
    fun `revoked relationship tracking route lands on the family tab`() {
        val v = validate(AppRoutes.trackingDetail(relId))
        assertTrue(v is WorkflowValidator.Verdict.Redirect)
        assertEquals(AppRoutes.FAMILY, (v as WorkflowValidator.Verdict.Redirect).route)
    }

    @Test
    fun `revoked relationship history route also lands on family`() {
        val v = validate(AppRoutes.trackingHistory(relId))
        assertTrue(v is WorkflowValidator.Verdict.Redirect)
        assertEquals(AppRoutes.FAMILY, (v as WorkflowValidator.Verdict.Redirect).route)
    }

    @Test
    fun `active relationship tracking and history stay`() {
        assertEquals(WorkflowValidator.Verdict.Allow, validate(AppRoutes.trackingDetail("relOK")))
        assertEquals(WorkflowValidator.Verdict.Allow, validate(AppRoutes.trackingHistory("relOK")))
    }

    @Test
    fun `places route and unknown rel never redirect`() {
        assertEquals(WorkflowValidator.Verdict.Allow, validate(AppRoutes.TRACKING_PLACES))
        assertEquals(WorkflowValidator.Verdict.Allow, validate(AppRoutes.trackingDetail("ghost")))
    }

    @Test
    fun `plain tabs always pass through`() {
        for (r in listOf(AppRoutes.HOME, AppRoutes.FAMILY, AppRoutes.TRACKING, AppRoutes.SETTINGS,
            AppRoutes.NOTIFICATIONS, AppRoutes.HOME_SESSIONS, AppRoutes.homeSession(sessionId))) {
            assertEquals(r, WorkflowValidator.Verdict.Allow, validate(r))
        }
    }
}
