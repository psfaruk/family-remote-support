package com.family.remote.support.ui.nav

/** Canonical route contract. Route strings remain stable for notification deep links. */
/** The one route table — NotifCenter's notification taps reuse it verbatim. */
object AppRoutes {
    // Tab HOME — the session surface (consent hero, live/awaiting cards,
    // status grid, activity). v0.57: no family subtree here any more.
    const val HOME = "home"
    const val HOME_SESSIONS = "home/sessions"
    const val HOME_SESSION_ARG = "home/sessions/{id}"

    /** v0.53.0 — the sequential full-screen session flow (worklog §100). */
    const val HOME_SESSION_FLOW_ARG = "home/session-flow/{id}"
    // v0.52.0: HOME_ADD ("home/add") REMOVED. v0.57.0: home/family and
    // home/family/{relId} REMOVED — the family subtree moved to its own
    // tab (below). A tab's screens live only in that tab's own subtree
    // (Owner directive); "family" is now the ONE address of the list.

    // Tab FAMILY (v0.57.0 — was the "Add Device" tab)
    const val FAMILY = "family"
    const val FAMILY_DETAIL_ARG = "family/{relId}"

    // The pairing flow — nested in the FAMILY tab (v0.57.0): "add" is now
    // the chooser screen behind the Family tab's "Add a new phone" button.
    const val ADD = "add"
    const val ADD_FAMILY = "add/family"
    const val ADD_GUEST = "add/guest"
    const val ADD_SCAN = "add/scan"
    const val ADD_PROGRESS = "add/progress"

    /** v0.58 — the progress route finally carries its pairing kind. */
    const val ADD_PROGRESS_ARG = "add/progress?kind={kind}"
    const val ADD_PERMISSIONS = "add/permissions"

    // Tab TRACKING
    const val TRACKING = "tracking"
    const val TRACKING_DETAIL_ARG = "tracking/{relId}"
    const val TRACKING_HISTORY_ARG = "tracking/{relId}/history"
    const val TRACKING_PLACES = "tracking/places"

    // Tab SETTINGS
    const val SETTINGS = "settings"

    // v2 (Phase 5, ADR-14): the ONLY route additions in v2 — the onboarding
    // subtree, reached once (flag-gated start destination).
    const val ONBOARDING_WELCOME = "onboarding/welcome"
    const val ONBOARDING_ROLE = "onboarding/role"

    // Bell target (NAVIGATION_MAP §2 — root-level, outside the four tabs).
    const val NOTIFICATIONS = "notifications"

    /** Filled helpers (arg-bearing patterns take values at call time). */
    fun homeSession(id: String): String = HOME_SESSION_ARG.replace("{id}", id)

    /** v0.57.0 — a member's detail under the Family tab. */
    fun familyDetail(relId: String): String = FAMILY_DETAIL_ARG.replace("{relId}", relId)

    /** v0.53.0 — the immersive route each session-flow window lives at. */
    fun sessionFlow(id: String): String = HOME_SESSION_FLOW_ARG.replace("{id}", id)
    fun trackingDetail(relId: String): String = TRACKING_DETAIL_ARG.replace("{relId}", relId)
    fun trackingHistory(relId: String): String = TRACKING_HISTORY_ARG.replace("{relId}", relId)

    /** Every concrete route the NavHost can resolve (patterns excluded). */
    val concrete = setOf(
        HOME, HOME_SESSIONS,
        FAMILY,
        ADD, ADD_FAMILY, ADD_GUEST, ADD_SCAN, ADD_PROGRESS, ADD_PERMISSIONS,
        TRACKING, TRACKING_PLACES,
        SETTINGS, NOTIFICATIONS,
    )

    /**
     * Can the NavHost resolve this route — either a concrete route or an
     * instance of an arg pattern? Unknown/future routes must never
     * dead-end (NotifCenter's "else → home" guarantee, enforced here a
     * second time at the navigation layer).
     */
    fun isResolvable(route: String): Boolean = when {
        route in concrete -> true
        route.startsWith("home/sessions/") -> true
        route.startsWith("home/session-flow/") -> true
        route.startsWith("family/") -> true
        route.startsWith("tracking/") -> true
        else -> false
    }
}
