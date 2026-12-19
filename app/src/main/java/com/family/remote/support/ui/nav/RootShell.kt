package com.family.remote.support.ui.nav

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.family.remote.support.ActiveRingState
import com.family.remote.support.DeepLinks
import com.family.remote.support.FindMyDeviceService
import com.family.remote.support.Nicknames
import com.family.remote.support.NotificationsLog
import com.family.remote.support.R
import com.family.remote.support.RingAlertView
import com.family.remote.support.SessionView
import com.family.remote.support.notifUnreadCount
import com.family.remote.support.ui.AuthGate
import com.family.remote.support.ui.LocalBrandColors
import com.family.remote.support.ui.add.AddViewModel
import com.family.remote.support.ui.components.AppIcons
import com.family.remote.support.ui.components.CountdownChip
import com.family.remote.support.ui.components.EventBannerHost
import com.family.remote.support.ui.components.Fmt
import com.family.remote.support.ui.components.PastelCircleIcon
import com.family.remote.support.ui.components.appLocale
import com.family.remote.support.ui.components.tickingNow
import com.family.remote.support.ui.home.HomeViewModel
import com.family.remote.support.ui.onboarding.OnboardingBus
import com.family.remote.support.ui.onboarding.OnboardingRoleScreen
import com.family.remote.support.ui.onboarding.OnboardingWelcomeScreen
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RootShell() {
    val context = LocalContext.current
    val nav = rememberNavController()
    val brand = LocalBrandColors.current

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
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background,
        ) {
            AuthGate()
        }
        return
    }

    // ── first-run onboarding gate ──
    var onboardingDone by rememberSaveable { mutableStateOf(OnboardingBus.isDone(context)) }
    var onboardingStep by rememberSaveable { mutableIntStateOf(0) }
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

    val homeVm: HomeViewModel = viewModel()
    LaunchedEffect(current.uid) { homeVm.setUser(current) }
    val homeUi by homeVm.ui.collectAsState()

    val addVm: AddViewModel = viewModel()
    PresenceTickerEffect(current)

    // Initial connecting splash matching the reference splash layout while listeners initialize.
    if (homeUi.loading && homeUi.rels.isEmpty() && homeUi.sessions.isEmpty()) {
        SplashConnectScreen()
        return
    }

    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    val immersive = route?.startsWith("home/session-flow/") == true

    var selectedTab by rememberSaveable { mutableStateOf(AppTab.HOME) }
    LaunchedEffect(route) {
        tabForRoute(route)?.let { selectedTab = it }
    }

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
    val goAnywhere = remember(nav, homeVm) {
        { r: String -> goValidatedRoute(nav, homeVm, r) }
    }

    var menuSheetOpen by rememberSaveable { mutableStateOf(false) }
    var notifClearOpen by rememberSaveable { mutableStateOf(false) }
    val activeIncomingRing by FindMyDeviceService.activeRing.collectAsState()
    val activeOutgoingRing = homeUi.outgoingRings.firstOrNull()
    val shellScope = rememberCoroutineScope()

    val incomingAsk = homeUi.sessions.firstOrNull {
        it.status == "REQUESTED" && it.recipientUid == current.uid
    }
    val onConsentSurface = route == AppRoutes.HOME ||
        route == AppRoutes.HOME_SESSION_FLOW_ARG ||
        route == AppRoutes.HOME_SESSION_ARG
    val showIncomingPopup = !immersive && incomingAsk != null && !onConsentSurface

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            if (!immersive) {
                AppBottomNav(
                    selected = selectedTab,
                    onSelect = { tab ->
                        if (route == AppRoutes.NOTIFICATIONS) {
                            nav.popBackStack(AppRoutes.NOTIFICATIONS, inclusive = true)
                        }
                        if (tab != selectedTab) {
                            switchTab(nav, tab.route)
                        } else if (route != tab.route) {
                            switchTab(nav, tab.route)
                        }
                    },
                )
            }
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (immersive) Modifier
                    else Modifier
                        .padding(bottom = padding.calculateBottomPadding())
                        .consumeWindowInsets(PaddingValues(bottom = padding.calculateBottomPadding()))
                )
                .imePadding(),
        ) {
            if (!immersive) {
                val headerTitle = when (route) {
                    AppRoutes.HOME -> stringResource(R.string.app_name)
                    AppRoutes.FAMILY -> stringResource(R.string.fam_devices_title)
                    AppRoutes.TRACKING -> stringResource(R.string.loc_live_title)
                    AppRoutes.SETTINGS -> stringResource(R.string.nav_settings)
                    AppRoutes.NOTIFICATIONS -> stringResource(R.string.notif_title)
                    else -> stringResource(titleRes ?: R.string.app_name)
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(brand.headerStart, brand.headerEnd),
                            )
                        )
                        .windowInsetsPadding(WindowInsets.statusBars)
                        .padding(horizontal = 8.dp, vertical = 10.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp),
                    ) {
                        when (route) {
                            AppRoutes.HOME -> {
                                IconButton(
                                    onClick = { menuSheetOpen = true },
                                    modifier = Modifier.testTag("nav_menu_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Menu,
                                        contentDescription = stringResource(R.string.cd_menu),
                                        tint = brand.onHeader,
                                    )
                                }
                            }
                            AppRoutes.FAMILY -> {
                                HeaderLeadingEmblem(AppIcons.FamilyGroup)
                            }
                            AppRoutes.TRACKING -> {
                                HeaderLeadingEmblem(Icons.Filled.LocationOn)
                            }
                            AppRoutes.SETTINGS -> {
                                HeaderLeadingEmblem(Icons.Filled.Settings)
                            }
                            AppRoutes.NOTIFICATIONS -> {
                                IconButton(
                                    onClick = { nav.popBackStack() },
                                    modifier = Modifier.testTag("nav_back_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                        contentDescription = stringResource(R.string.cd_back),
                                        tint = brand.onHeader,
                                    )
                                }
                            }
                            else -> {
                                IconButton(
                                    onClick = { nav.popBackStack() },
                                    modifier = Modifier.testTag("nav_back_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                        contentDescription = stringResource(R.string.cd_back),
                                        tint = brand.onHeader,
                                    )
                                }
                            }
                        }

                        Text(
                            text = headerTitle,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = brand.onHeader,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )

                        when (route) {
                            AppRoutes.HOME -> {
                                IconButton(
                                    onClick = { goValidatedRoute(nav, homeVm, AppRoutes.NOTIFICATIONS) },
                                    modifier = Modifier.testTag("nav_notifications_bell"),
                                ) {
                                    BadgedBox(
                                        badge = {
                                            if (unread > 0) {
                                                Badge(
                                                    containerColor = brand.unreadDot,
                                                    contentColor = Color.White,
                                                ) {
                                                    Text(badgeCount(unread))
                                                }
                                            }
                                        },
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Notifications,
                                            contentDescription = stringResource(R.string.notif_title),
                                            tint = brand.onHeader,
                                        )
                                    }
                                }
                            }
                            AppRoutes.FAMILY -> {
                                IconButton(
                                    onClick = { goValidatedRoute(nav, homeVm, AppRoutes.ADD) },
                                    modifier = Modifier.testTag("nav_family_add"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Add,
                                        contentDescription = stringResource(R.string.nav_add_device),
                                        tint = brand.onHeader,
                                    )
                                }
                            }
                            AppRoutes.TRACKING -> {
                                val updatedMsg = stringResource(R.string.loc_title)
                                IconButton(
                                    onClick = {
                                        homeVm.retry()
                                        Toast.makeText(context, updatedMsg, Toast.LENGTH_SHORT).show()
                                    },
                                    modifier = Modifier.testTag("nav_tracking_refresh"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Refresh,
                                        contentDescription = stringResource(R.string.cd_refresh),
                                        tint = brand.onHeader,
                                    )
                                }
                            }
                            AppRoutes.NOTIFICATIONS -> {
                                if (events.isNotEmpty()) {
                                    IconButton(
                                        onClick = { notifClearOpen = true },
                                        modifier = Modifier.testTag("nav_notif_clear_button"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Delete,
                                            contentDescription = stringResource(R.string.cd_clear_all),
                                            tint = brand.onHeader,
                                        )
                                    }
                                }
                            }
                            else -> {}
                        }
                    }
                }
            }

            // Curved sheet body backed cleanly by headerEnd behind the rounded top corners.
            Box(
                contentAlignment = Alignment.TopCenter,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .then(if (immersive) Modifier else Modifier.background(brand.headerEnd)),
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.background,
                    shape = if (immersive) RoundedCornerShape(0.dp)
                    else RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    Box(
                        contentAlignment = Alignment.TopCenter,
                        modifier = Modifier.fillMaxSize(),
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
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                            ) {
                                AnimatedVisibility(
                                    visible = showIncomingPopup,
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
                                AnimatedVisibility(
                                    visible = activeOutgoingRing != null,
                                    enter = slideInVertically { -it } + fadeIn(),
                                    exit = slideOutVertically { -it } + fadeOut(),
                                ) {
                                    activeOutgoingRing?.let { ring ->
                                        val rel = homeUi.rels.firstOrNull { it.id == ring.relId }
                                        val counterpart = rel?.let {
                                            if (it.helperUid == current.uid) it.recipientEmail else it.helperEmail
                                        } ?: ""
                                        val targetLabel = Nicknames.displayName(
                                            context,
                                            ring.relId,
                                            counterpart,
                                            stringResource(R.string.shell_member),
                                            rel?.recipientDeviceModel,
                                        )
                                        OutgoingRingBanner(
                                            ring = ring,
                                            targetName = targetLabel,
                                            onStop = {
                                                shellScope.launch {
                                                    homeVm.stopRing(ring.id, stopLocalPlayback = false)
                                                }
                                            },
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
        }
    }

    if (menuSheetOpen) {
        ModalBottomSheet(
            onDismissRequest = { menuSheetOpen = false },
            containerColor = MaterialTheme.colorScheme.surface,
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
            ) {
                Text(
                    text = stringResource(R.string.home_menu_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
                QuickMenuRow(
                    icon = AppIcons.Headset,
                    bg = brand.greenBg,
                    fg = brand.greenFg,
                    label = stringResource(R.string.ra_title),
                    onClick = {
                        menuSheetOpen = false
                        goValidatedRoute(nav, homeVm, AppRoutes.HOME_SESSIONS)
                    },
                )
                QuickMenuRow(
                    icon = AppIcons.ShieldCheck,
                    bg = brand.blueBg,
                    fg = brand.blueFg,
                    label = stringResource(R.string.perm_center_title),
                    onClick = {
                        menuSheetOpen = false
                        goValidatedRoute(nav, homeVm, AppRoutes.ADD_PERMISSIONS)
                    },
                )
                QuickMenuRow(
                    icon = AppIcons.FamilyGroup,
                    bg = brand.blueBg,
                    fg = brand.blueFg,
                    label = stringResource(R.string.fam_devices_title),
                    onClick = {
                        menuSheetOpen = false
                        goValidatedRoute(nav, homeVm, AppRoutes.FAMILY)
                    },
                )
                QuickMenuRow(
                    icon = Icons.Filled.LocationOn,
                    bg = brand.tealBg,
                    fg = brand.tealFg,
                    label = stringResource(R.string.loc_live_title),
                    onClick = {
                        menuSheetOpen = false
                        goValidatedRoute(nav, homeVm, AppRoutes.TRACKING)
                    },
                )
                QuickMenuRow(
                    icon = AppIcons.History,
                    bg = brand.purpleBg,
                    fg = brand.purpleFg,
                    label = stringResource(R.string.place_my_title),
                    onClick = {
                        menuSheetOpen = false
                        goValidatedRoute(nav, homeVm, AppRoutes.TRACKING_PLACES)
                    },
                )
                QuickMenuRow(
                    icon = Icons.Filled.Notifications,
                    bg = brand.amberBg,
                    fg = brand.amberFg,
                    label = stringResource(R.string.notif_title),
                    onClick = {
                        menuSheetOpen = false
                        goValidatedRoute(nav, homeVm, AppRoutes.NOTIFICATIONS)
                    },
                )
                QuickMenuRow(
                    icon = Icons.Filled.Settings,
                    bg = brand.slateBg,
                    fg = brand.slateFg,
                    label = stringResource(R.string.nav_settings),
                    onClick = {
                        menuSheetOpen = false
                        goValidatedRoute(nav, homeVm, AppRoutes.SETTINGS)
                    },
                )
                Spacer(Modifier.height(10.dp))
            }
        }
    }

    if (notifClearOpen) {
        AlertDialog(
            onDismissRequest = { notifClearOpen = false },
            title = { Text(stringResource(R.string.notif_clear_title)) },
            text = { Text(stringResource(R.string.notif_clear_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        NotificationsLog.clearHistory(context)
                        notifClearOpen = false
                    },
                ) {
                    Text(stringResource(R.string.notif_clear_yes), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { notifClearOpen = false }) {
                    Text(stringResource(R.string.notif_clear_cancel))
                }
            },
        )
    }

    activeIncomingRing?.let { ring ->
        IncomingRingAlertDialog(
            ring = ring,
            onStop = {
                shellScope.launch {
                    homeVm.stopRing(ring.alertId, stopLocalPlayback = true)
                }
            },
        )
    }
}

@Composable
private fun HeaderLeadingEmblem(icon: ImageVector) {
    val brand = LocalBrandColors.current
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(48.dp)
            .padding(10.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = brand.onHeader,
            modifier = Modifier.size(26.dp),
        )
    }
}

@Composable
private fun QuickMenuRow(
    icon: ImageVector,
    bg: Color,
    fg: Color,
    label: String,
    onClick: () -> Unit,
) {
    val brand = LocalBrandColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 54.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp),
    ) {
        PastelCircleIcon(icon = icon, bgColor = bg, iconTint = fg, size = 40.dp, iconSize = 20.dp)
        Text(
            text = label,
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.weight(1f),
        )
    }
    HorizontalDivider(color = brand.cardBorder.copy(alpha = 0.6f))
}

/**
 * Branded splash/connecting screen matching the Sky-to-Royal-Blue wave reference layout
 * while initial family/session streams connect.
 */
@Composable
fun SplashConnectScreen() {
    val brand = LocalBrandColors.current
    val surfaceBg = MaterialTheme.colorScheme.background
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        brand.headerEnd,
                        Color(0xFFE6F2FF),
                        surfaceBg,
                    )
                )
            ),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars)
                .navigationBarsPadding(),
        ) {
            Spacer(Modifier.height(28.dp))
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(72.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.92f)),
            ) {
                Icon(
                    imageVector = AppIcons.FamilyHouseEmblem,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(44.dp),
                )
            }
            Spacer(Modifier.height(14.dp))
            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = brand.blueFg,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 24.dp),
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.splash_tagline),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(20.dp))

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                Image(
                    painter = painterResource(R.drawable.img_splash_family),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 20.dp)
                        .clip(RoundedCornerShape(28.dp)),
                )

                // Curved wave footer matching Image 5
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(180.dp)
                        .align(Alignment.BottomCenter),
                ) {
                    val waveBlue = Path().apply {
                        moveTo(0f, size.height * 0.25f)
                        quadraticTo(
                            size.width * 0.35f, -size.height * 0.1f,
                            size.width, size.height * 0.32f,
                        )
                        lineTo(size.width, size.height)
                        lineTo(0f, size.height)
                        close()
                    }
                    drawPath(waveBlue, color = brand.headerEnd.copy(alpha = 0.85f))

                    val waveWhite = Path().apply {
                        moveTo(0f, size.height * 0.45f)
                        quadraticTo(
                            size.width * 0.55f, size.height * 0.12f,
                            size.width, size.height * 0.48f,
                        )
                        lineTo(size.width, size.height)
                        lineTo(0f, size.height)
                        close()
                    }
                    drawPath(waveWhite, color = surfaceBg)
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 26.dp),
                ) {
                    CircularProgressIndicator(
                        color = MaterialTheme.colorScheme.primary,
                        strokeWidth = 3.5.dp,
                        modifier = Modifier.size(34.dp),
                    )
                    Text(
                        text = stringResource(R.string.splash_connecting),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface,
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
        context,
        session.relId,
        session.helperEmail,
        stringResource(R.string.shell_member),
        session.recipientDeviceModel,
    )
    val left = session.respondDeadlineMillis - now

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
        shadowElevation = 10.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("incoming_ask_popup"),
    ) {
        val brand = LocalBrandColors.current
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                PastelCircleIcon(
                    icon = AppIcons.Headset,
                    bgColor = brand.blueBg,
                    iconTint = brand.blueFg,
                    size = 42.dp,
                    iconSize = 22.dp,
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.cons_body, helperName),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = stringResource(R.string.trans_incoming_sub),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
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
                    shape = CircleShape,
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
                            } finally {
                                busy = false
                            }
                        }
                    },
                    enabled = !busy,
                    shape = CircleShape,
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

@Composable
private fun OutgoingRingBanner(
    ring: RingAlertView,
    targetName: String,
    onStop: () -> Unit,
) {
    val locale = appLocale()
    val now = tickingNow()
    val left = (ring.expiresAtMillis - now).coerceAtLeast(0L)
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.errorContainer,
        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
        shadowElevation = 8.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("outgoing_ring_banner"),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
            Icon(
                imageVector = AppIcons.BellRing,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(22.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.fmd_ringing_target, targetName),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = Fmt.mmss(left, locale),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.8f),
                )
            }
            Button(
                onClick = onStop,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError,
                ),
                shape = CircleShape,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("outgoing_ring_stop_button"),
            ) {
                Text(stringResource(R.string.fmd_stop_short))
            }
        }
    }
}

@Composable
private fun IncomingRingAlertDialog(
    ring: ActiveRingState,
    onStop: () -> Unit,
) {
    val locale = appLocale()
    val now = tickingNow()
    val left = (ring.expiresAtMillis - now).coerceAtLeast(0L)
    AlertDialog(
        onDismissRequest = { /* Must explicitly tap Stop to silence emergency alert. */ },
        containerColor = MaterialTheme.colorScheme.surface,
        icon = {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.errorContainer),
            ) {
                Icon(
                    imageVector = AppIcons.BellRing,
                    contentDescription = stringResource(R.string.fmd_notif_title),
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(34.dp),
                )
            }
        },
        title = {
            Text(
                text = stringResource(R.string.fmd_incoming_title),
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
            )
        },
        text = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = stringResource(R.string.fmd_incoming_body, ring.senderName),
                    style = MaterialTheme.typography.bodyLarge,
                    textAlign = TextAlign.Center,
                )
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.errorContainer,
                ) {
                    Text(
                        text = Fmt.mmss(left, locale),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onStop,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError,
                ),
                shape = CircleShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .testTag("incoming_ring_stop_button"),
            ) {
                Text(
                    text = stringResource(R.string.fmd_stop_btn),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                )
            }
        },
    )
}

private fun badgeCount(n: Int): String = if (n > 99) "99+" else n.toString()
