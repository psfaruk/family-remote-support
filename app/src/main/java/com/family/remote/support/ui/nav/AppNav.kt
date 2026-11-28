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

/** The four tabs (NAVIGATION_MAP §1 — exactly four, no fifth). */
private enum class AppTab(val route: String) {
    HOME(AppRoutes.HOME),
    FAMILY(AppRoutes.FAMILY),
    TRACKING(AppRoutes.TRACKING),
    SETTINGS(AppRoutes.SETTINGS),
}

/** Which tab owns this route (nested routes belong to their tab). */
private fun tabForRoute(route: String?): AppTab? = when {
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
@Composable
fun RootShell() {
    val nav = rememberNavController()

    // ── auth state: the ONE source of truth ──
    val auth = remember { FirebaseAuth.getInstance() }
    var user by remember { mutableStateOf<FirebaseUser?>(auth.currentUser) }
    DisposableEffect(auth) {
        val listener = FirebaseAuth.AuthStateListener { user = it.currentUser }
        auth.addAuthStateListener(listener)
        onDispose { auth.removeAuthStateListener(listener) }
    }

    val current = user
    if (current == null) {
        // Full-screen gate — no top bar, no tabs (prototype contract).
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background,
        ) {
            AuthGate()
        }
        return
    }

    // ── the home subtree's ONE listener set ──
    val homeVm: HomeViewModel = viewModel()
    LaunchedEffect(current.uid) { homeVm.setUser(current) }

    // ── the add subtree's ONE pairing FSM (W3) ──
    val addVm: AddViewModel = viewModel()

    // ── foreground-only presence + push registration ──
    PresenceTickerEffect(current)

    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route

    // v0.53.0 — the session flow is IMMERSIVE: its windows fit the WHOLE
    // screen (the Owner's "প্রত্যেকটি উইন্ডো স্ক্রিন এ ফিট থাকবে"), so both
    // bars step aside and the host takes the full size. Any other route
    // keeps the standard shell.
    val immersive = route?.startsWith("home/session-flow/") == true

    // Which tab is lit: the owning tab of the current route; a route that
    // belongs to no tab (notifications) keeps the last tab lit.
    var selectedTab by rememberSaveable { mutableStateOf(AppTab.HOME) }
    LaunchedEffect(route) {
        tabForRoute(route)?.let { selectedTab = it }
    }

    // AskNotifier's deep-link bus: cold start parked the route before
    // composition; a tap on a live app re-fires it via onNewIntent.
    // Consume exactly once, then navigate — never a dead end.
    // v2 (Phase 4, ADR-08): the deep link passes the WorkflowValidator FIRST
    // — a destination whose business state moved on (ENDED session flow,
    // revoked relationship's map) lands on that state's HONEST next screen.
    LaunchedEffect(nav) {
        DeepLinks.pending.collect { pending ->
            if (!pending.isNullOrBlank()) {
                val state = homeVm.ui.value
                val verdict = WorkflowValidator.validate(
                    pending,
                    sessionStatusById = { id ->
                        (state.sessions.firstOrNull { it.id == id }
                            ?: state.finished.firstOrNull { it.id == id })?.status
                    },
                    relStatusById = { relId -> state.rels.firstOrNull { it.id == relId }?.status },
                )
                when (verdict) {
                    is WorkflowValidator.Verdict.Allow -> goRoute(nav, pending)
                    is WorkflowValidator.Verdict.Redirect -> goRoute(nav, verdict.route)
                }
                DeepLinks.consume()
            }
        }
    }

    // ── v0.58 (redesign Phase 2 — the shell's missing affordances) ──

    // The shell's own foreground truth for the presence chip: ONLINE
    // while RESUMED, OFFLINE the moment it isn't. No new listener — the
    // heartbeat ticker below already beats only while RESUMED, so the
    // chip and the server agree by construction (audit §5.1).
    var foreground by remember { mutableStateOf(false) }
    val lifecycleOwner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> foreground = true
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> foreground = false
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // The bell's unread badge — the SAME definition the notification
    // center's Unread chip uses (notifUnreadCount). The local log is an
    // in-memory StateFlow: zero Firestore reads (§75 posture).
    val events by NotificationsLog.events.collectAsState()
    val unread = events.notifUnreadCount()

    // Nested routes put their title IN the top bar with a back arrow;
    // tab roots keep the app name (their own in-content headers remain).
    // BackTitleRow is retired — one title system, not two (audit §4.1).
    val titleRes = titleResForRoute(route)
    val nested = titleRes != null
    val goAnywhere = remember(nav) { { r: String -> goRoute(nav, r) } }

    Scaffold(
        topBar = {
            if (!immersive) {
                TopAppBar(
                    title = { Text(stringResource(titleRes ?: R.string.app_name)) },
                    navigationIcon = {
                        if (nested) {
                            IconButton(onClick = { nav.popBackStack() }) {
                                Icon(
                                    imageVector = Icons.Filled.ArrowBack,
                                    contentDescription = stringResource(R.string.cd_back),
                                )
                            }
                        }
                    },
                    actions = {
                        PresenceChip(online = foreground)
                        IconButton(
                            onClick = { goRoute(nav, AppRoutes.NOTIFICATIONS) }
                        ) {
                            BadgedBox(
                                badge = {
                                    if (unread > 0) {
                                        Badge { Text(badgeCount(unread)) }
                                    }
                                },
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Notifications,
                                    contentDescription = stringResource(R.string.notif_title),
                                )
                            }
                        }
                    },
                )
            }
        },
        bottomBar = {
            if (!immersive) {
                AppBottomNav(
                    selected = selectedTab,
                    onSelect = { tab ->
                        if (tab != selectedTab) switchTab(nav, tab.route)
                    },
                )
            }
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .then(if (immersive) Modifier else Modifier.padding(padding)),
        ) {
            // The shell's ONE in-app event banner (EventBannerBus was
            // offered events since v0.47 and never collected — audit
            // §3.3). Never on the immersive session flow (the Owner's
            // full-screen permission windows stay undisturbed).
            if (!immersive) {
                EventBannerHost(
                    onOpenRoute = goAnywhere,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }
            AppNavHost(
                nav = nav,
                user = current,
                homeVm = homeVm,
                addVm = addVm,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            )
        }
    }
}

// ── v0.58 shell affordances ───────────────────────────────────────

/** The badge number: honest count, capped visually at 99+. */
private fun badgeCount(n: Int): String = if (n > 99) "99+" else n.toString()

/**
 * The top bar's own-device presence chip (ONLINE/OFFLINE) — the shell's
 * foreground truth, color + word, never color alone (the a11y rule).
 */
@Composable
private fun PresenceChip(online: Boolean) {
    Surface(
        shape = MaterialTheme.shapes.small,
        color = if (online) MaterialTheme.colorScheme.secondaryContainer
        else MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.padding(end = 4.dp),
    ) {
        Row(
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .background(
                        if (online) MaterialTheme.colorScheme.secondary
                        else MaterialTheme.colorScheme.outline,
                        CircleShape,
                    ),
            )
            Text(
                text = stringResource(if (online) R.string.pres_online else R.string.pres_offline),
                style = MaterialTheme.typography.labelMedium,
                color = if (online) MaterialTheme.colorScheme.onSecondaryContainer
                else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

// ── Presence + push (the shell owns them — not the host, not a tab) ─────

/**
 * The foreground-only presence ticker (v0.36 quota directive):
 * heartbeat on entry + every 5 min while RESUMED + a final beat when
 * the user leaves (NonCancellable — a cancelled coroutine may still
 * suspend inside [withContext]). Plus the one-shot FCM registration
 * per signed-in uid, best effort (a push hiccup must never block UI).
 *
 * v0.51.2 (crash-fix wave): the heartbeat is BEST-EFFORT telemetry and
 * can never kill the process. The W2 version awaited sendHeartbeat
 * with no catch inside the RESUMED block — a rejected write (rules
 * drift, quota, offline) propagated out of the LaunchedEffect
 * coroutine and the whole app died seconds after sign-in (the Owner's
 * "opens, closes after a few seconds" report; the rules/deviceId
 * mismatch of the same wave made every heartbeat a PERMISSION_DENIED).
 * Every beat is now wrapped by [beatBestEffort]; the final
 * NonCancellable beat keeps its own guard. The badge honestly degrades
 * to "Last seen…" instead. Cancellation still propagates (structured
 * concurrency) so the effect tears down cleanly.
 */
@Composable
private fun PresenceTickerEffect(user: FirebaseUser) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val owner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    LaunchedEffect(user.uid) {
        val appContext = context.applicationContext
        val deviceId = stableDeviceId(appContext)
        val model = ((Build.MANUFACTURER?.trim())?.plus(" ") ?: "") + (Build.MODEL ?: "")
        owner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            try {
                beatBestEffort(user.uid, deviceId, model)
                while (true) {
                    delay(5 * 60_000L)
                    beatBestEffort(user.uid, deviceId, model)
                }
            } finally {
                withContext(NonCancellable) {
                    beatBestEffort(user.uid, deviceId, model)
                }
            }
        }
    }
    LaunchedEffect(user.uid, user.email) {
        try {
            registerFcmToken(user.uid, stableDeviceId(context.applicationContext))
        } catch (_: Exception) {
            // best effort — AskNotifier's alive-process path still works
        }
    }
}

/**
 * One heartbeat, guarded: presence is "was this device around recently?"
 * telemetry — a failed write becomes a stale badge, never a dead app.
 * Cancellation must still propagate (structured concurrency).
 */
private suspend fun beatBestEffort(uid: String, deviceId: String, model: String) {
    try {
        sendHeartbeat(uid, deviceId, model)
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (_: Exception) {
        // best effort — the 20-min online window covers the gap
    }
}

// ── Navigation primitives ─────────────────────────────────────────────────

/** Tab switch (Decision C3): saveState/restoreState, single top. */
private fun switchTab(nav: NavHostController, route: String) {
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
private fun goRoute(nav: NavHostController, route: String) {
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

// ── Bottom navigation ─────────────────────────────────────────────────────

@Composable
private fun AppBottomNav(selected: AppTab, onSelect: (AppTab) -> Unit) {
    NavigationBar {
        NavigationBarItem(
            selected = selected == AppTab.HOME,
            onClick = { onSelect(AppTab.HOME) },
            icon = { Icon(Icons.Filled.Home, contentDescription = null) },
            label = { Text(stringResource(R.string.nav_home)) },
        )
        NavigationBarItem(
            selected = selected == AppTab.FAMILY,
            onClick = { onSelect(AppTab.FAMILY) },
            icon = { Icon(Icons.Filled.Person, contentDescription = null) },
            label = { Text(stringResource(R.string.nav_family)) },
        )
        NavigationBarItem(
            selected = selected == AppTab.TRACKING,
            onClick = { onSelect(AppTab.TRACKING) },
            icon = { Icon(Icons.Filled.LocationOn, contentDescription = null) },
            label = { Text(stringResource(R.string.nav_tracking)) },
        )
        NavigationBarItem(
            selected = selected == AppTab.SETTINGS,
            onClick = { onSelect(AppTab.SETTINGS) },
            icon = { Icon(Icons.Filled.Settings, contentDescription = null) },
            label = { Text(stringResource(R.string.nav_settings)) },
        )
    }
}

// ── NavHost ───────────────────────────────────────────────────────────────

/** Motion budget (NAVIGATION_MAP §4): tabs crossfade 150 ms, nested 200 ms. */
private const val TAB_MS = 150
private const val NESTED_MS = 200

// v0.58 (redesign Phase 2 — audit §4.2): the four nested transition
// lambdas, defined ONCE. Twelve destinations used to copy-paste them.
private fun nestedEnter() =
    slideInHorizontally(tween(NESTED_MS)) { it / 4 } + fadeIn(tween(NESTED_MS))

private fun nestedExit() = fadeOut(tween(TAB_MS))

private fun nestedPopEnter() = fadeIn(tween(TAB_MS))

private fun nestedPopExit() =
    slideOutHorizontally(tween(NESTED_MS)) { it / 4 } + fadeOut(tween(NESTED_MS))

/**
 * The top-bar title for a route (v0.58): nested routes carry their title
 * IN the bar with a back arrow; null (→ app name) at tab roots, whose
 * own in-content headers remain. destination.route returns the PATTERN
 * (with {id}-style placeholders), matched verbatim below.
 */
private fun titleResForRoute(route: String?): Int? = when (route) {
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
private fun AppNavHost(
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
