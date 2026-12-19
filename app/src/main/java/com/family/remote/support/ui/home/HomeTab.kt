package com.family.remote.support.ui.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.family.remote.support.AssistSetup
import com.family.remote.support.Nicknames
import com.family.remote.support.NotificationsLog
import com.family.remote.support.PresenceView
import com.family.remote.support.R
import com.family.remote.support.REL_KIND_GUEST
import com.family.remote.support.RelationshipView
import com.family.remote.support.ScreenShareEngine
import com.family.remote.support.ServerClock
import com.family.remote.support.SessionException
import com.family.remote.support.SessionView
import com.family.remote.support.ShareState
import com.family.remote.support.describeFirestoreError
import com.family.remote.support.localizedMessage
import com.family.remote.support.notifRouteFor
import com.family.remote.support.readPermChecklist
import com.family.remote.support.ui.LocalBrandColors
import com.family.remote.support.ui.LocalWarningColor
import com.family.remote.support.ui.components.AppIcons
import com.family.remote.support.ui.components.AppListTile
import com.family.remote.support.ui.components.BigButton
import com.family.remote.support.ui.components.ConnectionTone
import com.family.remote.support.ui.components.CountdownChip
import com.family.remote.support.ui.components.ErrorPanel
import com.family.remote.support.ui.components.Fmt
import com.family.remote.support.ui.components.KindChip
import com.family.remote.support.ui.components.LiveLocationDisclosureBanner
import com.family.remote.support.ui.components.LoadingSkeleton
import com.family.remote.support.ui.components.PastelCircleIcon
import com.family.remote.support.ui.components.PermissionStatusPill
import com.family.remote.support.ui.components.PipelineNode
import com.family.remote.support.ui.components.PresenceKind
import com.family.remote.support.ui.components.PrimaryPillButton
import com.family.remote.support.ui.components.SecondaryPillButton
import com.family.remote.support.ui.components.StatusBadge
import com.family.remote.support.ui.components.TwoPhoneConnectionCard
import com.family.remote.support.ui.components.WhiteCard
import com.family.remote.support.ui.components.appLocale
import com.family.remote.support.ui.components.notifEventLabel
import com.family.remote.support.ui.components.presenceMeta
import com.family.remote.support.ui.components.relTime
import com.family.remote.support.ui.components.tickingNow
import com.family.remote.support.ui.nav.AppRoutes
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.launch

@Composable
fun HomeTab(
    user: FirebaseUser,
    vm: HomeViewModel,
    onOpenRoute: (String) -> Unit,
) {
    val ui by vm.ui.collectAsState()
    val context = LocalContext.current
    val brand = LocalBrandColors.current
    val events by NotificationsLog.events.collectAsState()
    val scope = rememberCoroutineScope()
    var ringPickerOpen by rememberSaveable { mutableStateOf(false) }
    var ringConfirmRelId by rememberSaveable { mutableStateOf<String?>(null) }
    var ringBusy by remember { mutableStateOf(false) }
    var ringFeedback by remember { mutableStateOf<String?>(null) }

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

    val incomingAsk = ui.sessions.firstOrNull {
        it.status == "REQUESTED" && it.recipientUid == user.uid
    }
    val outgoingAsk = ui.sessions.firstOrNull {
        it.status == "REQUESTED" && it.helperUid == user.uid
    }
    val active = ui.sessions.firstOrNull { it.status == "ACTIVE" }

    val engineState by ScreenShareEngine.state.collectAsState()
    val sharingNow = engineState !in setOf(ShareState.IDLE, ShareState.ENDED)

    when {
        ui.loading && ui.rels.isEmpty() && ui.sessions.isEmpty() ->
            LoadingSkeleton(rows = 4, modifier = Modifier.fillMaxSize())
        ui.error != null && ui.rels.isEmpty() && ui.sessions.isEmpty() ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
            ) {
                ErrorPanel(
                    message = describeFirestoreError(context, ui.error!!),
                    onRetry = vm::retry,
                )
            }
        else -> Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            val who = com.family.remote.support.UserIdentity.myPublicName(context, user)

            // ── 1. Hero Card (frosted top banner + scenic hillside illustration) ──
            HomeHeroCard(who = who)

            var bannerTick by remember { mutableIntStateOf(0) }
            LiveLocationDisclosureBanner(
                myUid = user.uid,
                rels = ui.rels,
                onManageTracking = { onOpenRoute(AppRoutes.TRACKING) },
                onStopped = { bannerTick++ },
            )
            // Keep bannerTick read so recomposition refreshes immediately after Stop.
            if (bannerTick < 0) Spacer(Modifier.height(0.dp))

            ui.error?.let {
                ErrorPanel(
                    message = describeFirestoreError(context, it),
                    onRetry = vm::retry,
                )
            }

            if (incomingAsk != null) ConsentCard(incomingAsk, vm, onOpenRoute)

            if (active != null) {
                LiveHintCard(active, user.uid, vm, onOpenRoute)
                if (active.recipientUid == user.uid) {
                    if (sharingNow) {
                        RecipientShareCard(session = active, user = user)
                    } else {
                        SessionFlowLauncher(
                            onOpen = { onOpenRoute(AppRoutes.sessionFlow(active.id)) },
                        )
                    }
                }
            } else if (outgoingAsk != null) {
                AwaitingCard(outgoingAsk, vm)
            }

            if (!perms.allDone) {
                SetupIncompleteBanner(
                    doneCount = perms.doneCount,
                    onClick = { onOpenRoute(AppRoutes.ADD_PERMISSIONS) },
                )
            }

            // ── 2. Three Summary Stat Tiles (Devices · Online · Offline) ──
            val activeRels = ui.rels
                .filter { it.status == "ACTIVE" && it.guestLive }
                .sortedByDescending { it.kind != REL_KIND_GUEST }
            val now = tickingNow(30_000L)
            val onlineCount = activeRels.count { rel ->
                presenceMeta(ui.presence[rel.id], now).first == PresenceKind.ONLINE
            }
            val offlineCount = (activeRels.size - onlineCount).coerceAtLeast(0)

            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                SummaryStatTile(
                    icon = AppIcons.FamilyGroup,
                    bg = brand.blueBg,
                    fg = brand.blueFg,
                    count = activeRels.size.toString(),
                    label = stringResource(R.string.home_stat_devices),
                    onClick = { onOpenRoute(AppRoutes.FAMILY) },
                    modifier = Modifier.weight(1f),
                )
                SummaryStatTile(
                    icon = Icons.Filled.CheckCircle,
                    bg = brand.greenBg,
                    fg = brand.greenFg,
                    count = onlineCount.toString(),
                    label = stringResource(R.string.home_stat_online),
                    onClick = { onOpenRoute(AppRoutes.FAMILY) },
                    modifier = Modifier.weight(1f),
                )
                SummaryStatTile(
                    icon = Icons.Filled.CheckCircle,
                    bg = brand.slateBg,
                    fg = brand.slateFg,
                    count = offlineCount.toString(),
                    label = stringResource(R.string.home_stat_offline),
                    onClick = { onOpenRoute(AppRoutes.FAMILY) },
                    modifier = Modifier.weight(1f),
                )
            }

            // ── 3. My Devices ──
            SectionHeaderRow(
                title = stringResource(R.string.home_my_devices),
                actionText = stringResource(R.string.home_view_all),
                onAction = { onOpenRoute(AppRoutes.FAMILY) },
            )
            if (activeRels.isEmpty()) {
                FirstFamilyCard(onOpenRoute = onOpenRoute)
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    activeRels.take(2).forEach { rel ->
                        HomeDeviceCard(
                            myUid = user.uid,
                            rel = rel,
                            presence = ui.presence[rel.id],
                            now = now,
                            onClick = { onOpenRoute(AppRoutes.familyDetail(rel.id)) },
                        )
                    }
                }
            }

            // ── 4. Quick Actions ──
            Text(
                text = stringResource(R.string.home_quick_actions),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                QuickActionTile(
                    icon = Icons.Filled.LocationOn,
                    bg = brand.blueBg,
                    fg = brand.blueFg,
                    label = stringResource(R.string.home_live_location),
                    onClick = { onOpenRoute(AppRoutes.TRACKING) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("home_qa_tracking"),
                )
                QuickActionTile(
                    icon = AppIcons.Headset,
                    bg = brand.greenBg,
                    fg = brand.greenFg,
                    label = stringResource(R.string.home_remote_assist),
                    onClick = { onOpenRoute(AppRoutes.HOME_SESSIONS) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("home_qa_assist"),
                )
                QuickActionTile(
                    icon = AppIcons.BellRing,
                    bg = MaterialTheme.colorScheme.errorContainer,
                    fg = MaterialTheme.colorScheme.error,
                    label = stringResource(R.string.fmd_qa_label),
                    onClick = { ringPickerOpen = true },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("home_qa_find_device"),
                )
                QuickActionTile(
                    icon = Icons.Filled.Notifications,
                    bg = brand.amberBg,
                    fg = brand.amberFg,
                    label = stringResource(R.string.notif_title),
                    onClick = { onOpenRoute(AppRoutes.NOTIFICATIONS) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("home_qa_notifications"),
                )
            }
            if (ringFeedback != null) {
                Text(
                    text = ringFeedback!!,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }

            // ── 5. Recent Activity ──
            SectionHeaderRow(
                title = stringResource(R.string.home_recent_activity),
                actionText = stringResource(R.string.home_view_all),
                onAction = { onOpenRoute(AppRoutes.NOTIFICATIONS) },
                actionTag = "home_see_all_sessions_button",
            )
            RecentActivitySection(
                myUid = user.uid,
                ui = ui,
                events = events,
                now = now,
                onOpenRoute = onOpenRoute,
            )
        }
    }

    if (ringPickerOpen) {
        val familyRels = ui.rels.filter { it.status == "ACTIVE" && it.kind != REL_KIND_GUEST }
        val fallbackName = stringResource(R.string.shell_member)
        AlertDialog(
            onDismissRequest = { ringPickerOpen = false },
            icon = {
                PastelCircleIcon(
                    icon = AppIcons.BellRing,
                    bgColor = MaterialTheme.colorScheme.errorContainer,
                    iconTint = MaterialTheme.colorScheme.error,
                    size = 44.dp,
                    iconSize = 22.dp,
                )
            },
            title = { Text(stringResource(R.string.fmd_picker_title)) },
            text = {
                if (familyRels.isEmpty()) {
                    Text(stringResource(R.string.fmd_no_family_devices))
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        familyRels.forEach { rel ->
                            val counterpart = if (rel.helperUid == user.uid) rel.recipientEmail else rel.helperEmail
                            val devName = Nicknames.displayName(
                                context,
                                rel.id,
                                counterpart,
                                fallbackName,
                                rel.recipientDeviceModel,
                            )
                            val ringing = ui.outgoingRings.firstOrNull { it.relId == rel.id }
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (ringing != null) {
                                    MaterialTheme.colorScheme.errorContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable(enabled = !ringBusy) {
                                        if (ringing != null) {
                                            ringPickerOpen = false
                                            scope.launch {
                                                ringBusy = true
                                                val res = vm.stopRing(ringing.id)
                                                ringBusy = false
                                                ringFeedback = if (res.isSuccess) {
                                                    context.getString(R.string.fmd_stopped_notice)
                                                } else {
                                                    describeFirestoreError(
                                                        context,
                                                        res.exceptionOrNull() as? Exception ?: Exception("failed"),
                                                    )
                                                }
                                            }
                                        } else {
                                            ringPickerOpen = false
                                            ringConfirmRelId = rel.id
                                        }
                                    }
                                    .testTag("fmd_pick_${rel.id}"),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 52.dp)
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                ) {
                                    Icon(
                                        imageVector = if (ringing != null) AppIcons.BellRing else AppIcons.Smartphone,
                                        contentDescription = null,
                                        tint = if (ringing != null) {
                                            MaterialTheme.colorScheme.error
                                        } else {
                                            brand.blueFg
                                        },
                                        modifier = Modifier.size(22.dp),
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = devName,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = stringResource(
                                                if (ringing != null) R.string.fmd_tap_to_stop else R.string.fmd_tap_to_ring,
                                            ),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (ringing != null) {
                                                MaterialTheme.colorScheme.error
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { ringPickerOpen = false }) {
                    Text(stringResource(R.string.set_cancel))
                }
            },
        )
    }

    val confirmRel = ringConfirmRelId?.let { id -> ui.rels.firstOrNull { it.id == id } }
    if (confirmRel != null) {
        val counterpart = if (confirmRel.helperUid == user.uid) confirmRel.recipientEmail else confirmRel.helperEmail
        val devName = Nicknames.displayName(
            context,
            confirmRel.id,
            counterpart,
            stringResource(R.string.shell_member),
            confirmRel.recipientDeviceModel,
        )
        AlertDialog(
            onDismissRequest = { ringConfirmRelId = null },
            icon = {
                PastelCircleIcon(
                    icon = AppIcons.BellRing,
                    bgColor = MaterialTheme.colorScheme.errorContainer,
                    iconTint = MaterialTheme.colorScheme.error,
                    size = 44.dp,
                    iconSize = 22.dp,
                )
            },
            title = { Text(stringResource(R.string.fmd_confirm_title, devName)) },
            text = { Text(stringResource(R.string.fmd_confirm_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        ringConfirmRelId = null
                        scope.launch {
                            ringBusy = true
                            val res = vm.ringDevice(confirmRel, devName)
                            ringBusy = false
                            ringFeedback = if (res.isSuccess) {
                                context.getString(R.string.fmd_sent_notice, devName)
                            } else {
                                val ex = res.exceptionOrNull()
                                if (ex is com.family.remote.support.RingAlertException && ex.code == "cooldown") {
                                    context.getString(R.string.fmd_cooldown_error)
                                } else {
                                    describeFirestoreError(context, ex as? Exception ?: Exception("failed"))
                                }
                            }
                        }
                    },
                    modifier = Modifier.testTag("home_ring_confirm_button"),
                ) {
                    Text(
                        text = stringResource(R.string.fmd_ring_now),
                        color = MaterialTheme.colorScheme.error,
                        fontWeight = FontWeight.Bold,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { ringConfirmRelId = null }) {
                    Text(stringResource(R.string.set_cancel))
                }
            },
        )
    }
}

@Composable
private fun HomeHeroCard(who: String) {
    val brand = LocalBrandColors.current
    WhiteCard(shape = RoundedCornerShape(22.dp)) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                brand.blueBg.copy(alpha = 0.85f),
                                MaterialTheme.colorScheme.surface,
                            )
                        )
                    )
                    .padding(horizontal = 16.dp, vertical = 14.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(
                            text = stringResource(R.string.home_hero_hello, who),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = stringResource(R.string.home_hero_safe),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    PastelCircleIcon(
                        icon = AppIcons.ShieldCheck,
                        bgColor = brand.greenBg,
                        iconTint = brand.greenFg,
                        size = 48.dp,
                        iconSize = 26.dp,
                    )
                }
            }
            Image(
                painter = painterResource(R.drawable.img_home_hero),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(148.dp),
            )
        }
    }
}

@Composable
private fun SummaryStatTile(
    icon: ImageVector,
    bg: Color,
    fg: Color,
    count: String,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = bg,
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .clickable(role = Role.Button, onClick = onClick),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 12.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(26.dp),
            )
            Text(
                text = count,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun SectionHeaderRow(
    title: String,
    actionText: String,
    onAction: () -> Unit,
    actionTag: String? = null,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.weight(1f),
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .then(if (actionTag != null) Modifier.testTag(actionTag) else Modifier)
                .clickable(role = Role.Button, onClick = onAction)
                .padding(horizontal = 8.dp, vertical = 6.dp),
        ) {
            Text(
                text = actionText,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
            )
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun HomeDeviceCard(
    myUid: String,
    rel: RelationshipView,
    presence: PresenceView?,
    now: Long,
    onClick: () -> Unit,
) {
    val context = LocalContext.current
    val brand = LocalBrandColors.current
    val counterpart = if (rel.helperUid == myUid) rel.recipientEmail else rel.helperEmail
    val name = Nicknames.displayName(
        context,
        rel.id,
        counterpart,
        stringResource(R.string.shell_member),
        rel.recipientDeviceModel,
    )
    val (tone, presenceLabel) = presenceMeta(presence, now)
    val dotColor = if (tone == PresenceKind.ONLINE) brand.onlineDot else brand.offlineDot
    val seenText = if (presence != null && presence.heartbeatAtMillis > 0L) {
        "$presenceLabel • ${relTime(presence.heartbeatAtMillis, now)}"
    } else {
        presenceLabel
    }

    WhiteCard(
        modifier = Modifier
            .clip(RoundedCornerShape(20.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .testTag("rel_row_${rel.id}"),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = brand.blueBg,
                modifier = Modifier.size(width = 48.dp, height = 52.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = AppIcons.Smartphone,
                        contentDescription = null,
                        tint = brand.blueFg,
                        modifier = Modifier.size(26.dp),
                    )
                }
            }
            Column(
                verticalArrangement = Arrangement.spacedBy(3.dp),
                modifier = Modifier.weight(1f),
            ) {
                Text(
                    text = name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .background(dotColor, CircleShape),
                    )
                    Text(
                        text = seenText,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (tone == PresenceKind.ONLINE) brand.greenFg else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(34.dp)
                    .background(brand.blueBg, CircleShape),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = brand.blueFg,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
private fun QuickActionTile(
    icon: ImageVector,
    bg: Color,
    fg: Color,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = bg,
        modifier = modifier
            .heightIn(min = 104.dp)
            .clip(RoundedCornerShape(18.dp))
            .clickable(role = Role.Button, onClick = onClick),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 12.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(24.dp),
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun RecentActivitySection(
    myUid: String,
    ui: HomeViewModel.UiState,
    events: List<com.family.remote.support.NotifEvent>,
    now: Long,
    onOpenRoute: (String) -> Unit,
) {
    val brand = LocalBrandColors.current
    val recentSessions = (ui.sessions + ui.finished).take(2)
    val recentEvents = events.take(3)

    if (recentSessions.isEmpty() && recentEvents.isEmpty()) {
        WhiteCard {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.padding(14.dp),
            ) {
                PastelCircleIcon(
                    icon = Icons.Filled.Info,
                    bgColor = brand.blueBg,
                    iconTint = brand.blueFg,
                    size = 40.dp,
                    iconSize = 20.dp,
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.feed_empty_title),
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(
                        text = stringResource(R.string.feed_empty_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        return
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (recentEvents.isNotEmpty()) {
            recentEvents.forEach { ev ->
                val isLoc = ev.type.startsWith("sharing") || ev.type == "place_alert"
                val isRing = ev.type.startsWith("ring_")
                WhiteCard(
                    modifier = Modifier
                        .clip(RoundedCornerShape(18.dp))
                        .clickable { onOpenRoute(notifRouteFor(ev.type, ev.arg2)) },
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                    ) {
                        PastelCircleIcon(
                            icon = when {
                                isRing -> AppIcons.BellRing
                                isLoc -> Icons.Filled.LocationOn
                                else -> Icons.Filled.CheckCircle
                            },
                            bgColor = if (isRing) MaterialTheme.colorScheme.errorContainer else brand.greenBg,
                            iconTint = if (isRing) MaterialTheme.colorScheme.error else brand.greenFg,
                            size = 40.dp,
                            iconSize = 20.dp,
                        )
                        Column(
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(
                                text = notifEventLabel(ev),
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = relTime(ev.at, now),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        } else {
            recentSessions.forEach { session ->
                if (session.status == "ACTIVE" || session.status == "REQUESTED") {
                    OpenSessionRow(myUid, session, onOpenRoute)
                } else {
                    FinishedSessionRow(myUid, session, onOpenRoute)
                }
            }
        }
    }
}

@Composable
private fun SetupIncompleteBanner(
    doneCount: Int,
    onClick: () -> Unit,
) {
    val brand = LocalBrandColors.current
    WhiteCard(
        shape = RoundedCornerShape(20.dp),
        borderColor = brand.amberFg.copy(alpha = 0.45f),
        modifier = Modifier
            .clip(RoundedCornerShape(20.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .testTag("home_setup_banner"),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 60.dp)
                .padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
            PastelCircleIcon(
                icon = Icons.Filled.Warning,
                bgColor = brand.amberBg,
                iconTint = brand.amberFg,
                size = 40.dp,
                iconSize = 20.dp,
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = stringResource(R.string.home_setup_pending, doneCount),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = stringResource(R.string.home_setup_pending_sub),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = brand.amberFg,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ConsentCard(session: SessionView, vm: HomeViewModel, onOpenRoute: (String) -> Unit) {
    val context = LocalContext.current
    val brand = LocalBrandColors.current
    val scope = rememberCoroutineScope()
    val locale = appLocale()
    val now = tickingNow()
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    val helperName = Nicknames.displayName(
        context,
        session.relId,
        session.helperEmail,
        stringResource(R.string.shell_member),
        session.recipientDeviceModel,
    )
    val left = session.respondDeadlineMillis - now

    if (left < -2_000L) {
        LaunchedEffect(session.id) { vm.expireIfStale(session) }
    }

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

    WhiteCard(
        shape = RoundedCornerShape(22.dp),
        borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.4f),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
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
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = stringResource(R.string.cons_body, helperName),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = if (session.recipientDeviceModel.isNotBlank()) {
                            stringResource(R.string.cons_from_device, helperName, session.recipientDeviceModel)
                        } else {
                            helperName
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                CountdownChip(
                    timeText = Fmt.mmss(left, locale),
                    label = stringResource(R.string.cd_expires),
                    remainingMillis = left,
                )
            }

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

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                PermissionStatusPill(
                    label = stringResource(R.string.trans_screen_capture_note),
                    icon = AppIcons.ShieldCheck,
                    tone = ConnectionTone.BLUE,
                )
                if (session.kind == REL_KIND_GUEST) {
                    PermissionStatusPill(
                        label = stringResource(R.string.ph_kind_guest_short),
                        icon = Icons.Filled.Info,
                        tone = ConnectionTone.AMBER,
                    )
                }
            }

            Text(
                text = stringResource(R.string.trans_consent_what_shared, helperName),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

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

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                BigButton(
                    text = stringResource(R.string.sf_consent_open),
                    onClick = { onOpenRoute(AppRoutes.sessionFlow(session.id)) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("home_consent_allow_button"),
                )
                SecondaryPillButton(
                    text = stringResource(R.string.btn_deny),
                    danger = true,
                    onClick = { act { vm.deny(session.id) } },
                    enabled = !busy,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("home_consent_deny_button"),
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LiveHintCard(
    session: SessionView,
    myUid: String,
    vm: HomeViewModel,
    onOpenRoute: (String) -> Unit,
) {
    val context = LocalContext.current
    val brand = LocalBrandColors.current
    val scope = rememberCoroutineScope()
    val locale = appLocale()
    val now = tickingNow()
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    val isHelper = session.helperUid == myUid
    val counterpartEmail = if (isHelper) session.recipientEmail else session.helperEmail
    val counterpartName = Nicknames.displayName(
        context,
        session.relId,
        counterpartEmail,
        stringResource(R.string.shell_member),
        session.recipientDeviceModel,
    )
    val left = session.sessionEndsAtMillis - now
    val engineState by ScreenShareEngine.state.collectAsState()
    val videoLive = engineState == ShareState.LIVE || engineState == ShareState.CONNECTING
    val assistReady = remember(isHelper) { AssistSetup.isAssistEnabled(context) }

    WhiteCard(
        shape = RoundedCornerShape(22.dp),
        borderColor = brand.greenFg.copy(alpha = 0.45f),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                PastelCircleIcon(
                    icon = AppIcons.Headset,
                    bgColor = brand.greenBg,
                    iconTint = brand.greenFg,
                    size = 40.dp,
                    iconSize = 20.dp,
                )
                Text(
                    text = if (isHelper) {
                        stringResource(R.string.lh_live_title)
                    } else {
                        stringResource(R.string.feed_active_mine, counterpartName)
                    },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = stringResource(
                        R.string.lh_ends_at,
                        Fmt.clockTime(session.sessionEndsAtMillis, locale),
                        Fmt.mmss(left, locale),
                    ),
                    style = MaterialTheme.typography.labelMedium,
                    color = brand.greenFg,
                )
            }

            TwoPhoneConnectionCard(
                leftTitle = if (isHelper) stringResource(R.string.conn_this_phone) else counterpartName,
                leftRole = stringResource(R.string.conn_role_helping),
                rightTitle = if (isHelper) counterpartName else stringResource(R.string.conn_this_phone),
                rightRole = stringResource(R.string.conn_role_receiving),
                bridgeLabel = stringResource(R.string.conn_bridge_live),
                bridgeTone = ConnectionTone.GREEN,
                leftHighlight = isHelper,
                directionRight = true,
                pipelineSteps = listOf(
                    PipelineNode(stringResource(R.string.pipe_step_request), done = true),
                    PipelineNode(stringResource(R.string.pipe_step_approve), done = true),
                    PipelineNode(stringResource(R.string.pipe_step_live), done = true, active = true),
                ),
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                PermissionStatusPill(
                    label = stringResource(
                        if (videoLive) R.string.trans_screen_live else R.string.trans_screen_off,
                    ),
                    icon = AppIcons.Smartphone,
                    tone = if (videoLive) ConnectionTone.GREEN else ConnectionTone.BLUE,
                )
                if (!isHelper) {
                    PermissionStatusPill(
                        label = stringResource(
                            if (assistReady) R.string.trans_touch_on else R.string.trans_touch_watch_only,
                        ),
                        icon = AppIcons.Accessibility,
                        tone = if (assistReady) ConnectionTone.BLUE else ConnectionTone.AMBER,
                    )
                }
            }

            Text(
                text = if (isHelper) {
                    stringResource(R.string.lh_helper_note, counterpartName, session.recipientDeviceModel)
                } else {
                    stringResource(R.string.lh_recipient_note)
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (error != null) {
                Text(
                    text = error!!,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (isHelper) {
                    BigButton(
                        text = stringResource(R.string.btn_return_session),
                        onClick = { onOpenRoute(AppRoutes.homeSession(session.id)) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("home_return_session_button"),
                    )
                }
                SecondaryPillButton(
                    text = stringResource(R.string.btn_end_session),
                    danger = true,
                    onClick = {
                        if (busy) return@SecondaryPillButton
                        scope.launch {
                            busy = true
                            error = null
                            try {
                                vm.end(session.id)
                            } catch (e: SessionException) {
                                error = e.localizedMessage(context)
                            } catch (e: Exception) {
                                error = describeFirestoreError(context, e)
                            } finally {
                                busy = false
                            }
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("home_end_session_button"),
                )
            }
        }
    }
}

@Composable
private fun AwaitingCard(session: SessionView, vm: HomeViewModel) {
    val context = LocalContext.current
    val brand = LocalBrandColors.current
    val scope = rememberCoroutineScope()
    val locale = appLocale()
    val now = tickingNow()
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    val recipientEmail = session.recipientEmail
    val name = Nicknames.displayName(
        context,
        session.relId,
        recipientEmail,
        stringResource(R.string.shell_member),
        session.recipientDeviceModel,
    )
    val left = session.respondDeadlineMillis - now
    if (left < -2_000L) {
        LaunchedEffect(session.id) { vm.expireIfStale(session) }
    }

    WhiteCard(
        shape = RoundedCornerShape(22.dp),
        borderColor = brand.amberFg.copy(alpha = 0.45f),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            TwoPhoneConnectionCard(
                leftTitle = stringResource(R.string.conn_this_phone),
                leftRole = stringResource(R.string.conn_role_asking),
                rightTitle = name,
                rightRole = stringResource(R.string.conn_role_reviewing),
                bridgeLabel = stringResource(R.string.conn_bridge_waiting),
                bridgeTone = ConnectionTone.AMBER,
                leftHighlight = true,
                directionRight = true,
                pipelineSteps = listOf(
                    PipelineNode(stringResource(R.string.pipe_step_request), done = true),
                    PipelineNode(stringResource(R.string.pipe_step_approve), active = true),
                    PipelineNode(stringResource(R.string.pipe_step_live)),
                ),
            )
            Text(
                text = stringResource(R.string.aw_title, name, Fmt.mmss(left, locale)),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = stringResource(
                    R.string.aw_meta,
                    stringResource(R.string.aw_sent_at, Fmt.clockTime(session.requestedAtMillis, locale)),
                    stringResource(R.string.aw_note),
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (error != null) {
                Text(
                    text = error!!,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            SecondaryPillButton(
                text = stringResource(R.string.btn_cancel_request),
                danger = true,
                enabled = !busy,
                onClick = {
                    scope.launch {
                        busy = true
                        error = null
                        try {
                            vm.cancelAsk(session.id)
                        } catch (e: SessionException) {
                            error = e.localizedMessage(context)
                        } catch (e: Exception) {
                            error = describeFirestoreError(context, e)
                        } finally {
                            busy = false
                        }
                    }
                },
                modifier = Modifier.testTag("home_cancel_request_button"),
            )
        }
    }
}

@Composable
internal fun RelRow(
    myUid: String,
    rel: RelationshipView,
    presence: PresenceView?,
    onOpenRoute: (String) -> Unit,
    dimmed: Boolean = false,
) {
    val context = LocalContext.current
    val now = if (rel.kind == REL_KIND_GUEST) {
        tickingNow(30_000L)
    } else {
        remember { ServerClock.now() }
    }
    val counterpart = if (rel.helperUid == myUid) rel.recipientEmail else rel.helperEmail
    val name = Nicknames.displayName(
        context,
        rel.id,
        counterpart,
        stringResource(R.string.shell_member),
        rel.recipientDeviceModel,
    )
    val roleLabel = stringResource(
        if (rel.helperUid == myUid) R.string.rel_you_help else R.string.rel_helps_you
    )
    val presenceLabel = presenceMeta(presence, now).second
    AppListTile(
        avatarText = name,
        title = name,
        subtitle = "$roleLabel · $presenceLabel",
        onClick = { onOpenRoute(AppRoutes.familyDetail(rel.id)) },
        modifier = Modifier.testTag("rel_row_${rel.id}"),
        trailing = {
            KindChip(
                kind = rel.kind,
                guestExpiresAtMillis = rel.guestExpiresAtMillis,
                now = now,
            )
        },
    )
}

@Composable
internal fun OpenSessionRow(
    myUid: String,
    session: SessionView,
    onOpenRoute: (String) -> Unit,
) {
    val context = LocalContext.current
    val locale = appLocale()
    val counterpartEmail =
        if (session.helperUid == myUid) session.recipientEmail else session.helperEmail
    val name = Nicknames.displayName(
        context,
        session.relId,
        counterpartEmail,
        stringResource(R.string.shell_member),
        session.recipientDeviceModel,
    )
    val isHelper = session.helperUid == myUid
    val now = if (session.status == "REQUESTED") tickingNow() else remember { ServerClock.now() }

    val title = when {
        session.status == "ACTIVE" && isHelper ->
            stringResource(R.string.feed_active_theirs, name)
        session.status == "ACTIVE" ->
            stringResource(R.string.feed_active_mine, name)
        !isHelper -> stringResource(R.string.feed_req_received, name)
        else -> stringResource(R.string.feed_req_sent, name)
    }
    val subtitle = when {
        session.status == "ACTIVE" ->
            stringResource(
                R.string.feed_ends,
                stringResource(R.string.sess_ends_at),
                Fmt.clockTime(session.sessionEndsAtMillis, locale),
            )
        !isHelper -> stringResource(
            R.string.feed_need_decision,
            Fmt.mmss(session.respondDeadlineMillis - now, locale),
        )
        else -> stringResource(
            R.string.feed_awaiting,
            Fmt.mmss(session.respondDeadlineMillis - now, locale),
        )
    }
    AppListTile(
        avatarText = name,
        title = title,
        subtitle = subtitle,
        onClick = { onOpenRoute(AppRoutes.homeSession(session.id)) },
        trailing = { StatusBadge(session.status) },
    )
}

@Composable
internal fun FinishedSessionRow(
    myUid: String,
    session: SessionView,
    onOpenRoute: (String) -> Unit,
) {
    val context = LocalContext.current
    val locale = appLocale()
    val counterpartEmail =
        if (session.helperUid == myUid) session.recipientEmail else session.helperEmail
    val name = Nicknames.displayName(
        context,
        session.relId,
        counterpartEmail,
        stringResource(R.string.shell_member),
        session.recipientDeviceModel,
    )
    val isHelper = session.helperUid == myUid
    val now = remember { ServerClock.now() }
    val resolvedAt =
        if (session.sessionEndsAtMillis > 0) session.sessionEndsAtMillis
        else session.respondDeadlineMillis

    val enderSuffix = when (session.endedBy) {
        "timeout" -> stringResource(R.string.ended_auto)
        session.helperUid -> stringResource(R.string.ended_by_helper)
        session.recipientUid -> stringResource(R.string.ended_by_recipient)
        else -> ""
    }
    AppListTile(
        avatarText = name,
        title = stringResource(
            R.string.feed_last_sub,
            name,
            stringResource(if (isHelper) R.string.sess_you else R.string.sess_this_phone),
        ),
        subtitle = stringResource(
            R.string.feed_last_meta,
            Fmt.clockTime(resolvedAt, locale),
            relTime(resolvedAt, now),
            enderSuffix,
        ),
        onClick = { onOpenRoute(AppRoutes.homeSession(session.id)) },
        trailing = { StatusBadge(session.status) },
    )
}

@Composable
private fun FirstFamilyCard(onOpenRoute: (String) -> Unit) {
    val brand = LocalBrandColors.current
    WhiteCard(borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                PastelCircleIcon(
                    icon = AppIcons.FamilyGroup,
                    bgColor = brand.blueBg,
                    iconTint = brand.blueFg,
                    size = 44.dp,
                    iconSize = 22.dp,
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.home_first_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = stringResource(R.string.home_first_body),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            PrimaryPillButton(
                text = stringResource(R.string.home_first_cta),
                icon = AppIcons.QrScan,
                onClick = { onOpenRoute(AppRoutes.ADD) },
                modifier = Modifier.testTag("home_first_family_cta"),
            )
        }
    }
}
