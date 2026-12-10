package com.family.remote.support.ui.tracking

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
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
import com.family.remote.support.ui.components.AppChip
import com.family.remote.support.ui.components.BigButton
import com.family.remote.support.ui.components.EmptyState
import com.family.remote.support.ui.components.ErrorPanel
import com.family.remote.support.ui.components.FeatureCard
import com.family.remote.support.ui.components.FeatureTone
import com.family.remote.support.ui.components.Fmt
import com.family.remote.support.ui.components.LoadingSkeleton
import com.family.remote.support.ui.components.LocationSharingControls
import com.family.remote.support.ui.components.PremiumPageHeader
import com.family.remote.support.ui.components.RetryRow
import com.family.remote.support.ui.components.SectionCard
import com.family.remote.support.ui.components.TextActionButton
import com.family.remote.support.ui.components.WideOutlinedButton
import com.family.remote.support.ui.components.appLocale
import com.family.remote.support.ui.components.relTime
import com.family.remote.support.ui.components.rememberLiveLocationWatcher
import com.family.remote.support.ui.components.tickingNow
import com.family.remote.support.ui.home.HomeViewModel
import com.family.remote.support.ui.nav.AppRoutes
import com.google.firebase.auth.FirebaseUser

/**
 * ui/tracking/TrackingTab.kt — the Live Location tab:
 *   1) Page header + member selector chips
 *   2) Map card ([TrackingMap] for the selected family/guest link)
 *   3) Selected member live status, movement estimate, and details action
 *   4) Saved places & alerts entry
 *   5) Own sharing controls (scope, recipients, upload errors, own history, setup check)
 */
@Composable
fun TrackingTab(
    user: FirebaseUser,
    vm: HomeViewModel,
    onOpenRoute: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val ui by vm.ui.collectAsState()
    val locale = appLocale()

    LaunchedEffect(user.uid) {
        flushPendingLocationAuthz(context)
        cleanupExpiredOwnHistory(context)
        flushPendingHistoryDeletion(context)
    }

    var perms by remember { mutableStateOf(readPermChecklist(context)) }
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    androidx.compose.runtime.DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                perms = readPermChecklist(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    var wizardOpen by rememberSaveable { mutableStateOf(false) }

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

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        PremiumPageHeader(
            title = stringResource(R.string.nav_tracking),
            subtitle = if (ui.rels.isEmpty()) {
                stringResource(R.string.loc_empty_body)
            } else {
                stringResource(R.string.loc_title)
            },
            icon = Icons.Filled.LocationOn,
        )

        if (ui.rels.isEmpty()) {
            ui.error?.let {
                ErrorPanel(
                    message = describeFirestoreError(context, it),
                    onRetry = vm::retry,
                )
            }
            EmptyState(
                icon = Icons.Filled.Person,
                title = stringResource(R.string.loc_empty_title),
                body = stringResource(R.string.loc_empty_body),
            )
            BigButton(
                text = stringResource(R.string.loc_empty_cta),
                onClick = { onOpenRoute(AppRoutes.ADD) },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("tracking_empty_add_button"),
            )
            WideOutlinedButton(
                text = stringResource(R.string.place_my_title),
                onClick = { onOpenRoute(AppRoutes.TRACKING_PLACES) },
                modifier = Modifier.testTag("tracking_places_button"),
            )
            OwnSharingCard(
                perms = perms,
                rels = ui.rels,
                myUid = user.uid,
                onOpenWizard = { wizardOpen = true },
                onOpenOwnHistory = { onOpenRoute(AppRoutes.trackingHistory("own")) },
            )
        } else {
            var selectedRelId by rememberSaveable { mutableStateOf<String?>(null) }
            val selected = ui.rels.firstOrNull { it.id == selectedRelId }
                ?: ui.rels.first()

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
            val name = Nicknames.displayName(context, selected.id, counterpart, counterpart)

            ui.error?.let {
                ErrorPanel(
                    message = describeFirestoreError(context, it),
                    onRetry = vm::retry,
                )
            }

            Text(
                text = stringResource(R.string.loc_list_title),
                style = MaterialTheme.typography.titleSmall,
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.horizontalScroll(rememberScrollState()),
            ) {
                ui.rels.forEach { rel ->
                    val relEmail = if (rel.helperUid == user.uid) rel.recipientEmail else rel.helperEmail
                    val relName = Nicknames.displayName(context, rel.id, relEmail, relEmail)
                    AppChip(
                        selected = rel.id == selected.id,
                        onClick = { selectedRelId = rel.id },
                        label = relName,
                        modifier = Modifier.testTag("tracking_member_chip_${rel.id}"),
                    )
                }
            }

            Surface(
                shape = MaterialTheme.shapes.large,
                border = BorderStroke(
                    1.dp,
                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.72f),
                ),
                shadowElevation = 2.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(300.dp)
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

            SectionCard(title = name, icon = Icons.Filled.LocationOn) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    when {
                        live != null -> {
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
                                text = stringResource(R.string.loc_acc_m, view.accuracyMeters),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            val estimate = MovementClassifier.classifyLive(
                                speedMetersPerSecond = view.speedMetersPerSecond,
                                observedAtMillis = view.updatedAtMillis,
                                nowMillis = now,
                            )
                            if (estimate != null) {
                                val moveText = if (estimate.insufficientEvidence) {
                                    stringResource(R.string.ins_unknown)
                                } else {
                                    val kindLabel = when (estimate.kind) {
                                        MovementKind.WALK -> stringResource(R.string.ins_walk)
                                        MovementKind.CYCLE -> stringResource(R.string.ins_cycle)
                                        MovementKind.VEHICLE -> stringResource(R.string.ins_vehicle)
                                        MovementKind.STILL -> stringResource(R.string.ins_still)
                                    }
                                    stringResource(R.string.ins_move, kindLabel) + " · " +
                                        stringResource(R.string.ins_conf, stringResource(R.string.ins_conf_moderate))
                                }
                                Text(
                                    text = moveText,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        selected.status == "ACTIVE" && selected.guestLive ->
                            Text(
                                text = stringResource(R.string.loc_never),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        else -> Text(
                            text = stringResource(R.string.loc_status_unavailable),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    TextActionButton(
                        text = stringResource(R.string.cmn_details),
                        onClick = { onOpenRoute(AppRoutes.trackingDetail(selected.id)) },
                        modifier = Modifier.testTag("tracking_member_details_button"),
                    )
                }
            }

            WideOutlinedButton(
                text = stringResource(R.string.place_my_title),
                onClick = { onOpenRoute(AppRoutes.TRACKING_PLACES) },
                modifier = Modifier.testTag("tracking_places_button"),
            )

            OwnSharingCard(
                perms = perms,
                rels = ui.rels,
                myUid = user.uid,
                onOpenWizard = { wizardOpen = true },
                onOpenOwnHistory = { onOpenRoute(AppRoutes.trackingHistory("own")) },
            )
        }
    }

    if (wizardOpen) {
        com.family.remote.support.PermissionWizard(
            visible = true,
            onDismiss = { wizardOpen = false },
        )
    }
}

@Composable
private fun OwnSharingCard(
    perms: PermChecklist,
    rels: List<RelationshipView>,
    myUid: String,
    onOpenWizard: () -> Unit,
    onOpenOwnHistory: () -> Unit,
) {
    SectionCard(
        title = stringResource(R.string.loc_share_title),
        icon = Icons.Filled.LocationOn,
        infoText = stringResource(R.string.loc_share_body),
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            LocationSharingControls(
                rels = rels,
                myUid = myUid,
                onOpenOwnHistory = onOpenOwnHistory,
            )

            FeatureCard(
                icon = Icons.Filled.CheckCircle,
                title = stringResource(R.string.sg_setup),
                body = if (perms.allDone) {
                    stringResource(R.string.sg_setup_done)
                } else {
                    stringResource(R.string.sg_setup_count, perms.doneCount)
                },
                onClick = onOpenWizard,
                tone = FeatureTone.PRIMARY,
                modifier = Modifier.testTag("tracking_setup_card"),
            )
        }
    }
}
