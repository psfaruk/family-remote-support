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

// ── NavHost ───────────────────────────────────────────────────────────────

/** Motion budget (NAVIGATION_MAP §4): tabs crossfade 150 ms, nested 200 ms. */
private const val TAB_MS = 150
private const val NESTED_MS = 200

// v0.58 (redesign Phase 2 — audit §4.2): the four nested transition
// lambdas, defined ONCE. Twelve destinations used to copy-paste them.
internal fun nestedEnter() =
    slideInHorizontally(tween(NESTED_MS)) { it / 4 } + fadeIn(tween(NESTED_MS))

internal fun nestedExit() = fadeOut(tween(TAB_MS))

internal fun nestedPopEnter() = fadeIn(tween(TAB_MS))

internal fun nestedPopExit() =
    slideOutHorizontally(tween(NESTED_MS)) { it / 4 } + fadeOut(tween(NESTED_MS))

/**
 * The top-bar title for a route (v0.58): nested routes carry their title
 * IN the bar with a back arrow; null (→ app name) at tab roots, whose
 * own in-content headers remain. destination.route returns the PATTERN
 * (with {id}-style placeholders), matched verbatim below.
 */
internal fun titleResForRoute(route: String?): Int? = when (route) {
    AppRoutes.HOME_SESSIONS -> R.string.feed_title
    AppRoutes.HOME_SESSION_ARG -> R.string.sess_title
    AppRoutes.FAMILY_DETAIL_ARG -> R.string.shell_member
    AppRoutes.ADD -> R.string.nav_add_device
    AppRoutes.ADD_FAMILY -> R.string.ph_family_code_title
    AppRoutes.ADD_GUEST -> R.string.ph_guest_code_title
    AppRoutes.ADD_PROGRESS_ARG -> R.string.ph_family_code_title
    AppRoutes.ADD_SCAN -> R.string.scan_screen_t
    AppRoutes.ADD_PERMISSIONS -> R.string.btn_setup
    AppRoutes.TRACKING_DETAIL_ARG -> R.string.loc_details
    AppRoutes.TRACKING_HISTORY_ARG -> R.string.hist_title
    AppRoutes.TRACKING_PLACES -> R.string.place_my_title
    AppRoutes.NOTIFICATIONS -> R.string.notif_title
    else -> null
}

@Composable
internal fun AppNavHost(
    nav: NavHostController,
    user: FirebaseUser,
    homeVm: HomeViewModel,
    addVm: AddViewModel,
    modifier: Modifier = Modifier,
) {
    val go: (String) -> Unit = remember(nav) { { route -> goRoute(nav, route) } }
    val back: () -> Unit = remember(nav) { { nav.popBackStack() } }
    // v2 (Phase 5): the flag-gated start — a returning user goes straight
    // HOME; a first-timer lands on the welcome screen (journey §1).
    val start = androidx.compose.ui.platform.LocalContext.current.let { ctx ->
        remember(nav) { Onboarding.startRoute(OnboardingBus.isDone(ctx)) }
    }
    NavHost(
        navController = nav,
        startDestination = start,
        modifier = modifier,
        enterTransition = { fadeIn(tween(TAB_MS)) },
        exitTransition = { fadeOut(tween(TAB_MS)) },
        popEnterTransition = { fadeIn(tween(TAB_MS)) },
        popExitTransition = { fadeOut(tween(TAB_MS)) },
    ) {
        // ── Tab HOME (W2: the REAL screens, one shared HomeViewModel) ───
        // ── v2 (Phase 5): the onboarding subtree (once; flag-gated start) ──
        composable(AppRoutes.ONBOARDING_WELCOME) {
            val ctx = androidx.compose.ui.platform.LocalContext.current
            OnboardingWelcomeScreen(
                onNext = { go(AppRoutes.ONBOARDING_ROLE) },
                onSkip = {
                    // Word-of-mouth users: flag set, straight to Home (the
                    // senior tier stays the default).
                    OnboardingBus.markDone(ctx, role = null)
                    nav.navigate(AppRoutes.HOME) {
                        popUpTo(AppRoutes.ONBOARDING_WELCOME) { inclusive = true }
                    }
                },
            )
        }
        composable(AppRoutes.ONBOARDING_ROLE) {
            val ctx = androidx.compose.ui.platform.LocalContext.current
            OnboardingRoleScreen(
                onChoose = { role ->
                    OnboardingBus.markDone(ctx, role)
                    nav.navigate(AppRoutes.HOME) {
                        popUpTo(AppRoutes.ONBOARDING_WELCOME) { inclusive = true }
                    }
                },
            )
        }

        composable(AppRoutes.HOME) {
            HomeTab(user = user, vm = homeVm, onOpenRoute = go)
        }
        composable(
            AppRoutes.HOME_SESSIONS,
            enterTransition = { nestedEnter() },
            exitTransition = { nestedExit() },
            popEnterTransition = { nestedPopEnter() },
            popExitTransition = { nestedPopExit() },
        ) {
            SessionsScreen(user = user, vm = homeVm, onOpenRoute = go, onBack = back)
        }
        composable(
            AppRoutes.HOME_SESSION_ARG,
            arguments = listOf(navArgument("id") { type = NavType.StringType }),
            enterTransition = { nestedEnter() },
            exitTransition = { nestedExit() },
            popEnterTransition = { nestedPopEnter() },
            popExitTransition = { nestedPopExit() },
        ) { entry ->
            val id = entry.arguments?.getString("id").orEmpty()
            SessionDetailScreen(sessionId = id, user = user, vm = homeVm, onOpenRoute = go, onBack = back)
        }
        composable(
            AppRoutes.HOME_SESSION_FLOW_ARG,
            arguments = listOf(navArgument("id") { type = NavType.StringType }),
            enterTransition = { nestedEnter() },
            exitTransition = { nestedExit() },
            popEnterTransition = { nestedPopEnter() },
            popExitTransition = { nestedPopExit() },
        ) { entry ->
            // v0.53.0 (worklog §100) — the sequential full-screen session
            // flow: one window per permission, in order, at the moment each
            // is actually needed; the shell hides both bars for it above.
            val id = entry.arguments?.getString("id").orEmpty()
            SessionFlowScreen(
                sessionId = id,
                user = user,
                vm = homeVm,
                onExit = back,
                onOpenRoute = go,
            )
        }

        // ── Tab FAMILY (v0.57.0 — the family list IS the tab root; the
        // pairing flow is a nested chooser behind its Add button. Renders
        // from the SAME shared HomeViewModel listener set (a reader, never
        // a listener of its own — §75 quota discipline) ─────────────────
        composable(AppRoutes.FAMILY) {
            FamilyTab(user = user, vm = homeVm, onOpenRoute = go)
        }
        composable(
            AppRoutes.FAMILY_DETAIL_ARG,
            arguments = listOf(navArgument("relId") { type = NavType.StringType }),
            enterTransition = { nestedEnter() },
            exitTransition = { nestedExit() },
            popEnterTransition = { nestedPopEnter() },
            popExitTransition = { nestedPopExit() },
        ) { entry ->
            // v0.57.0 — member detail, moved from home/family/{relId} to
            // its owning tab's subtree (one thing, one place).
            val relId = entry.arguments?.getString("relId").orEmpty()
            MemberDetailScreen(user = user, vm = homeVm, relId = relId, onBack = back, onOpenRoute = go)
        }

        // ── The pairing flow, nested in the FAMILY tab (v0.57.0: the
        // chooser is one tap from the family list — "add" was a tab root
        // in v0.54–v0.56; it is a screen inside the Family tab now) ──
        composable(
            AppRoutes.ADD,
            enterTransition = { nestedEnter() },
            exitTransition = { nestedExit() },
            popEnterTransition = { nestedPopEnter() },
            popExitTransition = { nestedPopExit() },
        ) {
            PairingChooserScreen(onBack = back, onOpenRoute = go)
        }
        composable(
            AppRoutes.ADD_FAMILY,
            enterTransition = { nestedEnter() },
            exitTransition = { nestedExit() },
            popEnterTransition = { nestedPopEnter() },
            popExitTransition = { nestedPopExit() },
        ) {
            PairScreen(user = user, vm = addVm, kind = REL_KIND_FAMILY, onBack = back)
        }
        composable(
            AppRoutes.ADD_GUEST,
            enterTransition = { nestedEnter() },
            exitTransition = { nestedExit() },
            popEnterTransition = { nestedPopEnter() },
            popExitTransition = { nestedPopExit() },
        ) {
            PairScreen(user = user, vm = addVm, kind = REL_KIND_GUEST, onBack = back)
        }
        composable(
            AppRoutes.ADD_SCAN,
            enterTransition = { nestedEnter() },
            exitTransition = { nestedExit() },
            popEnterTransition = { nestedPopEnter() },
            popExitTransition = { nestedPopExit() },
        ) {
            ScanScreen(user = user, vm = addVm, onBack = back, onOpenRoute = go)
        }
        composable(
            AppRoutes.ADD_PROGRESS_ARG,
            arguments = listOf(navArgument("kind") {
                type = NavType.StringType
                defaultValue = REL_KIND_FAMILY
            }),
            enterTransition = { nestedEnter() },
            exitTransition = { nestedExit() },
            popEnterTransition = { nestedPopEnter() },
            popExitTransition = { nestedPopExit() },
        ) { entry ->
            // Generic pairing-progress route (deep-link resolvable): the
            // PairScreen IS the live progress UI (5-min TTL + snapshot
            // watch). v0.58 — the route finally carries the pairing KIND
            // (audit §3.7: a guest deep link used to show the family
            // flow's title/copy). Bare "add/progress" deep links keep
            // the family default (legacy behavior, never a dead end).
            val kindArg = entry.arguments?.getString("kind")
            PairScreen(
                user = user,
                vm = addVm,
                kind = if (kindArg == REL_KIND_GUEST) REL_KIND_GUEST else REL_KIND_FAMILY,
                onBack = back,
            )
        }
        composable(
            AppRoutes.ADD_PERMISSIONS,
            enterTransition = { nestedEnter() },
            exitTransition = { nestedExit() },
            popEnterTransition = { nestedPopEnter() },
            popExitTransition = { nestedPopExit() },
        ) {
            PermissionsScreen(onBack = back)
        }

        // ── Tab TRACKING (W5: the REAL sharing controls + partner list,
        // rendered from the ONE shared HomeViewModel listener set) ────
        composable(AppRoutes.TRACKING) {
            TrackingTab(user = user, vm = homeVm, onOpenRoute = go)
        }
        composable(
            AppRoutes.TRACKING_DETAIL_ARG,
            arguments = listOf(navArgument("relId") { type = NavType.StringType }),
            enterTransition = { nestedEnter() },
            exitTransition = { nestedExit() },
            popEnterTransition = { nestedPopEnter() },
            popExitTransition = { nestedPopExit() },
        ) { entry ->
            // v0.52.0 — the REAL Location Details screen (was a WIP
            // placeholder: every partner row dead-ended here).
            val relId = entry.arguments?.getString("relId").orEmpty()
            TrackingDetailScreen(user = user, vm = homeVm, relId = relId, onBack = back, onOpenRoute = go)
        }
        composable(
            AppRoutes.TRACKING_HISTORY_ARG,
            arguments = listOf(navArgument("relId") { type = NavType.StringType }),
            enterTransition = { nestedEnter() },
            exitTransition = { nestedExit() },
            popEnterTransition = { nestedPopEnter() },
            popExitTransition = { nestedPopExit() },
        ) { entry ->
            // v0.59 (usability phase 3) — the REAL journey-history screen
            // (was an unreachable WipTab: trackingHistory() had zero
            // callers; entered now from the Tracking detail screen).
            val relId = entry.arguments?.getString("relId").orEmpty()
            HistoryScreen(user = user, vm = homeVm, relId = relId, onBack = back)
        }
        composable(
            AppRoutes.TRACKING_PLACES,
            enterTransition = { nestedEnter() },
            exitTransition = { nestedExit() },
            popEnterTransition = { nestedPopEnter() },
            popExitTransition = { nestedPopExit() },
        ) {
            // v0.59 (usability phase 3) — the REAL Places screen (was a
            // WipTab the place-alert notification row dead-ended on).
            PlacesScreen(onBack = back)
        }

        // ── Tab SETTINGS ────────────────────────────────────────────────
        composable(AppRoutes.SETTINGS) {
            val context = androidx.compose.ui.platform.LocalContext.current
            SettingsTab(
                user = user,
                homeVm = homeVm,
                onOpenRoute = go,
                onSignOut = {
                    // v0.59 (usability audit §4.8) — FULL sign-out teardown
                    // with the existing helpers only (zero new backend
                    // surface):
                    //   • stopLocationSharing — pref flip + authorization
                    //     revoke + FGS stop + own liveLocations doc delete;
                    //   • stopService(ScreenShareService) — the recipient's
                    //     share FGS dies with the account (its role-guarded
                    //     onDestroy tears the round down);
                    //   • clearSavedPlacesLocalCache — no saved places of the
                    //     previous account leak to the next;
                    //   • deleteOwnPresenceAndToken — fired ahead of signOut
                    //     per its OWN documented contract (best-effort: the
                    //     in-flight RPCs complete; any failure self-heals —
                    //     the revoke queue retries, presence decays to
                    //     OFFLINE, tokens get re-registered on next login);
                    // plus the documented NotificationsLog/DeepLinks clear.
                    val appContext = context.applicationContext
                    val uid = user.uid
                    val deviceId = stableDeviceId(appContext)
                    stopLocationSharing(appContext)
                    appContext.stopService(Intent(appContext, ScreenShareService::class.java))
                    clearSavedPlacesLocalCache(appContext)
                    CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                        try {
                            deleteOwnPresenceAndToken(uid, deviceId)
                        } catch (_: Exception) {
                            // best-effort by design — signOut proceeds
                        }
                    }
                    // Sign-out hygiene (the documented clear() contract):
                    // counterpart emails in the local log must not survive
                    // the account, and a pending deep link dies with it.
                    NotificationsLog.clear(appContext)
                    DeepLinks.consume()
                    FirebaseAuth.getInstance().signOut()
                },
            )
        }

        // ── Notifications (bell target) ─────────────────────────────────
        composable(
            AppRoutes.NOTIFICATIONS,
            enterTransition = { nestedEnter() },
            exitTransition = { nestedExit() },
            popEnterTransition = { nestedPopEnter() },
            popExitTransition = { nestedPopExit() },
        ) {
            NotificationsScreen(onOpenRoute = go)
        }
    }
}
