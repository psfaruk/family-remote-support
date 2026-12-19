package com.family.remote.support.ui.home

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.family.remote.support.AssistSetup
import com.family.remote.support.AssistSetupGuide
import com.family.remote.support.Nicknames
import com.family.remote.support.R
import com.family.remote.support.REL_KIND_GUEST
import com.family.remote.support.ScreenShareEngine
import com.family.remote.support.ScreenShareService
import com.family.remote.support.SessionException
import com.family.remote.support.SessionView
import com.family.remote.support.ShareState
import com.family.remote.support.describeFirestoreError
import com.family.remote.support.getSession
import com.family.remote.support.isNotifGranted
import com.family.remote.support.localizedMessage
import com.family.remote.support.readPermChecklist
import com.family.remote.support.requestBatteryExemption
import com.family.remote.support.ui.LocalBrandColors
import com.family.remote.support.ui.components.AppIcons
import com.family.remote.support.ui.components.BigButton
import com.family.remote.support.ui.components.ConnectionTone
import com.family.remote.support.ui.components.CountdownChip
import com.family.remote.support.ui.components.EventBannerHost
import com.family.remote.support.ui.components.Fmt
import com.family.remote.support.ui.components.PastelCircleIcon
import com.family.remote.support.ui.components.PermissionStatusPill
import com.family.remote.support.ui.components.PipelineNode
import com.family.remote.support.ui.components.PrimaryPillButton
import com.family.remote.support.ui.components.SecondaryPillButton
import com.family.remote.support.ui.components.TransparencyDisclosureCard
import com.family.remote.support.ui.components.TwoPhoneConnectionCard
import com.family.remote.support.ui.components.WhiteCard
import com.family.remote.support.ui.components.appLocale
import com.family.remote.support.ui.components.tickingNow
import com.family.remote.support.ui.nav.AppRoutes
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class FlowWin(val stepNo: Int) {
    CONSENT(1),
    NOTIF(2),
    ASSIST(3),
    BATTERY(4),
    SHARE(5),
    LIVE(5),
}

@Composable
fun SessionFlowScreen(
    sessionId: String,
    user: FirebaseUser,
    vm: HomeViewModel,
    onExit: () -> Unit,
    onOpenRoute: (String) -> Unit,
) {
    val context = LocalContext.current
    val ui by vm.ui.collectAsState()

    var fetched by remember(sessionId) { mutableStateOf<SessionView?>(null) }
    var fetching by remember(sessionId) { mutableStateOf(false) }
    val session = ui.sessions.firstOrNull { it.id == sessionId }
        ?: ui.finished.firstOrNull { it.id == sessionId }
        ?: fetched
    if (session == null && !fetching) {
        fetching = true
        LaunchedEffect(sessionId) {
            try {
                fetched = getSession(sessionId)
            } catch (_: Exception) {
                fetched = null
            }
        }
    }

    var perms by remember { mutableStateOf(readPermChecklist(context)) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                perms = readPermChecklist(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val engineState by ScreenShareEngine.state.collectAsState()
    val info by ScreenShareEngine.info.collectAsState()
    val frameStats by ScreenShareEngine.frameStats.collectAsState()
    val sharing = engineState !in setOf(ShareState.IDLE, ShareState.ENDED)

    var assistSkipped by rememberSaveable(sessionId) { mutableStateOf(false) }

    val status = session?.status
    val win: FlowWin? = when {
        session == null -> null
        status == "REQUESTED" -> FlowWin.CONSENT
        status == "ACTIVE" -> when {
            sharing -> FlowWin.LIVE
            !isNotifGranted(context) -> FlowWin.NOTIF
            !perms.assist && !assistSkipped -> FlowWin.ASSIST
            !perms.battery -> FlowWin.BATTERY
            else -> FlowWin.SHARE
        }
        else -> null
    }

    LaunchedEffect(win) {
        perms = withContext(Dispatchers.IO) { readPermChecklist(context) }
    }

    LaunchedEffect(sessionId, status) {
        if (session != null && status != "REQUESTED" && status != "ACTIVE") {
            onExit()
        }
    }

    val headerTitle = when (win) {
        FlowWin.CONSENT -> stringResource(R.string.cons_label)
        FlowWin.NOTIF -> stringResource(R.string.pw_perm_notif)
        FlowWin.ASSIST -> stringResource(R.string.pw_perm_assist_title)
        FlowWin.BATTERY -> stringResource(R.string.pw_perm_battery)
        FlowWin.SHARE -> stringResource(R.string.sf_share_title)
        FlowWin.LIVE -> stringResource(R.string.lh_live_title)
        null -> stringResource(R.string.ra_title)
    }

    val helperName = session?.let {
        Nicknames.displayName(
            context,
            it.relId,
            it.helperEmail,
            stringResource(R.string.shell_member),
            it.recipientDeviceModel,
        )
    } ?: stringResource(R.string.conn_partner_phone)

    when {
        session == null && fetching -> FlowChrome(
            title = headerTitle,
            stepNo = null,
            onOpenRoute = onOpenRoute,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator()
            }
        }
        session != null && session.helperUid == user.uid -> FlowChrome(
            title = stringResource(R.string.ra_title),
            stepNo = null,
            onClose = onExit,
            onOpenRoute = onOpenRoute,
        ) {
            FlowMessageBody(
                icon = AppIcons.Headset,
                title = stringResource(R.string.sf_helper_title),
                body = stringResource(R.string.sf_helper_body),
            ) {
                PrimaryPillButton(
                    text = stringResource(R.string.btn_return_session),
                    onClick = { onOpenRoute(AppRoutes.homeSession(session.id)) },
                )
            }
        }
        session == null || win == null -> FlowChrome(
            title = stringResource(R.string.ra_title),
            stepNo = null,
            onOpenRoute = onOpenRoute,
        ) {
            FlowMessageBody(
                icon = AppIcons.Smartphone,
                title = stringResource(R.string.sess_not_found),
                body = stringResource(R.string.sess_not_found_h),
            ) {
                PrimaryPillButton(
                    text = stringResource(R.string.cmn_ok),
                    onClick = onExit,
                )
            }
        }
        else -> FlowChrome(
            title = headerTitle,
            stepNo = win.stepNo,
            onClose = onExit,
            onOpenRoute = onOpenRoute,
        ) {
            when (win) {
                FlowWin.CONSENT -> ConsentWindow(
                    session = session,
                    helperName = helperName,
                    vm = vm,
                )
                FlowWin.NOTIF -> NotifWindow(helperName = helperName)
                FlowWin.ASSIST -> AssistWindow(
                    helperName = helperName,
                    onSkip = { assistSkipped = true },
                )
                FlowWin.BATTERY -> BatteryWindow(helperName = helperName)
                FlowWin.SHARE -> ShareWindow(session = session, helperName = helperName, user = user)
                FlowWin.LIVE -> LiveWindow(
                    session = session,
                    helperName = helperName,
                    vm = vm,
                    info = info,
                    frameStats = frameStats,
                    onExit = onExit,
                )
            }
        }
    }
}

@Composable
private fun FlowChrome(
    title: String,
    stepNo: Int?,
    onClose: (() -> Unit)? = null,
    onOpenRoute: (String) -> Unit,
    content: @Composable () -> Unit,
) {
    val brand = LocalBrandColors.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(brand.headerStart, brand.headerEnd),
                    )
                )
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (stepNo != null) {
                    Surface(
                        shape = CircleShape,
                        color = Color.White.copy(alpha = 0.22f),
                    ) {
                        Text(
                            text = stringResource(R.string.sf_step_of, stepNo, 5),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = brand.onHeader,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        )
                    }
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = brand.onHeader,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (onClose != null) {
                    IconButton(onClick = onClose) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = stringResource(R.string.cd_exit_flow),
                            tint = brand.onHeader,
                        )
                    }
                }
            }
        }

        Box(
            contentAlignment = Alignment.TopCenter,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(brand.headerEnd),
        ) {
            Surface(
                color = MaterialTheme.colorScheme.background,
                shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .fillMaxSize()
                        .navigationBarsPadding(),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 620.dp),
                    ) {
                        EventBannerHost(
                            onOpenRoute = onOpenRoute,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                        )
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .widthIn(max = 620.dp)
                            .fillMaxWidth(),
                    ) {
                        content()
                    }
                }
            }
        }
    }
}

@Composable
private fun FlowMessageBody(
    icon: ImageVector,
    title: String,
    body: String? = null,
    headerCard: (@Composable () -> Unit)? = null,
    actions: (@Composable () -> Unit)? = null,
) {
    val brand = LocalBrandColors.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (headerCard != null) {
            headerCard()
        }

        WhiteCard(shape = RoundedCornerShape(22.dp)) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.padding(18.dp),
            ) {
                PastelCircleIcon(
                    icon = icon,
                    bgColor = brand.blueBg,
                    iconTint = brand.blueFg,
                    size = 64.dp,
                    iconSize = 32.dp,
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                )
                if (body != null) {
                    Text(
                        text = body,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
                if (actions != null) {
                    Spacer(Modifier.height(4.dp))
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        actions()
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ConsentWindow(
    session: SessionView,
    helperName: String,
    vm: HomeViewModel,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val locale = appLocale()
    val now = tickingNow()

    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val left = session.respondDeadlineMillis - now

    fun act(block: suspend () -> Unit) {
        scope.launch {
            busy = true
            error = null
            try {
                block()
            } catch (e: SessionException) {
                error = e.localizedMessage(context)
            } catch (e: Exception) {
                error = describeFirestoreError(context, e)
            } finally {
                busy = false
            }
        }
    }

    FlowMessageBody(
        icon = AppIcons.Headset,
        title = stringResource(R.string.cons_body, helperName),
        body = stringResource(R.string.trans_consent_what_shared, helperName),
        headerCard = {
            TwoPhoneConnectionCard(
                leftTitle = helperName,
                leftRole = stringResource(R.string.conn_role_asking),
                rightTitle = stringResource(R.string.conn_this_phone),
                rightRole = stringResource(R.string.conn_role_reviewing),
                bridgeLabel = stringResource(R.string.conn_bridge_pending),
                bridgeTone = ConnectionTone.AMBER,
                leftHighlight = false,
                directionRight = true,
                pipelineSteps = listOf(
                    PipelineNode(stringResource(R.string.pipe_step_request), done = true),
                    PipelineNode(stringResource(R.string.pipe_step_approve), active = true),
                    PipelineNode(stringResource(R.string.pipe_step_live)),
                ),
            )
        },
    ) {
        Row(
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier.fillMaxWidth(),
        ) {
            CountdownChip(
                timeText = Fmt.mmss(left, locale),
                label = stringResource(R.string.cd_expires),
                remainingMillis = left,
            )
        }
        Text(
            text = helperName +
                (if (session.recipientDeviceModel.isNotBlank()) {
                    " · " + session.recipientDeviceModel
                } else {
                    ""
                }),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        if (session.kind == REL_KIND_GUEST) {
            Text(
                text = stringResource(R.string.cons_guest_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (error != null) {
            Surface(
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.errorContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = error!!,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                )
            }
        }
        BigButton(
            text = stringResource(R.string.sf_consent_open),
            onClick = { act { vm.allow(session.id) } },
            loading = busy,
            modifier = Modifier.fillMaxWidth(),
        )
        SecondaryPillButton(
            text = stringResource(R.string.btn_deny),
            danger = true,
            onClick = { act { vm.deny(session.id) } },
            enabled = !busy,
        )
    }
}

@Composable
private fun NotifWindow(helperName: String) {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { _ -> }

    FlowMessageBody(
        icon = Icons.Filled.Notifications,
        title = stringResource(R.string.pw_perm_notif),
        body = stringResource(R.string.pw_perm_notif_desc) + "\n\n" +
            stringResource(R.string.sf_why_now),
        headerCard = {
            TwoPhoneConnectionCard(
                leftTitle = helperName,
                leftRole = stringResource(R.string.conn_role_asking),
                rightTitle = stringResource(R.string.conn_this_phone),
                rightRole = stringResource(R.string.conn_role_reviewing),
                bridgeLabel = stringResource(R.string.conn_bridge_pending),
                bridgeTone = ConnectionTone.BLUE,
                leftHighlight = false,
                directionRight = true,
                pipelineSteps = listOf(
                    PipelineNode(stringResource(R.string.pipe_step_request), done = true),
                    PipelineNode(stringResource(R.string.pipe_step_approve), active = true),
                    PipelineNode(stringResource(R.string.pipe_step_live)),
                ),
            )
        },
    ) {
        PrimaryPillButton(
            text = stringResource(R.string.pw_allow_btn),
            onClick = {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    launcher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    openFlowNotificationSettings(context)
                }
            },
        )
        SecondaryPillButton(
            text = stringResource(R.string.trans_open_notif_settings),
            onClick = { openFlowNotificationSettings(context) },
        )
    }
}

@Composable
private fun AssistWindow(helperName: String, onSkip: () -> Unit) {
    val context = LocalContext.current
    var guideOpen by remember { mutableStateOf(false) }

    FlowMessageBody(
        icon = AppIcons.Accessibility,
        title = stringResource(R.string.pw_perm_assist_title),
        body = stringResource(R.string.pw_perm_assist_desc) + "\n\n" +
            stringResource(R.string.sf_why_now),
        headerCard = {
            TwoPhoneConnectionCard(
                leftTitle = helperName,
                leftRole = stringResource(R.string.conn_role_asking),
                rightTitle = stringResource(R.string.conn_this_phone),
                rightRole = stringResource(R.string.conn_role_reviewing),
                bridgeLabel = stringResource(R.string.conn_bridge_pending),
                bridgeTone = ConnectionTone.BLUE,
                leftHighlight = false,
                directionRight = true,
                pipelineSteps = listOf(
                    PipelineNode(stringResource(R.string.pipe_step_request), done = true),
                    PipelineNode(stringResource(R.string.pipe_step_approve), active = true),
                    PipelineNode(stringResource(R.string.pipe_step_live)),
                ),
            )
        },
    ) {
        PrimaryPillButton(
            text = stringResource(R.string.btn_turn_on_assist),
            onClick = { guideOpen = true },
        )
        SecondaryPillButton(
            text = stringResource(R.string.sf_assist_later),
            onClick = onSkip,
        )
    }

    if (guideOpen) {
        AssistSetupGuide(
            onDismiss = {
                guideOpen = false
                AssistSetup.isAssistEnabled(context)
            },
        )
    }
}

@Composable
private fun BatteryWindow(helperName: String) {
    val context = LocalContext.current
    FlowMessageBody(
        icon = AppIcons.BatteryBolt,
        title = stringResource(R.string.pw_perm_battery),
        body = stringResource(R.string.pw_perm_battery_desc) + "\n\n" +
            stringResource(R.string.sf_why_now),
        headerCard = {
            TwoPhoneConnectionCard(
                leftTitle = helperName,
                leftRole = stringResource(R.string.conn_role_asking),
                rightTitle = stringResource(R.string.conn_this_phone),
                rightRole = stringResource(R.string.conn_role_reviewing),
                bridgeLabel = stringResource(R.string.conn_bridge_pending),
                bridgeTone = ConnectionTone.BLUE,
                leftHighlight = false,
                directionRight = true,
                pipelineSteps = listOf(
                    PipelineNode(stringResource(R.string.pipe_step_request), done = true),
                    PipelineNode(stringResource(R.string.pipe_step_approve), active = true),
                    PipelineNode(stringResource(R.string.pipe_step_live)),
                ),
            )
        },
    ) {
        PrimaryPillButton(
            text = stringResource(R.string.pw_allow_btn),
            onClick = { requestBatteryExemption(context) },
        )
    }
}

@Composable
private fun ShareWindow(session: SessionView, helperName: String, user: FirebaseUser) {
    val context = LocalContext.current
    val assistEnabled = remember { AssistSetup.isAssistEnabled(context) }
    val projectionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            ScreenShareService.start(
                context = context.applicationContext,
                sessionId = session.id,
                uid = user.uid,
                peerUid = session.helperUid,
                resultCode = result.resultCode,
                data = result.data!!,
            )
        }
    }

    FlowMessageBody(
        icon = AppIcons.Smartphone,
        title = stringResource(R.string.sf_share_title),
        body = stringResource(R.string.ss_share_warn),
        headerCard = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                TwoPhoneConnectionCard(
                    leftTitle = helperName,
                    leftRole = stringResource(R.string.conn_role_helping),
                    rightTitle = stringResource(R.string.conn_this_phone),
                    rightRole = stringResource(R.string.conn_role_receiving),
                    bridgeLabel = stringResource(R.string.conn_bridge_pending),
                    bridgeTone = ConnectionTone.BLUE,
                    leftHighlight = false,
                    directionRight = false,
                    pipelineSteps = listOf(
                        PipelineNode(stringResource(R.string.pipe_step_request), done = true),
                        PipelineNode(stringResource(R.string.pipe_step_approve), done = true),
                        PipelineNode(stringResource(R.string.pipe_step_live), active = true),
                    ),
                )
                TransparencyDisclosureCard(
                    title = stringResource(R.string.trans_title_live),
                    tone = ConnectionTone.BLUE,
                    note = stringResource(R.string.trans_no_hidden_access),
                    badges = {
                        PermissionStatusPill(
                            label = stringResource(R.string.trans_screen_capture_note),
                            icon = AppIcons.ShieldCheck,
                            tone = ConnectionTone.BLUE,
                        )
                        PermissionStatusPill(
                            label = stringResource(
                                if (assistEnabled) R.string.trans_touch_on else R.string.trans_touch_watch_only,
                            ),
                            icon = AppIcons.Accessibility,
                            tone = if (assistEnabled) ConnectionTone.GREEN else ConnectionTone.AMBER,
                        )
                    },
                )
            }
        },
    ) {
        PrimaryPillButton(
            text = stringResource(R.string.btn_share_screen),
            onClick = {
                val mpm = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE)
                    as? MediaProjectionManager ?: return@PrimaryPillButton
                projectionLauncher.launch(mpm.createScreenCaptureIntent())
            },
        )
    }
}

@Composable
private fun LiveWindow(
    session: SessionView,
    helperName: String,
    vm: HomeViewModel,
    info: String?,
    frameStats: String?,
    onExit: () -> Unit,
) {
    val context = LocalContext.current
    val brand = LocalBrandColors.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var assistOn by remember { mutableStateOf(AssistSetup.isAssistEnabled(context)) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        TwoPhoneConnectionCard(
            leftTitle = helperName,
            leftRole = stringResource(R.string.conn_role_helping),
            rightTitle = stringResource(R.string.conn_this_phone),
            rightRole = stringResource(R.string.conn_role_receiving),
            bridgeLabel = stringResource(R.string.conn_bridge_live),
            bridgeTone = ConnectionTone.GREEN,
            leftHighlight = false,
            directionRight = false,
            pipelineSteps = listOf(
                PipelineNode(stringResource(R.string.pipe_step_request), done = true),
                PipelineNode(stringResource(R.string.pipe_step_approve), done = true),
                PipelineNode(stringResource(R.string.pipe_step_live), done = true, active = true),
            ),
        )

        TransparencyDisclosureCard(
            title = stringResource(R.string.trans_title_live),
            tone = ConnectionTone.GREEN,
            note = stringResource(R.string.trans_loc_notif_bar),
            badges = {
                PermissionStatusPill(
                    label = stringResource(R.string.trans_screen_live),
                    icon = AppIcons.Smartphone,
                    tone = ConnectionTone.GREEN,
                )
                PermissionStatusPill(
                    label = stringResource(
                        if (assistOn) R.string.trans_touch_on else R.string.trans_touch_watch_only,
                    ),
                    icon = AppIcons.Accessibility,
                    tone = if (assistOn) ConnectionTone.BLUE else ConnectionTone.AMBER,
                )
            },
        )

        WhiteCard(borderColor = brand.greenFg.copy(alpha = 0.3f)) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.padding(16.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.CheckCircle,
                        contentDescription = null,
                        tint = brand.greenFg,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        text = stringResource(R.string.feed_active_mine, helperName),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = brand.greenFg,
                    )
                }

                LiveRecipientStack(
                    info = info,
                    frameStats = frameStats,
                    showAssistGuide = true,
                    centered = true,
                    onAssistReadyChanged = { assistOn = it },
                )

                Text(
                    text = stringResource(R.string.sf_live_next),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        if (error != null) {
            Surface(
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.errorContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = error!!,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                )
            }
        }

        BigButton(
            text = stringResource(R.string.btn_stop_sharing),
            danger = true,
            onClick = { ScreenShareService.stop(context.applicationContext) },
            modifier = Modifier.fillMaxWidth(),
        )
        SecondaryPillButton(
            text = stringResource(R.string.btn_end_session),
            danger = true,
            enabled = !busy,
            onClick = {
                scope.launch {
                    busy = true
                    error = null
                    try {
                        vm.end(session.id)
                        onExit()
                    } catch (e: SessionException) {
                        error = e.localizedMessage(context)
                    } catch (e: Exception) {
                        error = describeFirestoreError(context, e)
                    } finally {
                        busy = false
                    }
                }
            },
        )
    }
}

@Composable
fun SessionFlowLauncher(onOpen: () -> Unit) {
    val brand = LocalBrandColors.current
    WhiteCard(borderColor = brand.blueFg.copy(alpha = 0.35f)) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(16.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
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
                        text = stringResource(R.string.sf_continue_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = stringResource(R.string.sf_continue_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            PrimaryPillButton(
                text = stringResource(R.string.sf_continue_btn),
                onClick = onOpen,
            )
        }
    }
}

private fun openFlowNotificationSettings(context: Context) {
    val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
        putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
    }
    val activity = context.unwrapActivity()
    if (activity != null) {
        runCatching { activity.startActivity(intent) }
    } else {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }
}

private tailrec fun Context.unwrapActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.unwrapActivity()
    else -> null
}
