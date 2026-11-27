package com.family.remote.support.ui.components

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.family.remote.support.LocationSharingPrefs
import com.family.remote.support.R
import com.family.remote.support.hasAnyLocationPermission
import com.family.remote.support.scopePlanFor
import com.family.remote.support.startLocationSharing
import com.family.remote.support.stopLocationSharing
import com.family.remote.support.ui.components.Fmt
import com.family.remote.support.ui.components.appLocale
import java.util.Calendar

/**
 * ui/components/LocationSharingControls.kt — v0.52.0 (per-tab sequence wave);
 * v0.59 (usability phase 2) — the SCOPE PICKER lands here: the owner picks,
 * IN PLAIN LANGUAGE and BEFORE sharing turns on, how the share behaves
 * (share once / for a set time / until stopped / with journey history),
 * exactly as the master prompt requires. Writes go through the EXISTING
 * LocationSharingPrefs.setScopeKind/setScopeExpiryAt/setRetentionKind (the
 * v2 location wave's surface that had zero callers); the service already
 * honors every kind — ONCE auto-stops after the first durable write,
 * TEMPORARY arms the expiry alarm, WITH_HISTORY + retention records the
 * journey. No new backend surface. Stop Sharing stays always visible
 * while sharing.
 */
@Composable
fun LocationSharingControls(
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current

    var sharingOn by remember {
        mutableStateOf(LocationSharingPrefs.isSharingEnabled(context))
    }
    var permAskOpen by remember { mutableStateOf(false) }
    var permDenied by remember { mutableStateOf(false) }
    var stopAskOpen by remember { mutableStateOf(false) }
    var intervalOpen by remember { mutableStateOf(false) }
    // v0.59 — the scope picker state (defaults = the shipped behavior).
    var scopeAskOpen by remember { mutableStateOf(false) }
    var picked by remember { mutableStateOf("until_stop") }
    var tempChoice by remember { mutableStateOf("1h") }
    var retention by remember { mutableStateOf(LocationSharingPrefs.RETENTION_H24) }

    // ── the in-flow location permission ask (FINE+COARSE together) ──
    val locationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        if (grants.values.any { it }) {
            permDenied = false
            // v0.59 — the permission is granted; the SCOPE choice comes
            // BEFORE the share actually starts.
            scopeAskOpen = true
        } else {
            permDenied = true
        }
    }

    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier.fillMaxWidth(),
    ) {
        Text(
            text = if (sharingOn) stringResource(R.string.loc_share_on)
            else stringResource(R.string.loc_share_off),
            style = MaterialTheme.typography.bodySmall,
            color = if (sharingOn) {
                MaterialTheme.colorScheme.tertiary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
        )

        if (permDenied) {
            Text(
                text = stringResource(R.string.loc_denied_body),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }

        // v0.59 — the active scope in plain language (honesty about what
        // sharing means right now; TEMPORARY also shows its expiry).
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
            Text(
                text = stringResource(R.string.loc_scope_current, scopeLabel),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (LocationSharingPrefs.scopeKind(context) ==
                LocationSharingPrefs.SCOPE_TEMPORARY
            ) {
                val expiry = LocationSharingPrefs.scopeExpiresAt(context)
                if (expiry > 0L) {
                    Text(
                        text = stringResource(
                            R.string.loc_priv_expiry,
                            Fmt.clockTime(expiry, appLocale()),
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        if (sharingOn) {
            BigButton(
                text = stringResource(R.string.loc_share_stop),
                onClick = { stopAskOpen = true },
                danger = true,
                modifier = Modifier.fillMaxWidth(),
            )
        } else {
            BigButton(
                text = stringResource(R.string.loc_share_start),
                onClick = {
                    if (hasAnyLocationPermission(context)) {
                        // v0.59 — explain + choose BEFORE enabling (master
                        // prompt: scope explained before share starts).
                        scopeAskOpen = true
                    } else {
                        // Purpose BEFORE the system dialog (LIVE_LOCATION
                        // §5 consent contract) — and it all stays here.
                        permAskOpen = true
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            )
        }

        OutlinedButton(
            onClick = { intervalOpen = true },
            shape = MaterialTheme.shapes.small,
            colors = ButtonDefaults.outlinedButtonColors(
                contentColor = MaterialTheme.colorScheme.primary,
            ),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(text = stringResource(R.string.loc_interval_label))
        }
    }

    // ── the purpose-first permission dialog ──
    if (permAskOpen) {
        AlertDialog(
            onDismissRequest = { permAskOpen = false },
            title = { Text(stringResource(R.string.loc_share_title)) },
            text = { Text(stringResource(R.string.loc_share_body)) },
            confirmButton = {
                TextButton(onClick = {
                    permAskOpen = false
                    locationLauncher.launch(
                        arrayOf(
                            Manifest.permission.ACCESS_FINE_LOCATION,
                            Manifest.permission.ACCESS_COARSE_LOCATION,
                        )
                    )
                }) {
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

    // ── the stop confirmation ──
    if (stopAskOpen) {
        AlertDialog(
            onDismissRequest = { stopAskOpen = false },
            title = { Text(stringResource(R.string.loc_stop_confirm_title)) },
            text = { Text(stringResource(R.string.loc_stop_confirm_body)) },
            confirmButton = {
                TextButton(onClick = {
                    LocationSharingPrefs.setSharingEnabled(context, false)
                    stopLocationSharing(context)
                    sharingOn = false
                    stopAskOpen = false
                }) {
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

    // ── the scope picker: plain-language choice BEFORE enabling ──
    if (scopeAskOpen) {
        AlertDialog(
            onDismissRequest = { scopeAskOpen = false },
            title = { Text(stringResource(R.string.loc_scope_pick)) },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp)
                        .verticalScroll(rememberScrollState()),
                ) {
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
                TextButton(onClick = {
                    val tempMillis = when (tempChoice) {
                        "8h" -> 8L * 3_600_000
                        "midnight" -> nextMidnightMillis()
                        else -> 3_600_000L
                    }
                    val plan = scopePlanFor(
                        picked, System.currentTimeMillis(), tempMillis, retention
                    )
                    LocationSharingPrefs.setScopeKind(context, plan.scopeKind)
                    LocationSharingPrefs.setScopeExpiryAt(context, plan.scopeExpiresAt)
                    LocationSharingPrefs.setRetentionKind(context, plan.retentionKind)
                    scopeAskOpen = false
                    actuallyStart(context) { sharingOn = it }
                }) {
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

    // ── the interval picker ──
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

/** Start sharing: prefs first (a late start can never resurrect it), then the service. */
private fun actuallyStart(context: android.content.Context, onStarted: (Boolean) -> Unit) {
    LocationSharingPrefs.setSharingEnabled(context, true)
    try {
        startLocationSharing(context)
    } catch (_: Exception) {
        // The service re-checks permissions/prefs and stops itself.
    }
    onStarted(true)
}

/** The next local midnight — the "until midnight" TEMPORARY duration. */
private fun nextMidnightMillis(): Long {
    val cal = Calendar.getInstance()
    cal.set(Calendar.HOUR_OF_DAY, 0)
    cal.set(Calendar.MINUTE, 0)
    cal.set(Calendar.SECOND, 0)
    cal.set(Calendar.MILLISECOND, 0)
    cal.add(Calendar.DAY_OF_YEAR, 1)
    return cal.timeInMillis
}

/** A scope option: radio + title + its plain-language help line. */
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
            .clickable(onClick = onSelect),
    ) {
        RadioButton(selected = selected, onCheckedChange = null)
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
            .clickable(onClick = onSelect),
    ) {
        Checkbox(checked = selected, onCheckedChange = null)
        Text(text = label, style = MaterialTheme.typography.bodyLarge)
    }
}
