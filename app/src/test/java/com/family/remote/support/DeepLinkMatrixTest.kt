// ═══════════════════════════════════════════════════════════════════════
// v0.58 (redesign Phase 6 — integration verification): the deep-link
// matrix test. EVERY route the notification center (and therefore the
// shell banner) can ever hand to goRoute() must be resolvable by the
// NavHost's own guard (AppRoutes.isResolvable) — a notification tap may
// never dead-end. This closes the redesign's Phase 6 acceptance item
// "notification deep-link matrix" as a CI-proven contract, extending
// NotifCenterTest's literal-route guard with the resolvability dimension
// the redesign shell added (titles, badges, banner routing all reuse
// notifRouteFor's outputs).
// ═══════════════════════════════════════════════════════════════════════
package com.family.remote.support

import com.family.remote.support.ui.nav.AppRoutes
import org.junit.Assert.assertTrue
import org.junit.Test

class DeepLinkMatrixTest {

    /** Every event type the log can hold (NotifCenter's fixed map). */
    private val knownTypes = listOf(
        "session_asked", "session_started", "session_ended",
        "session_denied", "session_cancelled",
        "pairing_invited", "pairing_approved",
        "presence_online", "presence_offline",
        "family_revoked", "guest_removed", "rel_revoked",
        "guest_expiring_soon", "guest_expired",
        "sharing_started", "sharing_stopped", "place_alert",
        "sharing_perm_lost",
    )

    private val sampleIds = listOf(null, "", "rel123", "sess456", "uid_dev")

    @Test
    fun `every known type routes somewhere resolvable`() {
        for (type in knownTypes) {
            for (arg2 in sampleIds) {
                val route = notifRouteFor(type, arg2)
                assertTrue(
                    "route '$route' for type '$type' arg2='$arg2' must resolve",
                    AppRoutes.isResolvable(route),
                )
            }
        }
    }

    @Test
    fun `unknown future type falls back to home - never a dead end`() {
        val route = notifRouteFor("some_future_type_v99", null)
        assertTrue(AppRoutes.isResolvable(route))
        assertTrue(route == AppRoutes.HOME)
    }

    @Test
    fun `session deep links carry the id into the owning tab's subtree`() {
        val route = notifRouteFor("session_started", "s42")
        assertTrue(route.startsWith("home/sessions/"))
        assertTrue(AppRoutes.isResolvable(route))
    }

    @Test
    fun `relationship deep links carry the relId into the family tab's subtree`() {
        val route = notifRouteFor("guest_expiring_soon", "rel_1_2")
        assertTrue(route.startsWith("family/"))
        assertTrue(AppRoutes.isResolvable(route))
    }

    @Test
    fun `tab roots used by the matrix are switchable tab routes`() {
        // goRoute() treats these four as tab switches — the matrix may only
        // emit them as tab roots, never as nested pushes.
        for (root in listOf(
            notifRouteFor("session_asked", null),
            notifRouteFor("sharing_started", null),
            notifRouteFor("pairing_invited", null),
            notifRouteFor("family_revoked", null),
        )) {
            assertTrue(
                "matrix tab root '$root' must be a registered tab route",
                root in setOf(
                    AppRoutes.HOME, AppRoutes.FAMILY,
                    AppRoutes.TRACKING, AppRoutes.SETTINGS,
                ),
            )
        }
    }

    // v0.59 (usability phase 3) — the places & history routes became REAL
    // screens (was WipTab placeholders; the history one was unreachable).
    // Both must stay resolvable AND carry their argument shapes.

    @Test
    fun `places route resolves to the real places screen`() {
        assertTrue(AppRoutes.isResolvable(AppRoutes.TRACKING_PLACES))
        assertTrue(AppRoutes.isResolvable("tracking/places"))
    }

    @Test
    fun `history route resolves with the relId argument`() {
        val route = AppRoutes.trackingHistory("rel_7")
        assertTrue(route == "tracking/rel_7/history")
        assertTrue(AppRoutes.isResolvable(route))
    }

    @Test
    fun `place alert notification tap lands on the real places route`() {
        val route = notifRouteFor("place_alert", "uid_1")
        assertTrue(route == AppRoutes.TRACKING_PLACES)
        assertTrue(AppRoutes.isResolvable(route))
    }
}
