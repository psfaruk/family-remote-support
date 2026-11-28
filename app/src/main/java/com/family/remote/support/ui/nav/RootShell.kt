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
