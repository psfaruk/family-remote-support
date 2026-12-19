package com.family.remote.support.ui.tracking

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.family.remote.support.LocFreshness
import com.family.remote.support.MovementClassifier
import com.family.remote.support.MovementKind
import com.family.remote.support.Nicknames
import com.family.remote.support.R
import com.family.remote.support.REL_KIND_GUEST
import com.family.remote.support.RingAlertException
import com.family.remote.support.counterpartDeviceId
import com.family.remote.support.describeFirestoreError
import com.family.remote.support.locationFreshnessKind
import com.family.remote.support.readReceivedLocationAuthorization
import kotlinx.coroutines.launch
import com.family.remote.support.ui.LocalBrandColors
import com.family.remote.support.ui.components.AppIcons
import com.family.remote.support.ui.components.ConnectionTone
import com.family.remote.support.ui.components.DetailRow
import com.family.remote.support.ui.components.EmptyState
import com.family.remote.support.ui.components.Fmt
import com.family.remote.support.ui.components.KindChip
import com.family.remote.support.ui.components.PastelCircleIcon
import com.family.remote.support.ui.components.PermissionStatusPill
import com.family.remote.support.ui.components.PresenceBadge
import com.family.remote.support.ui.components.PresenceKind
import com.family.remote.support.ui.components.PrimaryPillButton
import com.family.remote.support.ui.components.RetryRow
import com.family.remote.support.ui.components.SecondaryPillButton
import com.family.remote.support.ui.components.StatusBadge
import com.family.remote.support.ui.components.TransparencyDisclosureCard
import com.family.remote.support.ui.components.TwoPhoneConnectionCard
import com.family.remote.support.ui.components.WhiteCard
import com.family.remote.support.ui.components.appLocale
import com.family.remote.support.ui.components.presenceKind
import com.family.remote.support.ui.components.relTime
import com.family.remote.support.ui.components.rememberLiveLocationWatcher
import com.family.remote.support.ui.components.tickingNow
import com.family.remote.support.ui.home.HomeViewModel
import com.family.remote.support.ui.nav.AppRoutes
import com.google.firebase.auth.FirebaseUser
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TrackingDetailScreen(
    user: FirebaseUser,
    vm: HomeViewModel,
    relId: String,
    onBack: () -> Unit,
    onOpenRoute: (String) -> Unit = {},
) {
    val ui by vm.ui.collectAsState()
    val context = LocalContext.current
    val brand = LocalBrandColors.current
    val locale = appLocale()
    val scope = rememberCoroutineScope()
    var confirmRing by rememberSaveable { mutableStateOf(false) }
    var ringBusy by remember { mutableStateOf(false) }
    var ringMsg by remember { mutableStateOf<String?>(null) }
    var ringErr by remember { mutableStateOf<String?>(null) }
    val activeOutgoingRing = ui.outgoingRings.firstOrNull { it.relId == relId }

    val rel = ui.rels.firstOrNull { it.id == relId }
    val isHelper = rel?.helperUid == user.uid
    val counterpart = rel?.let {
        if (isHelper) it.recipientEmail else it.helperEmail
    } ?: ""
    val name = Nicknames.displayName(
        context,
        relId,
        counterpart,
        stringResource(R.string.shell_member),
        rel?.recipientDeviceModel,
    )

    val trackedUid = rel?.let { if (isHelper) it.recipientUid else it.helperUid }
    var resolvedDeviceId by remember(trackedUid) { mutableStateOf<String?>(null) }
    LaunchedEffect(trackedUid, isHelper) {
        resolvedDeviceId = if (rel != null && !isHelper && !trackedUid.isNullOrBlank()) {
            counterpartDeviceId(trackedUid)
        } else {
            null
        }
    }
    val trackedDeviceId = if (isHelper) rel?.recipientDeviceId else resolvedDeviceId

    val watch = rememberLiveLocationWatcher(trackedUid, trackedDeviceId)
    val live = watch.live
    val watchError = watch.error

    var histGranted by remember(rel?.id, trackedDeviceId) { mutableStateOf<Boolean?>(null) }
    LaunchedEffect(trackedUid, trackedDeviceId) {
        val uid = trackedUid
        val dev = trackedDeviceId
        if (uid.isNullOrBlank() || dev.isNullOrBlank()) {
            histGranted = null
            return@LaunchedEffect
        }
        histGranted = try {
            readReceivedLocationAuthorization(
                ownerUid = uid,
                ownerDeviceId = dev,
            )?.historyEnabled == true
        } catch (_: Exception) {
            null
        }
    }

    val now = tickingNow(30_000L)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (rel == null) {
            WhiteCard {
                EmptyState(
                    icon = AppIcons.Smartphone,
                    title = stringResource(R.string.fam_not_found),
                    body = stringResource(R.string.fam_not_found_h),
                )
            }
        } else {
            val freshness = locationFreshnessKind(live?.updatedAtMillis ?: 0L, now)
            val isOnline = presenceKind(
                ui.presence[rel.id]?.heartbeatAtMillis ?: 0L,
                now,
            ) == PresenceKind.ONLINE

            TwoPhoneConnectionCard(
                leftTitle = stringResource(R.string.conn_this_phone),
                leftRole = stringResource(R.string.conn_role_viewing_loc),
                rightTitle = name,
                rightRole = stringResource(R.string.conn_role_sharing_loc),
                bridgeLabel = when {
                    live != null && freshness == LocFreshness.LIVE ->
                        stringResource(R.string.conn_bridge_live)
                    rel.status == "ACTIVE" && rel.guestLive ->
                        stringResource(R.string.conn_bridge_linked)
                    else -> stringResource(R.string.conn_bridge_waiting)
                },
                bridgeTone = when {
                    live != null && freshness == LocFreshness.LIVE -> ConnectionTone.GREEN
                    rel.status == "ACTIVE" && rel.guestLive -> ConnectionTone.BLUE
                    else -> ConnectionTone.AMBER
                },
                leftHighlight = true,
                rightOnline = isOnline,
                directionRight = false,
            )

            TransparencyDisclosureCard(
                title = stringResource(R.string.trans_title_live),
                tone = if (live != null && freshness == LocFreshness.LIVE) {
                    ConnectionTone.GREEN
                } else {
                    ConnectionTone.BLUE
                },
                note = stringResource(R.string.loc_priv_receives, name) + " " +
                    stringResource(R.string.trans_no_hidden_access),
                badges = {
                    val freshText = when {
                        live == null -> stringResource(R.string.loc_status_unavailable)
                        freshness == LocFreshness.LIVE -> stringResource(R.string.loc_fresh_live)
                        freshness == LocFreshness.STALE -> stringResource(R.string.loc_fresh_stale)
                        else -> stringResource(R.string.loc_fresh_offline)
                    }
                    PermissionStatusPill(
                        label = freshText,
                        icon = Icons.Filled.LocationOn,
                        tone = when {
                            live != null && freshness == LocFreshness.LIVE -> ConnectionTone.GREEN
                            live != null && freshness == LocFreshness.STALE -> ConnectionTone.AMBER
                            else -> ConnectionTone.SLATE
                        },
                    )
                    if (histGranted != null) {
                        PermissionStatusPill(
                            label = if (histGranted == true) {
                                stringResource(R.string.hist_open)
                            } else {
                                stringResource(R.string.trans_touch_watch_only)
                            },
                            icon = AppIcons.History,
                            tone = if (histGranted == true) ConnectionTone.BLUE else ConnectionTone.SLATE,
                        )
                    }
                    PermissionStatusPill(
                        label = stringResource(R.string.trans_perm_notif_on),
                        icon = Icons.Filled.Notifications,
                        tone = ConnectionTone.BLUE,
                    )
                },
            )

            WhiteCard(shape = RoundedCornerShape(22.dp)) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(16.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        PastelCircleIcon(
                            icon = Icons.Filled.LocationOn,
                            bgColor = brand.blueBg,
                            iconTint = brand.blueFg,
                            size = 42.dp,
                            iconSize = 20.dp,
                        )
                        Text(
                            text = name,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        StatusBadge(rel.status)
                    }
                    HorizontalDivider(color = brand.cardBorder)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        PresenceBadge(presence = ui.presence[rel.id], now = now)
                        KindChip(
                            kind = rel.kind,
                            guestExpiresAtMillis = rel.guestExpiresAtMillis,
                            now = now,
                        )
                    }
                    if (rel.recipientDeviceModel.isNotBlank()) {
                        DetailRow(
                            label = stringResource(R.string.sess_recipient),
                            value = rel.recipientDeviceModel,
                        )
                    }
                }
            }

            WhiteCard(shape = RoundedCornerShape(22.dp)) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(16.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        PastelCircleIcon(
                            icon = AppIcons.Crosshair,
                            bgColor = brand.greenBg,
                            iconTint = brand.greenFg,
                            size = 38.dp,
                            iconSize = 18.dp,
                        )
                        Text(
                            text = stringResource(R.string.loc_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    HorizontalDivider(color = brand.cardBorder)
                    when {
                        watchError != null -> RetryRow(
                            message = describeFirestoreError(context, watchError),
                            onRetry = { watch.retry() },
                        )
                        live == null ->
                            Text(
                                text = if (rel.status == "ACTIVE" && rel.guestLive) {
                                    stringResource(R.string.loc_never)
                                } else {
                                    stringResource(R.string.loc_status_unavailable)
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        else -> {
                            val view = live
                            Text(
                                text = stringResource(
                                    when (freshness) {
                                        LocFreshness.LIVE -> R.string.loc_fresh_live
                                        LocFreshness.STALE -> R.string.loc_fresh_stale
                                        LocFreshness.OFFLINE -> R.string.loc_fresh_offline
                                    }
                                ),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = if (freshness == LocFreshness.LIVE) {
                                    brand.greenFg
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                            Text(
                                text = stringResource(
                                    R.string.loc_updated,
                                    stringResource(
                                        R.string.loc_updated_meta,
                                        Fmt.clockTime(view.updatedAtMillis, locale),
                                        relTime(view.updatedAtMillis, now),
                                    ),
                                ),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            Text(
                                text = stringResource(
                                    R.string.loc_acc_m, view.accuracyMeters
                                ),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            val estimate = MovementClassifier.classifyLive(
                                speedMetersPerSecond = view.speedMetersPerSecond,
                                observedAtMillis = view.updatedAtMillis,
                                nowMillis = now,
                            )
                            if (estimate != null) {
                                if (estimate.insufficientEvidence) {
                                    Text(
                                        text = stringResource(R.string.ins_unknown),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                } else {
                                    val kindLabel = when (estimate.kind) {
                                        MovementKind.WALK -> stringResource(R.string.ins_walk)
                                        MovementKind.CYCLE -> stringResource(R.string.ins_cycle)
                                        MovementKind.VEHICLE -> stringResource(R.string.ins_vehicle)
                                        MovementKind.STILL -> stringResource(R.string.ins_still)
                                    }
                                    Text(
                                        text = stringResource(R.string.ins_move, kindLabel) + " · " +
                                            stringResource(R.string.ins_conf, stringResource(R.string.ins_conf_moderate)),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            Text(
                                text = String.format(
                                    Locale.US,
                                    "%.5f, %.5f",
                                    view.lat,
                                    view.lng,
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            val view = live
            if (view != null && rel.status == "ACTIVE" && rel.guestLive) {
                PrimaryPillButton(
                    text = stringResource(R.string.loc_open_maps),
                    icon = Icons.Filled.LocationOn,
                    onClick = {
                        try {
                            val geo = Uri.parse(
                                "geo:${view.lat},${view.lng}?q=${view.lat},${view.lng}"
                            )
                            context.startActivity(Intent(Intent.ACTION_VIEW, geo))
                        } catch (_: Exception) {
                        }
                    },
                    modifier = Modifier.testTag("loc_open_maps_button"),
                )
            }

            if (rel.status == "ACTIVE" && rel.guestLive && rel.kind != REL_KIND_GUEST) {
                if (activeOutgoingRing != null) {
                    SecondaryPillButton(
                        text = stringResource(R.string.fmd_stop_btn),
                        icon = AppIcons.BellRing,
                        danger = true,
                        enabled = !ringBusy,
                        onClick = {
                            scope.launch {
                                ringBusy = true
                                ringMsg = null
                                ringErr = null
                                val res = vm.stopRing(activeOutgoingRing.id)
                                ringBusy = false
                                if (res.isSuccess) {
                                    ringMsg = context.getString(R.string.fmd_stopped_notice)
                                } else {
                                    ringErr = describeFirestoreError(
                                        context,
                                        res.exceptionOrNull() as? Exception ?: Exception("failed"),
                                    )
                                }
                            }
                        },
                        modifier = Modifier.testTag("tracking_stop_ring_button"),
                    )
                } else {
                    SecondaryPillButton(
                        text = stringResource(R.string.fmd_ring_btn),
                        icon = AppIcons.BellRing,
                        danger = true,
                        enabled = !ringBusy,
                        onClick = { confirmRing = true },
                        modifier = Modifier.testTag("tracking_ring_device_button"),
                    )
                }
                if (ringMsg != null) {
                    Text(
                        text = ringMsg!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = brand.greenFg,
                    )
                }
                if (ringErr != null) {
                    Text(
                        text = ringErr!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }

            if (histGranted == true) {
                SecondaryPillButton(
                    text = stringResource(R.string.hist_open),
                    icon = AppIcons.History,
                    onClick = { onOpenRoute(AppRoutes.trackingHistory(rel.id)) },
                    modifier = Modifier.testTag("loc_history_button"),
                )
            }
        }
    }

    if (confirmRing && rel != null) {
        AlertDialog(
            onDismissRequest = { confirmRing = false },
            icon = {
                PastelCircleIcon(
                    icon = AppIcons.BellRing,
                    bgColor = MaterialTheme.colorScheme.errorContainer,
                    iconTint = MaterialTheme.colorScheme.error,
                    size = 44.dp,
                    iconSize = 22.dp,
                )
            },
            title = { Text(stringResource(R.string.fmd_confirm_title, name)) },
            text = { Text(stringResource(R.string.fmd_confirm_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmRing = false
                        scope.launch {
                            ringBusy = true
                            ringMsg = null
                            ringErr = null
                            val res = vm.ringDevice(rel, name)
                            ringBusy = false
                            if (res.isSuccess) {
                                ringMsg = context.getString(R.string.fmd_sent_notice, name)
                            } else {
                                val ex = res.exceptionOrNull()
                                ringErr = if (ex is RingAlertException && ex.code == "cooldown") {
                                    context.getString(R.string.fmd_cooldown_error)
                                } else {
                                    describeFirestoreError(context, ex as? Exception ?: Exception("failed"))
                                }
                            }
                        }
                    },
                    modifier = Modifier.testTag("tracking_ring_confirm_button"),
                ) {
                    Text(
                        text = stringResource(R.string.fmd_ring_now),
                        color = MaterialTheme.colorScheme.error,
                        fontWeight = FontWeight.Bold,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmRing = false }) {
                    Text(stringResource(R.string.set_cancel))
                }
            },
        )
    }
}

