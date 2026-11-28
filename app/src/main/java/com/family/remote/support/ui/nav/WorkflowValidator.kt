package com.family.remote.support.ui.nav

/**
 * v2 (Phase 4, ADR-08) — the WorkflowValidator: the deliberately SMALL
 * "workflow engine".
 *
 * The Master Prompt sketched a central coordinator; the audit (and ADR-08's
 * devil's advocate) showed the BACKEND already owns state and `goRoute`
 * already owns route discipline — a god-object would duplicate
 * HomeViewModel's truth. What was actually missing is the last inch: a deep
 * link or route tap landing on a destination whose business state has
 * MOVED ON must land on that state's HONEST next screen instead of a dead
 * or misleading surface.
 *
 * This pure object maps (requested route + current known state) →
 * [Verdict]:
 *   • `home/session-flow/{id}` with the session no longer REQUESTED/ACTIVE
 *     → REDIRECT to the session SUMMARY (the flow is a consent journey, not
 *     a museum);
 *   • `tracking/{relId}` (or its history) with the relationship no longer
 *     ACTIVE → REDIRECT to the Family tab (the map of a dead link is a dead
 *     end);
 *   • anything else — including states not yet known to the shared
 *     listeners (cold deep links fetch their own one-shot truth) → ALLOW.
 *
 * Pure JVM (string math + two lambdas) — the matrix is unit-tested next to
 * the deep-link suite; navigation itself stays exactly where it was
 * (goRoute + tab ownership + Home fallback).
 */
object WorkflowValidator {

    sealed interface Verdict {
        /** Navigate to the requested route. */
        object Allow : Verdict

        /** Navigate to the honest destination instead. */
        data class Redirect(val route: String) : Verdict
    }

    /**
     * @param route the requested destination (a route from the nav graph or
     *        the DeepLinks bus — not necessarily resolvable; that is the
     *        router's own business)
     * @param sessionStatusById live status of a known session (else null)
     * @param relStatusById live status of a known relationship (else null)
     */
    fun validate(
        route: String,
        sessionStatusById: (String) -> String?,
        relStatusById: (String) -> String?,
    ): Verdict {
        val flowPrefix = AppRoutes.HOME_SESSION_FLOW_ARG.removeSuffix("{id}")
        if (route.startsWith(flowPrefix)) {
            val id = route.removePrefix(flowPrefix)
            val status = sessionStatusById(id)
            if (status != null && status != "REQUESTED" && status != "ACTIVE") {
                return Verdict.Redirect(AppRoutes.homeSession(id))
            }
            return Verdict.Allow
        }

        // tracking/{relId} and tracking/{relId}/history — a dead link's map
        // (or its history) is a dead end; tracking/places has no relId and
        // the bare tab route has no slash.
        if (route.startsWith("${AppRoutes.TRACKING}/") && route != AppRoutes.TRACKING_PLACES) {
            val relId = route.removePrefix("${AppRoutes.TRACKING}/").substringBefore('/')
            if (relId.isNotBlank()) {
                val status = relStatusById(relId)
                if (status != null && status != "ACTIVE") {
                    return Verdict.Redirect(AppRoutes.FAMILY)
                }
            }
        }
        return Verdict.Allow
    }
}
