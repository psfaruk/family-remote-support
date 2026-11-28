package com.family.remote.support.ui.tracking

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.family.remote.support.LiveLocationView
import com.family.remote.support.LocFreshness
import com.family.remote.support.Nicknames
import com.family.remote.support.PermChecklist
import com.family.remote.support.R
import com.family.remote.support.describeFirestoreError
import com.family.remote.support.locationFreshnessKind
import com.family.remote.support.readPermChecklist
import com.family.remote.support.watchLiveLocation
import com.family.remote.support.ui.components.AppChip
import com.family.remote.support.ui.components.BigButton
import com.family.remote.support.ui.components.EmptyState
import com.family.remote.support.ui.components.ErrorPanel
import com.family.remote.support.ui.components.Fmt
import com.family.remote.support.ui.components.LocationSharingControls
import com.family.remote.support.ui.components.LoadingSkeleton
import com.family.remote.support.ui.components.RetryRow
import com.family.remote.support.ui.components.SectionCard
import com.family.remote.support.ui.components.appLocale
import com.family.remote.support.ui.components.relTime
import com.family.remote.support.ui.components.tickingNow
import com.family.remote.support.ui.home.HomeViewModel
import com.family.remote.support.ui.nav.AppRoutes
import com.google.firebase.auth.FirebaseUser

/**
 * ui/tracking/TrackingTab.kt — the Live Location tab. v0.59 (usability
 * phase 2) — the REAL MAP EXPERIENCE (the redesign's #1 deferred item):
 *   1) the map owns the main space — [TrackingMap] with the selected
 *      member's marker (freshness-honest), zoom/recenter, OSM attribution;
 *   2) a member selector (chips from the shared rel set) + the selected
 *      member's facts (freshness, last-updated, accuracy, Details link);
 *   3) OwnSharingCard — the owner's own sharing: the scope picker (share
 *      once / for a set time / until stopped / with history), start/stop,
 *      interval, the in-flow permission ask and setup checklist.
 *
 * Quota discipline (§75): renders from the ONE shared [HomeViewModel]
 * listener set and opens EXACTLY ONE screen-scoped single-doc watcher —
 * the SELECTED member's liveLocations doc (the TrackingDetailScreen
 * pattern), disposed on selection change/leave. The sharing toggle/scope/
 * interval write only when the user acts. An old coordinate is never
 * labeled LIVE (shared [locationFreshnessKind]).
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

    var perms by remember { mutableStateOf(readPermChecklist(context)) }
    // Local device facts — refreshed on every ON_RESUME (audit P12, same
    // pattern as HomeTab): returning from system settings must never show
    // a stale permission checklist.
    val lifecycleOwner = androidx.compose.ui.platform.LocalLifecycleOwner.current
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

    // v0.59 (usability audit §5) — the error branch Home and Family have
    // had since the redesign: a first-load failure with nothing on screen
    // gets the retry panel, not a silent half-empty tab.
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

    Column(modifier = modifier.fillMaxSize()) {
        if (ui.rels.isEmpty()) {
            // ── empty family: calm honest state + the pairing CTA; own
            // sharing stays usable (map needs a paired member to show).
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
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
                    // v2 (F10): the dedicated empty-state CTA — nav_add_device
                    // is the pairing chooser's label, not this screen's.
                    text = stringResource(R.string.loc_empty_cta),
                    onClick = { onOpenRoute(AppRoutes.ADD) },
                    modifier = Modifier.fillMaxWidth(),
                )
                OwnSharingCard(
                    perms = perms,
                    onOpenWizard = { wizardOpen = true },
                )
            }
        } else {
            // ── the map surface (v0.59 phase 2): the map owns the main
            // space; selector chips + the selected member's info panel +
            // the owner's own-sharing controls live in the bottom stack.
            // Selection state survives rotation; watcher is scoped to the
            // SELECTED member only (quota: one single-doc listener).
            var selectedRelId by rememberSaveable { mutableStateOf<String?>(null) }
            val selected = ui.rels.firstOrNull { it.id == selectedRelId }
                ?: ui.rels.first()

            var live by remember(selected.id) { mutableStateOf<LiveLocationView?>(null) }
            var watchError by remember(selected.id) { mutableStateOf<Exception?>(null) }
            // Keyed restart on failure — the TrackingDetailScreen pattern.
            var watchRetry by remember(selected.id) { mutableStateOf(0) }
            val trackedUid = selected.recipientUid
            val trackedDeviceId = selected.recipientDeviceId
            DisposableEffect(trackedUid, trackedDeviceId, watchRetry) {
                var stop: (() -> Unit)? = null
                if (!trackedUid.isNullOrBlank() && !trackedDeviceId.isNullOrBlank()) {
                    stop = watchLiveLocation(
                        uid = trackedUid,
                        deviceId = trackedDeviceId,
                        onChange = { view ->
                            live = view
                            watchError = null
                        },
                        onError = { e -> watchError = e },
                    )
                }
                onDispose { stop?.invoke() }
            }

            val now = tickingNow(30_000L)
            val counterpart = if (selected.helperUid == user.uid) {
                selected.recipientEmail
            } else {
                selected.helperEmail
            }
            val name = Nicknames.displayName(context, selected.id, counterpart, counterpart)

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                if (watchError != null) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        RetryRow(
                            message = describeFirestoreError(context, watchError!!),
                            onRetry = { watchRetry++ },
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

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                ui.error?.let {
                    ErrorPanel(
                        message = describeFirestoreError(context, it),
                        onRetry = vm::retry,
                    )
                }

                // ── the member selector (chips, ≥48dp, from the shared
                // HomeViewModel rel set — no new listeners) ──
                Text(
                    text = stringResource(R.string.loc_list_title),
                    style = MaterialTheme.typography.titleSmall,
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                ) {
                    ui.rels.forEach { rel ->
                        val relName = Nicknames.displayName(
                            context, rel.id,
                            if (rel.helperUid == user.uid) rel.recipientEmail else rel.helperEmail,
                            if (rel.helperUid == user.uid) rel.recipientEmail else rel.helperEmail,
                        )
                        AppChip(
                            selected = rel.id == selected.id,
                            onClick = { selectedRelId = rel.id },
                            label = relName,
                        )
                    }
                }

                // ── the selected member's facts (freshness-honest) ──
                SectionCard(title = name, icon = Icons.Filled.LocationOn) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        when {
                            live != null -> {
                                val view = live!!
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
                        TextButton(onClick = { onOpenRoute(AppRoutes.trackingDetail(selected.id)) }) {
                            Text(stringResource(R.string.cmn_details))
                        }
                    }
                }

                // ── the places & alerts entry (v0.59 phase 3): the
                // screen is one tap from where sharing is managed ──
                OutlinedButton(
                    onClick = { onOpenRoute(AppRoutes.TRACKING_PLACES) },
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(stringResource(R.string.place_my_title))
                }

                // ── the owner's own sharing (scope picker lives inside) ──
                OwnSharingCard(
                    perms = perms,
                    onOpenWizard = { wizardOpen = true },
                )
            }
        }
    }

    // The permission wizard, MODAL in this tab (NAVIGATION_MAP §3: Back
    // dismisses without leaving the flow — never a route jump again).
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
    onOpenWizard: () -> Unit,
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
            // The shared sequence: status → start/stop → interval →
            // the in-flow location permission ask.
            LocationSharingControls()

            // The setup checklist — the wizard opens right here now.
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpenWizard() },
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = stringResource(R.string.sg_setup),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                    Text(
                        text = if (perms.allDone) {
                            stringResource(R.string.sg_setup_done)
                        } else {
                            stringResource(R.string.sg_setup_count, perms.doneCount)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
            }
        }
    }
}
