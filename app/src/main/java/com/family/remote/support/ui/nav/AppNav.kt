package com.family.remote.support.ui.nav

import android.content.Intent
import android.os.Build
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.family.remote.support.DeepLinks
import com.family.remote.support.NotificationsLog
import com.family.remote.support.R
import com.family.remote.support.REL_KIND_FAMILY
import com.family.remote.support.REL_KIND_GUEST
import com.family.remote.support.ScreenShareService
import com.family.remote.support.clearSavedPlacesLocalCache
import com.family.remote.support.deleteOwnPresenceAndToken
import com.family.remote.support.notifUnreadCount
import com.family.remote.support.registerFcmToken
import com.family.remote.support.sendHeartbeat
import com.family.remote.support.stableDeviceId
import com.family.remote.support.stopLocationSharing
import com.family.remote.support.ui.AuthGate
import com.family.remote.support.ui.add.PairingChooserScreen
import com.family.remote.support.ui.add.AddViewModel
import com.family.remote.support.ui.add.PairScreen
import com.family.remote.support.ui.add.PermissionsScreen
import com.family.remote.support.ui.add.ScanScreen
import com.family.remote.support.ui.components.EmptyState
import com.family.remote.support.ui.components.EventBannerHost
import com.family.remote.support.ui.family.FamilyTab
import com.family.remote.support.ui.home.HomeTab
import com.family.remote.support.ui.home.HomeViewModel
import com.family.remote.support.ui.family.MemberDetailScreen
import com.family.remote.support.ui.onboarding.OnboardingBus
import com.family.remote.support.ui.onboarding.Onboarding
import com.family.remote.support.ui.onboarding.OnboardingRoleScreen
import com.family.remote.support.ui.onboarding.OnboardingWelcomeScreen
import com.family.remote.support.ui.home.SessionDetailScreen
import com.family.remote.support.ui.home.SessionFlowScreen
import com.family.remote.support.ui.home.SessionsScreen
import com.family.remote.support.ui.notifications.NotificationsScreen
import com.family.remote.support.ui.settings.SettingsTab
import com.family.remote.support.ui.tracking.HistoryScreen
import com.family.remote.support.ui.tracking.PlacesScreen
import com.family.remote.support.ui.tracking.TrackingDetailScreen
import com.family.remote.support.ui.tracking.TrackingTab
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * ui/nav/AppNav.kt — the route table + the app shell
 * (FRONTEND_ARCHITECTURE §3, NAVIGATION_MAP §2–§4).
 *
 * W1 (rebuild wave 1): exactly four tabs (Home · Family · Tracking ·
 * Settings) + the bell's notifications route, on Navigation-Compose 2.8
 * with saveState/restoreState tab semantics (Decision C3). Every route is
 * already registered so deep links from notifications can never dead-end;
 * the screens behind them land wave by wave (Home W2, Pairing W3, Tracking
 * W5, Settings W6, Notifications W7 — all five are real as of v0.51.1).
 *
 * v0.57.0 (worklog §104 — the Owner's "গোছানো সহজ অ্যাপ" directive): the
 * second tab is now FAMILY, not "Add Device". The family list is the TAB
 * ROOT (always the first thing under the tab, never a card that comes and
 * goes), and pairing becomes a nested chooser one tap away. One thing, one
 * place: the list that used to live at home/family AND in the Add-tab root
 * now has exactly one permanent address — "family".
 *
 * Motion (§4): tab switches crossfade ≤150 ms; nested routes slide
 * ≈200 ms. Deep links arrive through the AskNotifier [DeepLinks] bus —
 * cold start parks the route before composition, a live tap re-fires
 * onNewIntent; this shell consumes [DeepLinks.pending] exactly once.
 */

/** The four tabs (NAVIGATION_MAP §1 — exactly four, no fifth). */
internal enum class AppTab(val route: String) {
    HOME(AppRoutes.HOME),
    FAMILY(AppRoutes.FAMILY),
    TRACKING(AppRoutes.TRACKING),
    SETTINGS(AppRoutes.SETTINGS),
}

/** Which tab owns this route (nested routes belong to their tab). */
internal fun tabForRoute(route: String?): AppTab? = when {
    route == null -> null
    route == AppRoutes.HOME || route.startsWith("home/") -> AppTab.HOME
    route == AppRoutes.FAMILY || route.startsWith("family/") ->
        AppTab.FAMILY
    route == AppRoutes.ADD || route.startsWith("add/") -> AppTab.FAMILY
    route == AppRoutes.TRACKING || route.startsWith("tracking/") -> AppTab.TRACKING
    route == AppRoutes.SETTINGS -> AppTab.SETTINGS
    else -> null // notifications & friends — keep the current tab lit
}

/**
 * The root shell: auth gate OR top bar (title + bell) + bottom
 * navigation + NavHost. The only public surface MainActivity needs.
 *
 * W2 (v0.50.0): the signed-out user gets the full-screen [AuthGate]
 * (no bars — the prototype's contract); the signed-in user gets the
 * shell plus the foreground-only presence ticker + one-time push
 * registration (PresenceRepo's documented contract), and the home
 * subtree renders the REAL screens (dashboard, family list, member
 * detail, sessions, session detail) against ONE shared
 * [HomeViewModel].
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
// ── Navigation primitives ─────────────────────────────────────────────────

/** Tab switch (Decision C3): saveState/restoreState, single top. */
internal fun switchTab(nav: NavHostController, route: String) {
    nav.navigate(route) {
        popUpTo(nav.graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

/**
 * Route anywhere — deep links AND the bell. Tab roots switch tabs;
 * nested routes push onto the OWNING tab's stack; anything unresolvable
 * falls back to Home (NotifCenter's "never a dead end" rule, defense in
 * depth).
 *
 * v0.57.0 (§104): a nested route no longer pushes onto WHATEVER stack
 * is showing — the "cross-tab leak" the Owner reported as "উল্টাপাল্টা"
 * (a family screen pushed above the Home tab while the wrong tab lit,
 * the same content in two places). goRoute now switches to the OWNING
 * tab first (restoring that tab's saved stack), then pushes the detail
 * on top: the lit tab always tells the truth about what is on screen.
 * Tab-less routes (notifications) still plain-push, keeping the current
 * tab lit, exactly as before.
 */
internal fun goRoute(nav: NavHostController, route: String) {
    when (route) {
        AppRoutes.HOME, AppRoutes.FAMILY, AppRoutes.TRACKING, AppRoutes.SETTINGS ->
            switchTab(nav, route)
        else -> {
            if (!AppRoutes.isResolvable(route)) {
                switchTab(nav, AppRoutes.HOME)
                return
            }
            val owner = tabForRoute(route)
            if (owner == null || tabForRoute(nav.currentDestination?.route) == owner) {
                // Tab-less (notifications), or already on the owning tab:
                // a plain push is honest.
                nav.navigate(route) { launchSingleTop = true }
            } else {
                // Cross-tab: land the push on the owner's stack.
                switchTab(nav, owner.route)
                nav.navigate(route) { launchSingleTop = true }
            }
        }
    }
}

/**
 * Validated navigation used by deep links, EventBannerHost, and NotificationsScreen:
 * verifies live session/relationship state via [WorkflowValidator], pops Notifications
 * off the back stack when leaving it, and resolves the owning tab cleanly.
 */
internal fun goValidatedRoute(
    nav: NavHostController,
    homeVm: HomeViewModel,
    route: String,
) {
    val state = homeVm.ui.value
    val verdict = WorkflowValidator.validate(
        route,
        sessionStatusById = { id ->
            (state.sessions.firstOrNull { it.id == id }
                ?: state.finished.firstOrNull { it.id == id })?.status
        },
        relStatusById = { relId -> state.rels.firstOrNull { it.id == relId }?.status },
    )
    val resolved = when (verdict) {
        is WorkflowValidator.Verdict.Allow -> route
        is WorkflowValidator.Verdict.Redirect -> verdict.route
    }
    if (nav.currentDestination?.route == AppRoutes.NOTIFICATIONS &&
        resolved != AppRoutes.NOTIFICATIONS
    ) {
        nav.popBackStack(AppRoutes.NOTIFICATIONS, inclusive = true)
    }
    goRoute(nav, resolved)
}

