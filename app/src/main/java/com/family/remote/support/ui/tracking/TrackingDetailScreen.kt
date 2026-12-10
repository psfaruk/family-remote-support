package com.family.remote.support.ui.tracking

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.family.remote.support.LocFreshness
import com.family.remote.support.MovementClassifier
import com.family.remote.support.MovementKind
import com.family.remote.support.Nicknames
import com.family.remote.support.R
import com.family.remote.support.counterpartDeviceId
import com.family.remote.support.describeFirestoreError
import com.family.remote.support.locationFreshnessKind
import com.family.remote.support.readReceivedLocationAuthorization
import com.family.remote.support.ui.components.BigButton
import com.family.remote.support.ui.components.DetailRow
import com.family.remote.support.ui.components.EmptyState
import com.family.remote.support.ui.components.Fmt
import com.family.remote.support.ui.components.KindChip
import com.family.remote.support.ui.components.PresenceBadge
import com.family.remote.support.ui.components.RetryRow
import com.family.remote.support.ui.components.SectionCard
import com.family.remote.support.ui.components.StatusBadge
import com.family.remote.support.ui.components.appLocale
import com.family.remote.support.ui.components.relTime
import com.family.remote.support.ui.components.rememberLiveLocationWatcher
import com.family.remote.support.ui.components.tickingNow
import com.family.remote.support.ui.home.HomeViewModel
import com.family.remote.support.ui.nav.AppRoutes
import com.google.firebase.auth.FirebaseUser
import java.util.Locale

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
    val locale = appLocale()

    val rel = ui.rels.firstOrNull { it.id == relId }
    val isHelper = rel?.helperUid == user.uid
    val counterpart = rel?.let {
        if (isHelper) it.recipientEmail else it.helperEmail
    } ?: ""
    val name = Nicknames.displayName(context, relId, counterpart, counterpart)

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
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (rel == null) {
            EmptyState(
                icon = Icons.Filled.Phone,
                title = stringResource(R.string.fam_not_found),
                body = stringResource(R.string.fam_not_found_h),
            )
        } else {
            SectionCard(
                title = name,
                icon = Icons.Filled.LocationOn,
                trailing = { StatusBadge(rel.status) },
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                    ) {
                        PresenceBadge(presence = ui.presence[rel.id], now = now)
                        KindChip(
                            kind = rel.kind,
                            guestExpiresAtMillis = rel.guestExpiresAtMillis,
                            now = now,
                        )
                    }
                    DetailRow(
                        label = stringResource(R.string.auth_email),
                        value = counterpart,
                    )
                }
            }

            SectionCard(title = stringResource(R.string.loc_title)) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
                            val freshness = locationFreshnessKind(view.updatedAtMillis, now)
                            Text(
                                text = stringResource(
                                    when (freshness) {
                                        LocFreshness.LIVE -> R.string.loc_fresh_live
                                        LocFreshness.STALE -> R.string.loc_fresh_stale
                                        LocFreshness.OFFLINE -> R.string.loc_fresh_offline
                                    }
                                ),
                                style = MaterialTheme.typography.titleSmall,
                                color = if (freshness == LocFreshness.LIVE) {
                                    MaterialTheme.colorScheme.tertiary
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
                BigButton(
                    text = stringResource(R.string.loc_open_maps),
                    onClick = {
                        try {
                            val geo = Uri.parse(
                                "geo:${view.lat},${view.lng}?q=${view.lat},${view.lng}"
                            )
                            context.startActivity(Intent(Intent.ACTION_VIEW, geo))
                        } catch (_: Exception) {
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("loc_open_maps_button"),
                )
            }

            if (histGranted == true) {
                OutlinedButton(
                    onClick = { onOpenRoute(AppRoutes.trackingHistory(rel.id)) },
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("loc_history_button"),
                ) {
                    Text(stringResource(R.string.hist_open))
                }
            }

            Text(
                text = stringResource(R.string.loc_priv_receives, name),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
