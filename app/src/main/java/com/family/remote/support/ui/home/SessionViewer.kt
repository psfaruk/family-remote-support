package com.family.remote.support.ui.home

import android.app.Activity
import android.content.Context
import android.media.projection.MediaProjectionManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.family.remote.support.AssistSetup
import com.family.remote.support.R
import com.family.remote.support.ScreenShareEngine
import com.family.remote.support.ScreenShareService
import com.family.remote.support.SessionException
import com.family.remote.support.SessionView
import com.family.remote.support.ShareState
import com.family.remote.support.describeFirestoreError
import com.family.remote.support.localizedMessage
import com.family.remote.support.ui.LocalBrandColors
import com.family.remote.support.ui.LocalWarningColor
import com.family.remote.support.ui.components.AppChip
import com.family.remote.support.ui.components.AppIcons
import com.family.remote.support.ui.components.BigButton
import com.family.remote.support.ui.components.ConnectionTone
import com.family.remote.support.ui.components.InfoSheet
import com.family.remote.support.ui.components.PastelCircleIcon
import com.family.remote.support.ui.components.PermissionStatusPill
import com.family.remote.support.ui.components.SecondaryPillButton
import com.family.remote.support.ui.components.WhiteCard
import com.family.remote.support.ui.components.WideOutlinedButton
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.webrtc.RendererCommon
import org.webrtc.SurfaceViewRenderer

/**
 * ui/home/SessionViewer.kt — Live helper viewer + recipient share surfaces.
 *
 * Includes:
 *  • HelperViewerSection: inline or full-screen remote display + visual
 *    tap/drag touch feedback + Back/Home/Recents nav + remote text typing +
 *    3-tier video quality mode (Auto / Sharp HD / Data saver).
 *  • RecipientShareCard & LiveRecipientStack: MediaProjection consent, live
 *    self-preview, assist state feedback, and one-tap stop controls.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HelperViewerSection(
    session: SessionView,
    user: FirebaseUser,
    vm: HomeViewModel,
) {
    val context = LocalContext.current
    val brand = LocalBrandColors.current
    val scope = rememberCoroutineScope()

    val engineState by ScreenShareEngine.state.collectAsState()
    val info by ScreenShareEngine.info.collectAsState()
    val netInfo by ScreenShareEngine.netInfo.collectAsState()
    val frameSize by ScreenShareEngine.frameSize.collectAsState()
    val assistStatus by ScreenShareEngine.assistStatus.collectAsState()
    val frameStats by ScreenShareEngine.frameStats.collectAsState()
    val diag by ScreenShareEngine.diag.collectAsState()

    val watching = engineState !in setOf(ShareState.IDLE, ShareState.ENDED)
    var stopAsk by rememberSaveable { mutableStateOf(false) }
    var fullScreen by rememberSaveable { mutableStateOf(false) }
    var qualityMode by rememberSaveable { mutableStateOf("auto") }
    var endBusy by remember { mutableStateOf(false) }
    var endError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(session.id, session.status) {
        if (session.status != "ACTIVE" &&
            ScreenShareEngine.state.value != ShareState.IDLE
        ) {
            fullScreen = false
            ScreenShareEngine.stopHelper()
        }
    }
    LaunchedEffect(watching) {
        if (!watching) fullScreen = false
    }

    WhiteCard(
        borderColor = if (watching) brand.greenFg.copy(alpha = 0.4f) else brand.cardBorder,
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(16.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                PastelCircleIcon(
                    icon = AppIcons.Headset,
                    bgColor = if (watching) brand.greenBg else brand.blueBg,
                    iconTint = if (watching) brand.greenFg else brand.blueFg,
                    size = 40.dp,
                    iconSize = 20.dp,
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.lh_live_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = info ?: stringResource(R.string.ss_info_preparing_viewer),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                PermissionStatusPill(
                    label = stringResource(
                        if (engineState == ShareState.LIVE) R.string.trans_screen_live else R.string.trans_screen_off,
                    ),
                    icon = AppIcons.Smartphone,
                    tone = if (engineState == ShareState.LIVE) ConnectionTone.GREEN else ConnectionTone.BLUE,
                )
                if (engineState == ShareState.LIVE && !netInfo.isNullOrBlank()) {
                    PermissionStatusPill(
                        label = netInfo!!,
                        icon = AppIcons.ShieldCheck,
                        tone = ConnectionTone.BLUE,
                    )
                }
            }

            if (!watching) {
                BigButton(
                    text = stringResource(R.string.btn_watch),
                    onClick = {
                        ScreenShareEngine.startHelper(
                            context = context.applicationContext,
                            sessionIdArg = session.id,
                            uid = user.uid,
                            peerUidArg = session.recipientUid,
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("viewer_watch_button"),
                )
                Text(
                    text = stringResource(R.string.ss_touch_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                if (!fullScreen) {
                    VideoSurfaceWithTouch(
                        frameSize = frameSize,
                        fullScreen = false,
                        onToggleFullscreen = { fullScreen = true },
                    )
                }

                if (assistStatus != null) {
                    Text(
                        text = assistStatus!!,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }

                RemoteNavRow()

                TypeBox()

                QualityModeSelector(
                    mode = qualityMode,
                    onSelect = { chosen ->
                        qualityMode = chosen
                        ScreenShareEngine.sendAssistQualityMode(chosen)
                    },
                )

                if (diag.isNotEmpty() || frameStats != null) {
                    InfoSheet(
                        title = stringResource(R.string.cmn_technical),
                        details = {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                if (frameStats != null) {
                                    Text(
                                        text = frameStats!!,
                                        style = MaterialTheme.typography.bodySmall,
                                        fontFamily = FontFamily.Monospace,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                diag.takeLast(6).forEach { line ->
                                    Text(
                                        text = line,
                                        style = MaterialTheme.typography.bodySmall,
                                        fontFamily = FontFamily.Monospace,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        },
                    )
                }

                WideOutlinedButton(
                    text = stringResource(R.string.sk_stop),
                    danger = true,
                    onClick = { stopAsk = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("viewer_stop_watching_button"),
                )
            }

            if (endError != null) {
                Text(
                    text = endError!!,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            BigButton(
                text = stringResource(R.string.btn_end_session),
                danger = true,
                loading = endBusy,
                onClick = {
                    scope.launch {
                        endBusy = true
                        endError = null
                        try {
                            vm.end(session.id)
                        } catch (e: SessionException) {
                            endError = e.localizedMessage(context)
                        } catch (e: Exception) {
                            endError = describeFirestoreError(context, e)
                        } finally {
                            endBusy = false
                        }
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("viewer_end_session_button"),
            )
        }
    }

    if (fullScreen && watching) {
        FullscreenRemoteDialog(
            frameSize = frameSize,
            assistStatus = assistStatus,
            qualityMode = qualityMode,
            onSelectQuality = { chosen ->
                qualityMode = chosen
                ScreenShareEngine.sendAssistQualityMode(chosen)
            },
            onExit = { fullScreen = false },
        )
    }

    if (stopAsk) {
        AlertDialog(
            onDismissRequest = { stopAsk = false },
            title = { Text(stringResource(R.string.sw_title)) },
            text = { Text(stringResource(R.string.sw_body)) },
            confirmButton = {
                TextButton(onClick = {
                    stopAsk = false
                    ScreenShareEngine.stopHelper()
                }) {
                    Text(
                        text = stringResource(R.string.btn_yes_stop),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { stopAsk = false }) {
                    Text(stringResource(R.string.btn_no_continue))
                }
            },
        )
    }
}

@Composable
private fun RemoteNavRow() {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        OutlinedButton(
            onClick = { ScreenShareEngine.sendAssistNav("back") },
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 48.dp)
                .testTag("viewer_nav_back"),
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
        ) {
            Text(
                text = stringResource(R.string.sk_back),
                maxLines = 2,
                softWrap = true,
            )
        }
        OutlinedButton(
            onClick = { ScreenShareEngine.sendAssistNav("home") },
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 48.dp)
                .testTag("viewer_nav_home"),
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
        ) {
            Text(
                text = stringResource(R.string.sk_home),
                maxLines = 2,
                softWrap = true,
            )
        }
        OutlinedButton(
            onClick = { ScreenShareEngine.sendAssistNav("recents") },
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 48.dp)
                .testTag("viewer_nav_recents"),
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
        ) {
            Text(
                text = stringResource(R.string.sk_recents),
                maxLines = 2,
                softWrap = true,
            )
        }
    }
}

@Composable
private fun QualityModeSelector(
    mode: String,
    onSelect: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = stringResource(R.string.ss_quality_mode),
            style = MaterialTheme.typography.labelLarge,
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
        ) {
            AppChip(
                selected = mode == "auto",
                onClick = { onSelect("auto") },
                label = stringResource(R.string.ss_qmode_auto),
                modifier = Modifier.testTag("viewer_quality_auto"),
            )
            AppChip(
                selected = mode == "hd",
                onClick = { onSelect("hd") },
                label = stringResource(R.string.ss_qmode_hd),
                modifier = Modifier.testTag("viewer_quality_hd"),
            )
            AppChip(
                selected = mode == "saver",
                onClick = { onSelect("saver") },
                label = stringResource(R.string.ss_qmode_saver),
                modifier = Modifier.testTag("viewer_quality_saver"),
            )
        }
        Text(
            text = stringResource(
                when (mode) {
                    "hd" -> R.string.ss_qmode_hd_desc
                    "saver" -> R.string.ss_qmode_saver_desc
                    else -> R.string.ss_qmode_auto_desc
                }
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun FullscreenRemoteDialog(
    frameSize: Pair<Int, Int>?,
    assistStatus: String?,
    qualityMode: String,
    onSelectQuality: (String) -> Unit,
    onExit: () -> Unit,
) {
    var typeOpen by remember { mutableStateOf(false) }
    var typedText by rememberSaveable { mutableStateOf("") }

    Dialog(
        onDismissRequest = onExit,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = Color.Black,
            contentColor = Color.White,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    if (assistStatus != null) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(
                                text = assistStatus,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            )
                        }
                    } else {
                        Box(modifier = Modifier.weight(1f))
                    }
                    OutlinedButton(
                        onClick = onExit,
                        shape = CircleShape,
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = Color.White,
                            containerColor = Color.White.copy(alpha = 0.14f),
                        ),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("viewer_exit_fullscreen_button"),
                    ) {
                        Text(
                            text = stringResource(R.string.sk_small),
                            maxLines = 1,
                        )
                    }
                }

                BoxWithConstraints(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    val density = LocalDensity.current
                    val aspect = if (frameSize != null && frameSize.first > 0 && frameSize.second > 0) {
                        frameSize.first.toFloat() / frameSize.second.toFloat()
                    } else {
                        9f / 16f
                    }
                    val availW = constraints.maxWidth.toFloat()
                    val availH = constraints.maxHeight.toFloat()
                    val (fitW, fitH) = if (availW / availH > aspect) {
                        (availH * aspect) to availH
                    } else {
                        availW to (availW / aspect)
                    }
                    val fitWdp = with(density) { fitW.toDp() }
                    val fitHdp = with(density) { fitH.toDp() }

                    VideoSurfaceWithTouch(
                        frameSize = frameSize,
                        fullScreen = true,
                        onToggleFullscreen = onExit,
                        modifier = Modifier.size(width = fitWdp, height = fitHdp),
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                ) {
                    val dockColors = ButtonDefaults.outlinedButtonColors(
                        contentColor = Color.White,
                        containerColor = Color.White.copy(alpha = 0.12f),
                    )
                    OutlinedButton(
                        onClick = { ScreenShareEngine.sendAssistNav("back") },
                        colors = dockColors,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) { Text(stringResource(R.string.sk_back), maxLines = 1) }
                    OutlinedButton(
                        onClick = { ScreenShareEngine.sendAssistNav("home") },
                        colors = dockColors,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) { Text(stringResource(R.string.sk_home), maxLines = 1) }
                    OutlinedButton(
                        onClick = { ScreenShareEngine.sendAssistNav("recents") },
                        colors = dockColors,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) { Text(stringResource(R.string.sk_recents), maxLines = 1) }
                    OutlinedButton(
                        onClick = { typeOpen = true },
                        colors = dockColors,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) { Text(stringResource(R.string.ss_type_open), maxLines = 1) }

                    val nextMode = when (qualityMode) {
                        "auto" -> "hd"
                        "hd" -> "saver"
                        else -> "auto"
                    }
                    val modeLabel = stringResource(
                        when (qualityMode) {
                            "hd" -> R.string.ss_qmode_hd
                            "saver" -> R.string.ss_qmode_saver
                            else -> R.string.ss_qmode_auto
                        }
                    )
                    OutlinedButton(
                        onClick = { onSelectQuality(nextMode) },
                        colors = dockColors,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) { Text(modeLabel, maxLines = 1) }
                }
            }
        }
    }

    if (typeOpen) {
        AlertDialog(
            onDismissRequest = { typeOpen = false },
            title = { Text(stringResource(R.string.td_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = typedText,
                        onValueChange = { typedText = it.take(500) },
                        placeholder = { Text(stringResource(R.string.td_placeholder)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(
                        text = stringResource(R.string.td_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = typedText.isNotBlank(),
                    onClick = {
                        ScreenShareEngine.sendAssistText(typedText)
                        typedText = ""
                        typeOpen = false
                    },
                ) { Text(stringResource(R.string.btn_send)) }
            },
            dismissButton = {
                TextButton(onClick = { typeOpen = false }) {
                    Text(stringResource(R.string.btn_cancel_plain))
                }
            },
        )
    }
}

/**
 * The WebRTC [SurfaceViewRenderer] under a transparent Compose gesture overlay
 * with normalized touch mapping and live visual tap/drag feedback.
 */
@Composable
private fun VideoSurfaceWithTouch(
    frameSize: Pair<Int, Int>?,
    fullScreen: Boolean,
    onToggleFullscreen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var renderer by remember { mutableStateOf<SurfaceViewRenderer?>(null) }
    var dragFrom by remember { mutableStateOf(Offset.Zero) }
    var dragTo by remember { mutableStateOf(Offset.Zero) }
    var dragStartedAt by remember { mutableLongStateOf(0L) }
    var dragging by remember { mutableStateOf(false) }

    var touchIndicator by remember { mutableStateOf<Offset?>(null) }
    var touchIsLong by remember { mutableStateOf(false) }

    LaunchedEffect(touchIndicator, touchIsLong) {
        if (touchIndicator != null) {
            delay(450)
            touchIndicator = null
        }
    }

    val live = ScreenShareEngine.state.collectAsState().value == ShareState.LIVE

    var eglReady by remember { mutableStateOf(ScreenShareEngine.eglBaseContext != null) }
    LaunchedEffect(Unit) {
        while (!eglReady) {
            delay(250)
            eglReady = ScreenShareEngine.eglBaseContext != null
        }
    }

    val aspect = if (frameSize != null && frameSize.first > 0 && frameSize.second > 0) {
        frameSize.first.toFloat() / frameSize.second.toFloat()
    } else {
        9f / 16f
    }

    val tapColor = MaterialTheme.colorScheme.primary
    val longColor = LocalWarningColor.current

    val containerModifier = if (fullScreen) {
        modifier
            .clip(MaterialTheme.shapes.small)
            .background(Color.Black)
    } else if (frameSize == null) {
        modifier
            .fillMaxWidth()
            .aspectRatio(16f / 10f)
            .clip(MaterialTheme.shapes.small)
            .background(Color.Black)
    } else {
        modifier
            .fillMaxWidth()
            .aspectRatio(aspect)
            .clip(MaterialTheme.shapes.small)
            .background(Color.Black)
    }

    Box(modifier = containerModifier) {
        if (eglReady) {
            AndroidView(
                factory = { ctx: Context ->
                    SurfaceViewRenderer(ctx).also { view ->
                        ScreenShareEngine.eglBaseContext?.let { view.init(it, null) }
                        view.setEnableHardwareScaler(true)
                        view.setScalingType(RendererCommon.ScalingType.SCALE_ASPECT_FIT)
                        renderer = view
                        ScreenShareEngine.attachRenderer(view)
                    }
                },
                modifier = Modifier.fillMaxSize(),
            )
        }

        val remoteSurfaceDesc = stringResource(R.string.cd_remote_surface)
        Box(
            modifier = Modifier
                .matchParentSize()
                .semantics { contentDescription = remoteSurfaceDesc }
                .pointerInput(live, frameSize) {
                    if (!live) return@pointerInput
                    detectTapGestures(
                        onTap = { off ->
                            touchIsLong = false
                            touchIndicator = off
                            val (nx, ny) = normInVideo(off, size, frameSize)
                            ScreenShareEngine.sendAssistTap(nx, ny)
                        },
                        onLongPress = { off ->
                            touchIsLong = true
                            touchIndicator = off
                            val (nx, ny) = normInVideo(off, size, frameSize)
                            ScreenShareEngine.sendAssistLongPress(nx, ny)
                        },
                    )
                }
                .pointerInput(live, frameSize) {
                    if (!live) return@pointerInput
                    detectDragGestures(
                        onDragStart = { off ->
                            dragFrom = off
                            dragTo = off
                            dragStartedAt = System.currentTimeMillis()
                            dragging = true
                        },
                        onDrag = { change, _ ->
                            dragTo = change.position
                        },
                        onDragEnd = {
                            dragging = false
                            val dur = (System.currentTimeMillis() - dragStartedAt)
                                .coerceIn(80L, 2_000L)
                            val (nx1, ny1) = normInVideo(dragFrom, size, frameSize)
                            val (nx2, ny2) = normInVideo(dragTo, size, frameSize)
                            ScreenShareEngine.sendAssistSwipe(nx1, ny1, nx2, ny2, dur)
                        },
                        onDragCancel = { dragging = false },
                    )
                },
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                touchIndicator?.let { pt ->
                    val ringColor = if (touchIsLong) longColor else tapColor
                    drawCircle(
                        color = ringColor.copy(alpha = 0.28f),
                        radius = if (touchIsLong) 34.dp.toPx() else 24.dp.toPx(),
                        center = pt,
                    )
                    drawCircle(
                        color = Color.White.copy(alpha = 0.9f),
                        radius = if (touchIsLong) 34.dp.toPx() else 24.dp.toPx(),
                        center = pt,
                        style = Stroke(width = 2.5.dp.toPx()),
                    )
                }
                if (dragging) {
                    drawLine(
                        color = tapColor.copy(alpha = 0.9f),
                        start = dragFrom,
                        end = dragTo,
                        strokeWidth = 4.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                    drawCircle(
                        color = Color.White,
                        radius = 10.dp.toPx(),
                        center = dragTo,
                    )
                }
            }
        }

        if (live) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.tertiary,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(10.dp),
            ) {
                Text(
                    text = stringResource(R.string.loc_fresh_live),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onTertiary,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                )
            }
        }

        if (!fullScreen) {
            OutlinedButton(
                onClick = onToggleFullscreen,
                shape = CircleShape,
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = Color.White,
                    containerColor = Color.Black.copy(alpha = 0.65f),
                ),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp)
                    .heightIn(min = 48.dp)
                    .testTag("viewer_fullscreen_button"),
            ) {
                Text(
                    text = stringResource(R.string.sk_full),
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                )
            }
        }

        if (frameSize != null && frameSize.first > 0 && frameSize.second > 0) {
            Surface(
                shape = CircleShape,
                color = Color.Black.copy(alpha = 0.6f),
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(10.dp),
            ) {
                Text(
                    text = "${frameSize.first}×${frameSize.second}",
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                )
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            ScreenShareEngine.detachRenderer()
            renderer?.release()
            renderer = null
        }
    }
}

private fun normInVideo(
    off: Offset,
    box: IntSize,
    frameSize: Pair<Int, Int>?,
): Pair<Double, Double> {
    val bw = box.width.toFloat()
    val bh = box.height.toFloat()
    if (bw <= 0f || bh <= 0f) return 0.5 to 0.5
    val videoAspect = if (frameSize != null && frameSize.first > 0 && frameSize.second > 0) {
        frameSize.first.toFloat() / frameSize.second.toFloat()
    } else {
        bw / bh
    }
    var w = bw
    var h = bh
    var ox = 0f
    var oy = 0f
    val boxAspect = bw / bh
    if (boxAspect > videoAspect) {
        w = bh * videoAspect
        ox = (bw - w) / 2f
    } else if (boxAspect < videoAspect) {
        h = bw / videoAspect
        oy = (bh - h) / 2f
    }
    val nx = ((off.x - ox) / w).coerceIn(0f, 1f)
    val ny = ((off.y - oy) / h).coerceIn(0f, 1f)
    return nx.toDouble() to ny.toDouble()
}

@Composable
private fun TypeBox() {
    var text by rememberSaveable { mutableStateOf("") }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = stringResource(R.string.td_title),
            style = MaterialTheme.typography.titleSmall,
        )
        OutlinedTextField(
            value = text,
            onValueChange = { text = it.take(500) },
            placeholder = { Text(stringResource(R.string.td_placeholder)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Text(
            text = stringResource(R.string.td_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        WideOutlinedButton(
            text = stringResource(R.string.btn_send),
            enabled = text.isNotBlank(),
            onClick = {
                ScreenShareEngine.sendAssistText(text)
                text = ""
            },
            modifier = Modifier
                .fillMaxWidth()
                .testTag("viewer_type_send_button"),
        )
    }
}

@Composable
fun LiveRecipientStack(
    info: String?,
    frameStats: String?,
    showAssistGuide: Boolean,
    centered: Boolean = false,
    onAssistReadyChanged: (Boolean) -> Unit = {},
) {
    val context = LocalContext.current
    var assistReady by remember { mutableStateOf(AssistSetup.isAssistEnabled(context)) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                assistReady = AssistSetup.isAssistEnabled(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    var guideOpen by remember { mutableStateOf(false) }

    Text(
        text = info ?: stringResource(R.string.ss_info_live_share),
        style = MaterialTheme.typography.bodyMedium,
        textAlign = if (centered) TextAlign.Center else null,
        modifier = Modifier.fillMaxWidth(),
    )
    Text(
        text = stringResource(R.string.ss_preview_label),
        style = MaterialTheme.typography.labelLarge,
        modifier = Modifier.fillMaxWidth(),
    )
    SelfPreview()
    if (frameStats != null) {
        Text(
            text = frameStats,
            style = MaterialTheme.typography.bodySmall,
            fontFamily = FontFamily.Monospace,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = if (centered) TextAlign.Center else null,
            modifier = Modifier.fillMaxWidth(),
        )
    }
    PermissionStatusPill(
        label = stringResource(if (assistReady) R.string.trans_touch_on else R.string.trans_touch_watch_only),
        icon = AppIcons.Accessibility,
        tone = if (assistReady) ConnectionTone.GREEN else ConnectionTone.AMBER,
    )
    if (showAssistGuide && !assistReady) {
        SecondaryPillButton(
            text = stringResource(R.string.btn_turn_on_assist),
            onClick = { guideOpen = true },
        )
        if (guideOpen) {
            com.family.remote.support.AssistSetupGuide(
                onDismiss = {
                    guideOpen = false
                    assistReady = AssistSetup.isAssistEnabled(context)
                },
            )
        }
    }
    LaunchedEffect(assistReady) {
        onAssistReadyChanged(assistReady)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RecipientShareCard(session: SessionView, user: FirebaseUser) {
    val context = LocalContext.current
    val brand = LocalBrandColors.current

    val engineState by ScreenShareEngine.state.collectAsState()
    val info by ScreenShareEngine.info.collectAsState()
    val frameStats by ScreenShareEngine.frameStats.collectAsState()
    val assistDropped by ScreenShareEngine.assistDropped.collectAsState()

    val sharing = engineState !in setOf(ShareState.IDLE, ShareState.ENDED)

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

    LaunchedEffect(session.id, session.status) {
        if (session.status != "ACTIVE" &&
            ScreenShareEngine.state.value != ShareState.IDLE
        ) {
            ScreenShareService.stop(context.applicationContext)
        }
    }

    WhiteCard(
        borderColor = if (sharing) brand.greenFg.copy(alpha = 0.4f) else brand.cardBorder,
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(16.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                PastelCircleIcon(
                    icon = AppIcons.Smartphone,
                    bgColor = if (sharing) brand.greenBg else brand.blueBg,
                    iconTint = if (sharing) brand.greenFg else brand.blueFg,
                    size = 40.dp,
                    iconSize = 20.dp,
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.btn_share_screen),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = stringResource(R.string.ss_share_warn),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (!sharing) {
                BigButton(
                    text = stringResource(R.string.btn_share_screen),
                    onClick = {
                        val mpm = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE)
                            as? MediaProjectionManager ?: return@BigButton
                        projectionLauncher.launch(mpm.createScreenCaptureIntent())
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("recipient_share_screen_button"),
                )
            } else {
                var assistNow by remember { mutableStateOf(AssistSetup.isAssistEnabled(context)) }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    PermissionStatusPill(
                        label = stringResource(R.string.trans_screen_live),
                        icon = AppIcons.Smartphone,
                        tone = ConnectionTone.GREEN,
                    )
                    PermissionStatusPill(
                        label = stringResource(R.string.trans_loc_notif_bar),
                        icon = AppIcons.ShieldCheck,
                        tone = ConnectionTone.BLUE,
                    )
                }
                LiveRecipientStack(
                    info = info,
                    frameStats = frameStats,
                    showAssistGuide = false,
                    onAssistReadyChanged = { assistNow = it },
                )
                if (!assistNow && assistDropped > 0) {
                    AssistOffBanner()
                }

                BigButton(
                    text = stringResource(R.string.btn_stop_sharing),
                    danger = true,
                    onClick = { ScreenShareService.stop(context.applicationContext) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("recipient_stop_sharing_button"),
                )
            }
        }
    }
}

@Composable
internal fun SelfPreview() {
    var renderer by remember { mutableStateOf<SurfaceViewRenderer?>(null) }
    var eglReady by remember { mutableStateOf(ScreenShareEngine.eglBaseContext != null) }
    LaunchedEffect(Unit) {
        while (!eglReady) {
            delay(250)
            eglReady = ScreenShareEngine.eglBaseContext != null
        }
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 120.dp, max = 220.dp)
            .clip(MaterialTheme.shapes.small)
            .background(Color.Black)
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant,
                shape = RoundedCornerShape(8.dp),
            ),
    ) {
        if (eglReady) {
            AndroidView(
                factory = { ctx: Context ->
                    SurfaceViewRenderer(ctx).also { view ->
                        ScreenShareEngine.eglBaseContext?.let { view.init(it, null) }
                        view.setEnableHardwareScaler(true)
                        view.setScalingType(RendererCommon.ScalingType.SCALE_ASPECT_FIT)
                        renderer = view
                        ScreenShareEngine.attachLocalPreview(view)
                    }
                },
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            ScreenShareEngine.detachLocalPreview()
            renderer?.release()
            renderer = null
        }
    }
}

@Composable
private fun AssistOffBanner() {
    var guideOpen by remember { mutableStateOf(false) }
    Surface(
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.errorContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(R.string.ss_tap_warning),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
            )
            BigButton(
                text = stringResource(R.string.btn_turn_on_assist),
                onClick = { guideOpen = true },
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                text = stringResource(R.string.ss_setup_once),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
            )
        }
    }
    if (guideOpen) {
        com.family.remote.support.AssistSetupGuide(onDismiss = { guideOpen = false })
    }
}
