package com.family.remote.support.ui.nav

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.family.remote.support.DeepLinks
import com.family.remote.support.Nicknames
import com.family.remote.support.NotificationsLog
import com.family.remote.support.R
import com.family.remote.support.SessionView
import com.family.remote.support.notifUnreadCount
import com.family.remote.support.ui.AuthGate
import com.family.remote.support.ui.add.AddViewModel
import com.family.remote.support.ui.components.CountdownChip
import com.family.remote.support.ui.components.EventBannerHost
import com.family.remote.support.ui.components.Fmt
import com.family.remote.support.ui.components.appLocale
import com.family.remote.support.ui.components.tickingNow
import com.family.remote.support.ui.home.HomeViewModel
import com.family.remote.support.ui.onboarding.OnboardingBus
import com.family.remote.support.ui.onboarding.OnboardingRoleScreen
import com.family.remote.support.ui.onboarding.OnboardingWelcomeScreen
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.launch

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun RootShell() {
    val context = LocalContext.current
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

    // ── first-run onboarding gate (outside NavHost so findStartDestination() is always HOME) ──
    var onboardingDone by rememberSaveable { mutableStateOf(OnboardingBus.isDone(context)) }
    var onboardingStep by rememberSaveable { mutableStateOf(0) }
    if (!onboardingDone) {
        BackHandler(enabled = onboardingStep > 0) { onboardingStep = 0 }
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background,
        ) {
            if (onboardingStep == 0) {
                OnboardingWelcomeScreen(
                    onNext = { onboardingStep = 1 },
                    onSkip = {
                        OnboardingBus.markDone(context, role = null)
                        onboardingDone = true
                    },
                )
            } else {
                OnboardingRoleScreen(
                    onChoose = { role ->
                        OnboardingBus.markDone(context, role)
                        onboardingDone = true
                    },
                )
            }
        }
        return
    }

    // ── the home subtree's ONE listener set ──
    val homeVm: HomeViewModel = viewModel()
    LaunchedEffect(current.uid) { homeVm.setUser(current) }
    val homeUi by homeVm.ui.collectAsState()

    // ── the add subtree's ONE pairing FSM (W3) ──
    val addVm: AddViewModel = viewModel()

    // ── foreground-only presence + push registration ──
    PresenceTickerEffect(current)

    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route

    val immersive = route?.startsWith("home/session-flow/") == true

    var selectedTab by rememberSaveable { mutableStateOf(AppTab.HOME) }
    LaunchedEffect(route) {
        tabForRoute(route)?.let { selectedTab = it }
    }

    // AskNotifier's deep-link bus — validated once, then routed.
    LaunchedEffect(nav, homeVm) {
        DeepLinks.pending.collect { pending ->
            if (!pending.isNullOrBlank()) {
                goValidatedRoute(nav, homeVm, pending)
                DeepLinks.consume()
            }
        }
    }

    val events by NotificationsLog.events.collectAsState()
    val unread = events.notifUnreadCount()

    val titleRes = titleResForRoute(route)
    val nested = titleRes != null
    val goAnywhere = remember(nav, homeVm) {
        { r: String -> goValidatedRoute(nav, homeVm, r) }
    }

    // Foreground incoming session request popup when user is NOT already on Home
    // or inside that session's consent/flow screen.
    val incomingAsk = homeUi.sessions.firstOrNull {
        it.status == "REQUESTED" && it.recipientUid == current.uid
    }
    val onConsentSurface = route == AppRoutes.HOME ||
        route == AppRoutes.HOME_SESSION_FLOW_ARG ||
        route == AppRoutes.HOME_SESSION_ARG
    val showIncomingPopup = !immersive && incomingAsk != null && !onConsentSurface

    Scaffold(
        topBar = {
            if (!immersive) {
                TopAppBar(
                    title = {
                        Text(
                            text = stringResource(titleRes ?: R.string.app_name),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    navigationIcon = {
                        if (nested) {
                            IconButton(
                                onClick = { nav.popBackStack() },
                                modifier = Modifier.testTag("nav_back_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = stringResource(R.string.cd_back),
                                )
                            }
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = { goValidatedRoute(nav, homeVm, AppRoutes.NOTIFICATIONS) },
                            modifier = Modifier.testTag("nav_notifications_bell"),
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
        Box(
            contentAlignment = Alignment.TopCenter,
            modifier = Modifier
                .fillMaxSize()
                .then(if (immersive) Modifier else Modifier.padding(padding)),
        ) {
            AppNavHost(
                nav = nav,
                user = current,
                homeVm = homeVm,
                addVm = addVm,
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 680.dp),
            )

            // Overlaid top notifications (non-layout-shifting)
            if (!immersive) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .widthIn(max = 680.dp)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                ) {
                    AnimatedVisibility(
                        visible = showIncomingPopup && incomingAsk != null,
                        enter = slideInVertically { -it } + fadeIn(),
                        exit = slideOutVertically { -it } + fadeOut(),
                    ) {
                        incomingAsk?.let { ask ->
                            IncomingAskPopup(
                                session = ask,
                                onAnswer = {
                                    goValidatedRoute(nav, homeVm, AppRoutes.sessionFlow(ask.id))
                                },
                                onDeny = { homeVm.deny(ask.id) },
                            )
                        }
                    }
                    EventBannerHost(
                        onOpenRoute = goAnywhere,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

@Composable
private fun IncomingAskPopup(
    session: SessionView,
    onAnswer: () -> Unit,
    onDeny: suspend () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val locale = appLocale()
    val now = tickingNow()
    var busy by remember(session.id) { mutableStateOf(false) }

    val helperName = Nicknames.displayName(
        context, session.relId, session.helperEmail, session.helperEmail,
    )
    val left = session.respondDeadlineMillis - now

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.primaryContainer,
        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
        shadowElevation = 8.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("incoming_ask_popup"),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.Call,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    text = stringResource(R.string.cons_body, helperName),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                CountdownChip(
                    timeText = Fmt.mmss(left, locale),
                    label = stringResource(R.string.cd_expires),
                    remainingMillis = left,
                )
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Button(
                    onClick = onAnswer,
                    enabled = !busy,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("incoming_ask_answer"),
                ) {
                    Text(stringResource(R.string.notif_popup_answer))
                }
                OutlinedButton(
                    onClick = {
                        if (busy) return@OutlinedButton
                        scope.launch {
                            busy = true
                            try {
                                onDeny()
                            } catch (_: Exception) {
                                // Best effort — card stays or closes via listener
                            } finally {
                                busy = false
                            }
                        }
                    },
                    enabled = !busy,
                    shape = MaterialTheme.shapes.small,
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = MaterialTheme.colorScheme.error,
                    ),
                    border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.error),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("incoming_ask_deny"),
                ) {
                    Text(stringResource(R.string.btn_deny))
                }
            }
        }
    }
}

/** The badge number: honest count, capped visually at 99+. */
private fun badgeCount(n: Int): String = if (n > 99) "99+" else n.toString()

