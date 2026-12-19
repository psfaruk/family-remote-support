package com.family.remote.support.ui.components

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.family.remote.support.LocationSharingPrefs
import com.family.remote.support.LocationUploadReporter
import com.family.remote.support.LocationUploadStatus
import com.family.remote.support.Nicknames
import com.family.remote.support.R
import com.family.remote.support.RelationshipView
import com.family.remote.support.grantLocationAuthorizations
import com.family.remote.support.hasAnyLocationPermission
import com.family.remote.support.scopePlanFor
import com.family.remote.support.startLocationSharing
import com.family.remote.support.stopLocationSharing
import com.family.remote.support.ui.LocalBrandColors
import java.util.Calendar

/**
 * ui/components/LocationSharingControls.kt — consent-driven location sharing
 * controls with recipient selection, pre-share scope selection, live upload
 * error reporting, and direct access to own journey history.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LocationSharingControls(
    modifier: Modifier = Modifier,
    rels: List<RelationshipView> = emptyList(),
    myUid: String = "",
    externalRefreshTick: Int = 0,
    onSharingChanged: ((Boolean) -> Unit)? = null,
    onOpenOwnHistory: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val brand = LocalBrandColors.current

    var sharingOn by remember {
        mutableStateOf(LocationSharingPrefs.isSharingEnabled(context))
    }
    LaunchedEffect(externalRefreshTick) {
        sharingOn = LocationSharingPrefs.isSharingEnabled(context)
    }
    var uploadStatus by remember { mutableStateOf(LocationUploadReporter.current()) }
    DisposableEffect(Unit) {
        val listener: (LocationUploadStatus) -> Unit = { uploadStatus = it }
        LocationUploadReporter.listen(listener)
        onDispose { LocationUploadReporter.unlisten(listener) }
    }

    var permAskOpen by remember { mutableStateOf(false) }
    var permDenied by remember { mutableStateOf(false) }
    var stopAskOpen by remember { mutableStateOf(false) }
    var intervalOpen by remember { mutableStateOf(false) }
    var scopeAskOpen by remember { mutableStateOf(false) }
    var picked by remember { mutableStateOf("until_stop") }
    var tempChoice by remember { mutableStateOf("1h") }
    var retention by remember { mutableStateOf(LocationSharingPrefs.RETENTION_H24) }

    val activeRels = remember(rels, myUid) {
        rels.filter { it.status == "ACTIVE" && it.guestLive }
    }
    var selectedRecipients by remember(activeRels, myUid) {
        mutableStateOf(
            activeRels.map { rel ->
                if (rel.helperUid == myUid) rel.recipientUid else rel.helperUid
            }.toSet()
        )
    }

    val locationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        if (grants.values.any { it }) {
            permDenied = false
            scopeAskOpen = true
        } else {
            permDenied = true
        }
    }

    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier.fillMaxWidth(),
    ) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            PermissionStatusPill(
                label = if (sharingOn) stringResource(R.string.loc_share_on)
                else stringResource(R.string.loc_share_off),
                icon = Icons.Filled.LocationOn,
                tone = if (sharingOn) ConnectionTone.GREEN else ConnectionTone.SLATE,
            )
            if (sharingOn) {
                val scopeLabel = when (LocationSharingPrefs.scopeKind(context)) {
                    LocationSharingPrefs.SCOPE_ONCE ->
                        stringResource(R.string.scope_once)
                    LocationSharingPrefs.SCOPE_TEMPORARY ->
                        stringResource(R.string.scope_temp)
                    LocationSharingPrefs.SCOPE_WITH_HISTORY ->
                        stringResource(R.string.scope_with_history)
                    else -> stringResource(R.string.scope_until_stop)
                }
                PermissionStatusPill(
                    label = stringResource(R.string.loc_scope_current, scopeLabel),
                    icon = Icons.Filled.CheckCircle,
                    tone = ConnectionTone.BLUE,
                )
                if (LocationSharingPrefs.scopeKind(context) ==
                    LocationSharingPrefs.SCOPE_TEMPORARY
                ) {
                    val expiry = LocationSharingPrefs.scopeExpiresAt(context)
                    if (expiry > 0L) {
                        PermissionStatusPill(
                            label = stringResource(
                                R.string.loc_priv_expiry,
                                Fmt.clockTime(expiry, appLocale()),
                            ),
                            icon = AppIcons.History,
                            tone = ConnectionTone.AMBER,
                        )
                    }
                }
                if (uploadStatus != LocationUploadStatus.OK) {
                    val uploadMsg = when (uploadStatus) {
                        LocationUploadStatus.PENDING -> stringResource(R.string.up_pending)
                        LocationUploadStatus.FAILED -> stringResource(R.string.up_failed)
                        LocationUploadStatus.UNAVAILABLE -> stringResource(R.string.up_unavailable)
                        LocationUploadStatus.OK -> ""
                    }
                    PermissionStatusPill(
                        label = uploadMsg,
                        icon = Icons.Filled.Warning,
                        tone = ConnectionTone.AMBER,
                    )
                }
            }
        }

        if (permDenied) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.errorContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = stringResource(R.string.loc_denied_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                )
            }
        }

        if (sharingOn) {
            BigButton(
                text = stringResource(R.string.loc_share_stop),
                onClick = { stopAskOpen = true },
                danger = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("loc_stop_sharing_button"),
            )
        } else {
            BigButton(
                text = stringResource(R.string.loc_share_start),
                onClick = {
                    if (hasAnyLocationPermission(context)) {
                        scopeAskOpen = true
                    } else {
                        permAskOpen = true
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("loc_start_sharing_button"),
            )
        }

        SecondaryPillButton(
            text = stringResource(R.string.loc_interval_label),
            onClick = { intervalOpen = true },
            modifier = Modifier.testTag("loc_interval_button"),
        )

        if (onOpenOwnHistory != null) {
            SecondaryPillButton(
                text = stringResource(R.string.loc_own_history_title),
                icon = AppIcons.History,
                onClick = onOpenOwnHistory,
                modifier = Modifier.testTag("loc_own_history_button"),
            )
        }
    }

    if (permAskOpen) {
        AlertDialog(
            onDismissRequest = { permAskOpen = false },
            title = { Text(stringResource(R.string.loc_share_title)) },
            text = { Text(stringResource(R.string.loc_share_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        permAskOpen = false
                        locationLauncher.launch(
                            arrayOf(
                                Manifest.permission.ACCESS_FINE_LOCATION,
                                Manifest.permission.ACCESS_COARSE_LOCATION,
                            )
                        )
                    },
                    modifier = Modifier.testTag("loc_perm_confirm_button"),
                ) {
                    Text(stringResource(R.string.loc_share_start))
                }
            },
            dismissButton = {
                TextButton(onClick = { permAskOpen = false }) {
                    Text(stringResource(R.string.set_cancel))
                }
            },
        )
    }

    if (stopAskOpen) {
        AlertDialog(
            onDismissRequest = { stopAskOpen = false },
            title = { Text(stringResource(R.string.loc_stop_confirm_title)) },
            text = { Text(stringResource(R.string.loc_stop_confirm_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        LocationSharingPrefs.setSharingEnabled(context, false)
                        stopLocationSharing(context)
                        sharingOn = false
                        stopAskOpen = false
                        onSharingChanged?.invoke(false)
                    },
                    modifier = Modifier.testTag("loc_stop_confirm_button"),
                ) {
                    Text(stringResource(R.string.loc_share_stop))
                }
            },
            dismissButton = {
                TextButton(onClick = { stopAskOpen = false }) {
                    Text(stringResource(R.string.set_cancel))
                }
            },
        )
    }

    if (scopeAskOpen) {
        val mustPickRecipient = activeRels.isNotEmpty()
        val canStart = !mustPickRecipient || selectedRecipients.isNotEmpty()
        AlertDialog(
            onDismissRequest = { scopeAskOpen = false },
            title = { Text(stringResource(R.string.loc_scope_pick)) },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 440.dp)
                        .verticalScroll(rememberScrollState()),
                ) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = brand.blueBg.copy(alpha = 0.7f),
                        border = BorderStroke(1.dp, brand.blueFg.copy(alpha = 0.25f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(10.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.trans_sharing_prep_check),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = brand.blueFg,
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                PermissionStatusPill(
                                    label = stringResource(R.string.trans_check_gps),
                                    icon = Icons.Filled.LocationOn,
                                    tone = ConnectionTone.GREEN,
                                )
                                PermissionStatusPill(
                                    label = stringResource(R.string.trans_perm_notif_on),
                                    icon = Icons.Filled.Notifications,
                                    tone = ConnectionTone.BLUE,
                                )
                            }
                            Text(
                                text = stringResource(R.string.trans_check_notif),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    if (activeRels.isNotEmpty()) {
                        Text(
                            text = stringResource(R.string.setup_pick_title),
                            style = MaterialTheme.typography.titleSmall,
                        )
                        activeRels.forEach { rel ->
                            val uid = if (rel.helperUid == myUid) rel.recipientUid else rel.helperUid
                            val email = if (rel.helperUid == myUid) rel.recipientEmail else rel.helperEmail
                            val label = Nicknames.displayName(
                                context,
                                rel.id,
                                email,
                                stringResource(R.string.shell_member),
                                rel.recipientDeviceModel,
                            )
                            val checked = uid in selectedRecipients
                            IntervalRow(
                                selected = checked,
                                label = label,
                                onSelect = {
                                    selectedRecipients = if (checked) {
                                        selectedRecipients - uid
                                    } else {
                                        selectedRecipients + uid
                                    }
                                },
                            )
                        }
                        if (selectedRecipients.isEmpty()) {
                            Text(
                                text = stringResource(R.string.setup_pick_none),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                    }

                    ScopeOptionRow(
                        selected = picked == "once",
                        title = stringResource(R.string.scope_once),
                        help = stringResource(R.string.scope_once_help),
                        onSelect = { picked = "once" },
                    )
                    ScopeOptionRow(
                        selected = picked == "temporary",
                        title = stringResource(R.string.scope_temp),
                        help = stringResource(R.string.scope_temp_help),
                        onSelect = { picked = "temporary" },
                    )
                    if (picked == "temporary") {
                        listOf(
                            "1h" to R.string.scope_1h,
                            "8h" to R.string.scope_8h,
                            "midnight" to R.string.scope_midnight,
                        ).forEach { (choice, res) ->
                            IntervalRow(
                                selected = tempChoice == choice,
                                label = stringResource(res),
                                onSelect = { tempChoice = choice },
                            )
                        }
                    }
                    ScopeOptionRow(
                        selected = picked == "until_stop",
                        title = stringResource(R.string.scope_until_stop),
                        help = stringResource(R.string.scope_until_stop_help),
                        onSelect = { picked = "until_stop" },
                    )
                    ScopeOptionRow(
                        selected = picked == "with_history",
                        title = stringResource(R.string.scope_with_history),
                        help = stringResource(R.string.scope_with_history_help),
                        onSelect = { picked = "with_history" },
                    )
                    if (picked == "with_history") {
                        Text(
                            text = stringResource(R.string.retention_pick),
                            style = MaterialTheme.typography.titleSmall,
                        )
                        listOf(
                            LocationSharingPrefs.RETENTION_H24 to R.string.retention_h24,
                            LocationSharingPrefs.RETENTION_D7 to R.string.retention_d7,
                            LocationSharingPrefs.RETENTION_D30 to R.string.retention_d30,
                        ).forEach { (kind, res) ->
                            IntervalRow(
                                selected = retention == kind,
                                label = stringResource(res),
                                onSelect = { retention = kind },
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = canStart,
                    onClick = {
                        val tempMillis = when (tempChoice) {
                            "8h" -> System.currentTimeMillis() + 8L * 3_600_000L
                            "midnight" -> nextMidnightMillis()
                            else -> System.currentTimeMillis() + 3_600_000L
                        }
                        val plan = scopePlanFor(
                            picked, System.currentTimeMillis(), tempMillis, retention
                        )
                        LocationSharingPrefs.setScopeKind(context, plan.scopeKind)
                        LocationSharingPrefs.setScopeExpiresAt(context, plan.scopeExpiresAt)
                        LocationSharingPrefs.setRetentionKind(context, plan.retentionKind)
                        val pairs = activeRels.mapNotNull { rel ->
                            val uid = if (rel.helperUid == myUid) rel.recipientUid else rel.helperUid
                            if (uid in selectedRecipients) uid to rel.kind else null
                        }.distinctBy { it.first }
                        if (pairs.isNotEmpty()) {
                            grantLocationAuthorizations(
                                context = context,
                                recipients = pairs,
                                scopeKind = plan.scopeKind,
                                tempMillis = tempMillis,
                                retentionKind = plan.retentionKind,
                            )
                        }
                        scopeAskOpen = false
                        actuallyStart(context) {
                            sharingOn = it
                            onSharingChanged?.invoke(it)
                        }
                    },
                    modifier = Modifier.testTag("loc_scope_confirm_button"),
                ) {
                    Text(stringResource(R.string.loc_share_start))
                }
            },
            dismissButton = {
                TextButton(onClick = { scopeAskOpen = false }) {
                    Text(stringResource(R.string.set_cancel))
                }
            },
        )
    }

    if (intervalOpen) {
        AlertDialog(
            onDismissRequest = { intervalOpen = false },
            title = { Text(stringResource(R.string.loc_interval_label)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf(
                        LocationSharingPrefs.INTERVAL_30S to R.string.loc_interval_30s,
                        LocationSharingPrefs.INTERVAL_1M to R.string.loc_interval_1m,
                        LocationSharingPrefs.INTERVAL_5M to R.string.loc_interval_5m,
                    ).forEach { (ms, res) ->
                        IntervalRow(
                            selected = LocationSharingPrefs.intervalMillis(context) == ms,
                            label = stringResource(res),
                            onSelect = {
                                LocationSharingPrefs.setIntervalMillis(context, ms)
                                intervalOpen = false
                            },
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { intervalOpen = false }) {
                    Text(stringResource(R.string.cmn_ok))
                }
            },
        )
    }
}

private fun actuallyStart(context: android.content.Context, onStarted: (Boolean) -> Unit) {
    LocationSharingPrefs.setSharingEnabled(context, true)
    try {
        startLocationSharing(context)
    } catch (_: Exception) {
        // The service re-checks permissions/prefs and stops itself.
    }
    onStarted(true)
}

private fun nextMidnightMillis(): Long {
    val cal = Calendar.getInstance()
    cal.set(Calendar.HOUR_OF_DAY, 0)
    cal.set(Calendar.MINUTE, 0)
    cal.set(Calendar.SECOND, 0)
    cal.set(Calendar.MILLISECOND, 0)
    cal.add(Calendar.DAY_OF_YEAR, 1)
    return cal.timeInMillis
}

@Composable
private fun ScopeOptionRow(
    selected: Boolean,
    title: String,
    help: String,
    onSelect: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(onClick = onSelect)
            .padding(vertical = 4.dp),
    ) {
        RadioButton(selected = selected, onClick = null)
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(text = title, style = MaterialTheme.typography.titleSmall)
            Text(
                text = help,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun IntervalRow(
    selected: Boolean,
    label: String,
    onSelect: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(onClick = onSelect)
            .padding(vertical = 4.dp),
    ) {
        Checkbox(checked = selected, onCheckedChange = null)
        Text(text = label, style = MaterialTheme.typography.bodyLarge)
    }
}
