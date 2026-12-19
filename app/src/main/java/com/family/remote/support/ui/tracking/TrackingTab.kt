package com.family.remote.support.ui.tracking

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.family.remote.support.LocFreshness
import com.family.remote.support.MovementClassifier
import com.family.remote.support.MovementKind
import com.family.remote.support.Nicknames
import com.family.remote.support.PermChecklist
import com.family.remote.support.R
import com.family.remote.support.RelationshipView
import com.family.remote.support.cleanupExpiredOwnHistory
import com.family.remote.support.counterpartDeviceId
import com.family.remote.support.describeFirestoreError
import com.family.remote.support.flushPendingHistoryDeletion
import com.family.remote.support.flushPendingLocationAuthz
import com.family.remote.support.locationFreshnessKind
import com.family.remote.support.readPermChecklist
import com.family.remote.support.ui.LocalBrandColors
import com.family.remote.support.ui.components.AppIcons
import com.family.remote.support.ui.components.EmptyState
import com.family.remote.support.ui.components.ErrorPanel
import com.family.remote.support.ui.components.LiveLocationDisclosureBanner
import com.family.remote.support.ui.components.LoadingSkeleton
import com.family.remote.support.ui.components.LocationSharingControls
import com.family.remote.support.ui.components.PastelCircleIcon
import com.family.remote.support.ui.components.PrimaryPillButton
import com.family.remote.support.ui.components.RetryRow
import com.family.remote.support.ui.components.WhiteCard
import com.family.remote.support.ui.components.rememberLiveLocationWatcher
import com.family.remote.support.ui.components.tickingNow
import com.family.remote.support.ui.home.HomeViewModel
import com.family.remote.support.ui.nav.AppRoutes
import com.google.firebase.auth.FirebaseUser

@Composable
fun TrackingTab(
    user: FirebaseUser,
    vm: HomeViewModel,
    onOpenRoute: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val brand = LocalBrandColors.current
    val ui by vm.ui.collectAsState()

    LaunchedEffect(user.uid) {
        flushPendingLocationAuthz(context)
        cleanupExpiredOwnHistory(context)
        flushPendingHistoryDeletion(context)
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

    if (ui.loading && ui.rels.isEmpty()) {
        LoadingSkeleton(rows = 3, modifier = modifier)
        return
    }

    if (ui.error != null && ui.rels.isEmpty()) {
        Column(
            modifier = modifier
                .fillMaxSize()
                .padding(16.dp),
        ) {
            ErrorPanel(
                message = describeFirestoreError(context, ui.error!!),
                onRetry = vm::retry,
            )
        }
        return
    }

    var sharingTick by remember { mutableIntStateOf(0) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (ui.rels.isEmpty()) {
            ui.error?.let {
                ErrorPanel(
                    message = describeFirestoreError(context, it),
                    onRetry = vm::retry,
                )
            }
            WhiteCard {
                EmptyState(
                    icon = Icons.Filled.Person,
                    title = stringResource(R.string.loc_empty_title),
                    body = stringResource(R.string.loc_empty_body),
                )
            }
            PrimaryPillButton(
                text = stringResource(R.string.loc_empty_cta),
                icon = AppIcons.QrScan,
                onClick = { onOpenRoute(AppRoutes.ADD) },
                modifier = Modifier.testTag("tracking_empty_add_button"),
            )
            androidx.compose.runtime.key(sharingTick) {
                LiveLocationDisclosureBanner(
                    myUid = user.uid,
                    rels = ui.rels,
                    onStopped = { sharingTick++ },
                )
            }
            PlacesEntryCard(onOpen = { onOpenRoute(AppRoutes.TRACKING_PLACES) })
            OwnSharingCard(
                perms = perms,
                rels = ui.rels,
                myUid = user.uid,
                sharingTick = sharingTick,
                onSharingChanged = { sharingTick++ },
                onOpenPermissions = { onOpenRoute(AppRoutes.ADD_PERMISSIONS) },
                onOpenOwnHistory = { onOpenRoute(AppRoutes.trackingHistory("own")) },
            )
        } else {
            var selectedRelId by rememberSaveable { mutableStateOf<String?>(null) }
            var pickerOpen by rememberSaveable { mutableStateOf(false) }
            val selected = ui.rels.firstOrNull { it.id == selectedRelId } ?: ui.rels.first()

            val isHelper = selected.helperUid == user.uid
            val trackedUid = if (isHelper) selected.recipientUid else selected.helperUid
            var resolvedDeviceId by remember(trackedUid) { mutableStateOf<String?>(null) }
            LaunchedEffect(trackedUid, isHelper) {
                resolvedDeviceId = if (!isHelper && trackedUid.isNotBlank()) {
                    counterpartDeviceId(trackedUid)
                } else {
                    null
                }
            }
            val trackedDeviceId = if (isHelper) selected.recipientDeviceId else resolvedDeviceId
            val watch = rememberLiveLocationWatcher(trackedUid, trackedDeviceId)
            val live = watch.live
            val watchError = watch.error

            val now = tickingNow(30_000L)
            val counterpart = if (isHelper) selected.recipientEmail else selected.helperEmail
            val name = Nicknames.displayName(
                context,
                selected.id,
                counterpart,
                stringResource(R.string.shell_member),
                selected.recipientDeviceModel,
            )
            val freshness = locationFreshnessKind(live?.updatedAtMillis ?: 0L, now)
            val statusColor = when {
                live != null && freshness == LocFreshness.LIVE -> brand.onlineDot
                live != null && freshness == LocFreshness.STALE -> brand.amberFg
                else -> brand.offlineDot
            }
            val statusLabel = when {
                live != null && freshness == LocFreshness.LIVE -> stringResource(R.string.pres_online)
                live != null && freshness == LocFreshness.STALE -> stringResource(R.string.loc_fresh_stale)
                else -> stringResource(R.string.pres_offline)
            }

            ui.error?.let {
                ErrorPanel(
                    message = describeFirestoreError(context, it),
                    onRetry = vm::retry,
                )
            }

            // ── 1. Member Selector Card matching Reference Image 2 ──
            WhiteCard(
                modifier = Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .clickable(role = Role.Button) { pickerOpen = true }
                    .testTag("tracking_member_selector"),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(46.dp)
                            .background(brand.blueBg, CircleShape),
                    ) {
                        Text(
                            text = name.take(1).uppercase(),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = brand.blueFg,
                        )
                    }
                    Column(
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(
                            text = name,
                            style = MaterialTheme.typography.titleMedium,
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
                                    .background(statusColor, CircleShape),
                            )
                            Text(
                                text = statusLabel,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (freshness == LocFreshness.LIVE && live != null) {
                                    brand.greenFg
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                        }
                    }
                    Icon(
                        imageVector = Icons.Filled.KeyboardArrowDown,
                        contentDescription = stringResource(R.string.cd_dropdown),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            androidx.compose.runtime.key(sharingTick) {
                LiveLocationDisclosureBanner(
                    myUid = user.uid,
                    rels = ui.rels,
                    onStopped = { sharingTick++ },
                )
            }

            // ── 2. Rounded Map Card ──
            Surface(
                shape = RoundedCornerShape(22.dp),
                border = BorderStroke(1.dp, brand.cardBorder),
                shadowElevation = 2.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(320.dp)
                    .testTag("tracking_map_card"),
            ) {
                if (watchError != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(16.dp),
                    ) {
                        RetryRow(
                            message = describeFirestoreError(context, watchError),
                            onRetry = { watch.retry() },
                        )
                    }
                } else {
                    TrackingMap(
                        memberName = name,
                        live = live,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }

            // ── 3. Accuracy Card + Details Link ──
            WhiteCard(
                modifier = Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .clickable(role = Role.Button) { onOpenRoute(AppRoutes.trackingDetail(selected.id)) }
                    .testTag("tracking_member_details_button"),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                ) {
                    PastelCircleIcon(
                        icon = Icons.Filled.LocationOn,
                        bgColor = brand.blueBg,
                        iconTint = brand.blueFg,
                        size = 44.dp,
                        iconSize = 22.dp,
                    )
                    Column(
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(
                            text = stringResource(R.string.loc_accuracy_label),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                        )
                        val accuracyOrNote = when {
                            live != null -> {
                                val accText = stringResource(R.string.loc_accuracy_meters, live.accuracyMeters)
                                val est = MovementClassifier.classifyLive(
                                    speedMetersPerSecond = live.speedMetersPerSecond,
                                    observedAtMillis = live.updatedAtMillis,
                                    nowMillis = now,
                                )
                                if (est != null && !est.insufficientEvidence) {
                                    val moveWord = when (est.kind) {
                                        MovementKind.WALK -> stringResource(R.string.ins_walk)
                                        MovementKind.CYCLE -> stringResource(R.string.ins_cycle)
                                        MovementKind.VEHICLE -> stringResource(R.string.ins_vehicle)
                                        MovementKind.STILL -> stringResource(R.string.ins_still)
                                    }
                                    "$accText · $moveWord"
                                } else {
                                    accText
                                }
                            }
                            selected.status == "ACTIVE" && selected.guestLive ->
                                stringResource(R.string.loc_never)
                            else -> stringResource(R.string.loc_status_unavailable)
                        }
                        Text(
                            text = accuracyOrNote,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text(
                        text = stringResource(R.string.cmn_details),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
            }

            // ── 4. View Location History Pill CTA ──
            PrimaryPillButton(
                text = stringResource(R.string.loc_view_history),
                icon = AppIcons.History,
                onClick = { onOpenRoute(AppRoutes.trackingHistory(selected.id)) },
                modifier = Modifier.testTag("tracking_history_button"),
            )

            // ── 5. Places & Own Sharing Controls ──
            PlacesEntryCard(onOpen = { onOpenRoute(AppRoutes.TRACKING_PLACES) })

            OwnSharingCard(
                perms = perms,
                rels = ui.rels,
                myUid = user.uid,
                sharingTick = sharingTick,
                onSharingChanged = { sharingTick++ },
                onOpenPermissions = { onOpenRoute(AppRoutes.ADD_PERMISSIONS) },
                onOpenOwnHistory = { onOpenRoute(AppRoutes.trackingHistory("own")) },
            )

            if (pickerOpen) {
                AlertDialog(
                    onDismissRequest = { pickerOpen = false },
                    title = { Text(stringResource(R.string.loc_pick_member)) },
                    text = {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier
                                .heightIn(max = 360.dp)
                                .verticalScroll(rememberScrollState()),
                        ) {
                            ui.rels.forEach { rel ->
                                val relEmail = if (rel.helperUid == user.uid) rel.recipientEmail else rel.helperEmail
                                val relName = Nicknames.displayName(
                                    context,
                                    rel.id,
                                    relEmail,
                                    stringResource(R.string.shell_member),
                                    rel.recipientDeviceModel,
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable {
                                            selectedRelId = rel.id
                                            pickerOpen = false
                                        }
                                        .testTag("tracking_member_chip_${rel.id}")
                                        .padding(horizontal = 6.dp),
                                ) {
                                    RadioButton(selected = rel.id == selected.id, onClick = null)
                                    Text(
                                        text = relName,
                                        style = MaterialTheme.typography.titleSmall,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                        }
                    },
                    confirmButton = {
                        TextButton(onClick = { pickerOpen = false }) {
                            Text(stringResource(R.string.set_cancel))
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun PlacesEntryCard(onOpen: () -> Unit) {
    val brand = LocalBrandColors.current
    WhiteCard(
        modifier = Modifier
            .clip(RoundedCornerShape(20.dp))
            .clickable(role = Role.Button, onClick = onOpen)
            .testTag("tracking_places_button"),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
            PastelCircleIcon(
                icon = Icons.Filled.LocationOn,
                bgColor = brand.greenBg,
                iconTint = brand.greenFg,
                size = 42.dp,
                iconSize = 20.dp,
            )
            Text(
                text = stringResource(R.string.place_my_title),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun OwnSharingCard(
    perms: PermChecklist,
    rels: List<RelationshipView>,
    myUid: String,
    sharingTick: Int,
    onSharingChanged: () -> Unit,
    onOpenPermissions: () -> Unit,
    onOpenOwnHistory: () -> Unit,
) {
    val brand = LocalBrandColors.current
    WhiteCard(shape = RoundedCornerShape(22.dp)) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                PastelCircleIcon(
                    icon = Icons.Filled.LocationOn,
                    bgColor = brand.blueBg,
                    iconTint = brand.blueFg,
                    size = 42.dp,
                    iconSize = 20.dp,
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.loc_share_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = stringResource(R.string.loc_share_body),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            HorizontalDivider(color = brand.cardBorder)

            LocationSharingControls(
                rels = rels,
                myUid = myUid,
                externalRefreshTick = sharingTick,
                onSharingChanged = { onSharingChanged() },
                onOpenOwnHistory = onOpenOwnHistory,
            )

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = brand.blueBg.copy(alpha = 0.7f),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .clickable(role = Role.Button, onClick = onOpenPermissions)
                    .testTag("tracking_setup_card"),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.padding(12.dp),
                ) {
                    PastelCircleIcon(
                        icon = Icons.Filled.CheckCircle,
                        bgColor = brand.greenBg,
                        iconTint = brand.greenFg,
                        size = 38.dp,
                        iconSize = 20.dp,
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.perm_center_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = if (perms.allDone) {
                                stringResource(R.string.sg_setup_done)
                            } else {
                                stringResource(R.string.sg_setup_count, perms.doneCount)
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = brand.blueFg,
                    )
                }
            }
        }
    }
}
