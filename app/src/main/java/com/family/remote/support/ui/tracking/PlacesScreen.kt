package com.family.remote.support.ui.tracking

import android.annotation.SuppressLint
import android.content.Context
import android.location.LocationManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Place
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.family.remote.support.MAX_SAVED_PLACES
import com.family.remote.support.R
import com.family.remote.support.SavedPlace
import com.family.remote.support.createSavedPlace
import com.family.remote.support.deleteSavedPlace
import com.family.remote.support.describeFirestoreError
import com.family.remote.support.hasAnyLocationPermission
import com.family.remote.support.readSavedPlaces
import com.family.remote.support.updateSavedPlace
import com.family.remote.support.ui.components.BigButton
import com.family.remote.support.ui.components.EmptyState
import com.family.remote.support.ui.components.LoadingSkeleton
import com.family.remote.support.ui.components.RetryRow
import com.family.remote.support.ui.components.SectionCard
import com.family.remote.support.ui.components.PremiumPageHeader
import kotlinx.coroutines.launch

/**
 * ui/tracking/PlacesScreen.kt — v0.59 (usability phase 3) — the REAL
 * Places screen (route tracking/places, where a WipTab placeholder used
 * to dead-end even the place-alert notification row). The backend
 * (engine + repo + rules + notifier) existed with ZERO user surface; this
 * screen completes the surface — no second geofencing engine, no rules
 * change, CRUD exactly through PlaceAlertRepo.
 *
 * Senior model: a place = "this phone's current location, saved under a
 * name, with a radius". Adding does NOT need a map-picker journey —
 * the honest, simple flow is name + radius + arrive/departure toggles +
 * cooldown, positioned at the phone's current fix (place_pos_note says
 * so plainly). Monitoring truth: place_status — alerts run while
 * location sharing is on (the engine rides the sharing pipeline).
 *
 * Quota: ONE bounded read per screen open + user-action CRUD (the §75
 * pattern); no listener, no polling.
 */
@Composable
fun PlacesScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var places by remember { mutableStateOf<List<SavedPlace>?>(null) }
    var loadError by remember { mutableStateOf<Exception?>(null) }
    var loadRetry by remember { mutableStateOf(0) }
    // editor state: null = closed; a SavedPlace with a blank id = add.
    var editorFor by remember { mutableStateOf<SavedPlace?>(null) }
    var deleting by remember { mutableStateOf<SavedPlace?>(null) }
    var busy by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<String?>(null) }
    var opError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(loadRetry) {
        loadError = null
        try {
            places = readSavedPlaces()
        } catch (e: Exception) {
            loadError = e
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        PremiumPageHeader(
            title = stringResource(R.string.place_my_title),
            subtitle = stringResource(R.string.place_future_note),
            icon = Icons.Filled.Place,
        )
        when {
            loadError != null -> RetryRow(
                message = describeFirestoreError(context, loadError!!),
                onRetry = { loadRetry++ },
            )
            places == null -> LoadingSkeleton(rows = 4)
            places!!.isEmpty() -> EmptyState(
                icon = Icons.Filled.Place,
                title = stringResource(R.string.place_none),
                body = stringResource(R.string.place_future_note),
            )
            else -> places!!.forEach { place ->
                SectionCard(title = place.name, icon = Icons.Filled.LocationOn) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = stringResource(
                                R.string.place_radius_fmt, place.radiusMeters
                            ) + " · " + stringResource(
                                R.string.place_cooldown_min, place.cooldownMinutes
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = listOfNotNull(
                                if (place.arriveOn) stringResource(R.string.place_arrive) else null,
                                if (place.departOn) stringResource(R.string.place_depart) else null,
                            ).joinToString(" · ").ifEmpty {
                                stringResource(R.string.place_none)
                            },
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        // The honest active-status line.
                        Text(
                            text = stringResource(R.string.place_status),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            OutlinedButton(onClick = {
                                editorFor = place
                            }) {
                                Text(stringResource(R.string.cmn_edit))
                            }
                            OutlinedButton(onClick = { deleting = place }) {
                                Text(stringResource(R.string.place_remove))
                            }
                        }
                    }
                }
            }
        }

        // The cap is honest, not a surprise: the button itself goes
        // disabled and the limit note says why.
        val atCap = (places?.size ?: 0) >= MAX_SAVED_PLACES
        if (atCap) {
            Text(
                text = stringResource(R.string.place_limit, MAX_SAVED_PLACES),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        BigButton(
            text = stringResource(R.string.place_add),
            enabled = !atCap,
            onClick = {
                editorFor = SavedPlace(
                    id = "", name = "",
                    lat = 0.0, lng = 0.0,
                    radiusMeters = 200,
                    arriveOn = true, departOn = true,
                    cooldownMinutes = 15,
                )
            },
            modifier = Modifier.fillMaxWidth(),
        )

        if (notice != null) {
            Text(
                text = notice!!,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.tertiary,
            )
        }
        if (opError != null) {
            Text(
                text = opError!!,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
            )
        }
    }

    // ── the add/edit editor ──
    editorFor?.let { editing ->
        PlaceEditorDialog(
            existing = editing.id.isNotBlank(),
            initial = editing,
            onSave = { draft ->
                editorFor = null
                busy = true
                scope.launch {
                    try {
                        if (editing.id.isNotBlank()) {
                            updateSavedPlace(context, places.orEmpty(), draft)
                        } else {
                            createSavedPlace(context, places.orEmpty(), draft)
                        }
                        places = readSavedPlaces()
                        notice = context.getString(R.string.place_saved_ok)
                        opError = null
                    } catch (e: Exception) {
                        opError = describeFirestoreError(context, e)
                    } finally {
                        busy = false
                    }
                }
            },
            onDismiss = { editorFor = null },
        )
    }

    // ── delete confirmation ──
    deleting?.let { place ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text(stringResource(R.string.place_del_title)) },
            text = { Text(stringResource(R.string.place_del_body)) },
            confirmButton = {
                TextButton(onClick = {
                    val toDelete = place
                    deleting = null
                    busy = true
                    scope.launch {
                        try {
                            deleteSavedPlace(context, places.orEmpty(), toDelete.id)
                            places = readSavedPlaces()
                            opError = null
                        } catch (e: Exception) {
                            opError = describeFirestoreError(context, e)
                        } finally {
                            busy = false
                        }
                    }
                }) {
                    Text(stringResource(R.string.place_remove))
                }
            },
            dismissButton = {
                TextButton(onClick = { deleting = null }) {
                    Text(stringResource(R.string.set_cancel))
                }
            },
        )
    }
}

/**
 * The editor: name, radius (50–1000 m), arrive/departure toggles,
 * cooldown presets — positioned at the phone's current fix (edit keeps
 * the saved position; the note explains the truth either way).
 */
@Composable
private fun PlaceEditorDialog(
    existing: Boolean,
    initial: SavedPlace,
    onSave: (SavedPlace) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    var name by remember { mutableStateOf(initial.name) }
    var radius by remember { mutableStateOf(initial.radiusMeters.toFloat()) }
    var arrive by remember { mutableStateOf(initial.arriveOn) }
    var depart by remember { mutableStateOf(initial.departOn) }
    var cooldown by remember { mutableStateOf(initial.cooldownMinutes) }
    // The phone's current fix (add flow); null → the honest no-fix line.
    var fix by remember { mutableStateOf<Pair<Double, Double>?>(null) }
    var fixTried by remember { mutableStateOf(false) }
    LaunchedEffect(initial.id) {
        if (!existing && !fixTried) {
            fixTried = true
            fix = lastKnownFix(context)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(stringResource(if (existing) R.string.cmn_edit else R.string.place_add))
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.verticalScroll(rememberScrollState()),
            ) {
                TextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.place_name)) },
                    placeholder = { Text(stringResource(R.string.place_name_hint)) },
                    singleLine = true,
                )
                if (!existing) {
                    Text(
                        text = stringResource(R.string.place_pos_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (fix == null) {
                        Text(
                            text = stringResource(R.string.place_no_fix),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
                Text(
                    text = stringResource(R.string.place_radius) + " · " +
                        stringResource(R.string.place_radius_fmt, radius.toInt()),
                    style = MaterialTheme.typography.titleSmall,
                )
                Slider(
                    value = radius,
                    onValueChange = { radius = it },
                    valueRange = 50f..1000f,
                    steps = 18, // 50 m steps across 50–1000
                )
                ToggleLine(
                    label = stringResource(R.string.place_arrive),
                    checked = arrive,
                    onCheckedChange = { arrive = it },
                )
                ToggleLine(
                    label = stringResource(R.string.place_depart),
                    checked = depart,
                    onCheckedChange = { depart = it },
                )
                Text(
                    text = stringResource(R.string.place_cooldown),
                    style = MaterialTheme.typography.titleSmall,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(5, 15, 30, 60, 120).forEach { mins ->
                        com.family.remote.support.ui.components.AppChip(
                            selected = cooldown == mins,
                            onClick = { cooldown = mins },
                            label = stringResource(R.string.place_cooldown_min, mins),
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onSave(
                        SavedPlace(
                            id = initial.id,
                            name = name.trim(),
                            lat = if (existing) initial.lat else (fix?.first ?: 0.0),
                            lng = if (existing) initial.lng else (fix?.second ?: 0.0),
                            radiusMeters = radius.toInt().coerceIn(50, 1000),
                            arriveOn = arrive,
                            departOn = depart,
                            cooldownMinutes = cooldown.coerceIn(5, 120),
                        )
                    )
                },
                enabled = name.isNotBlank() && (existing || fix != null),
            ) {
                Text(stringResource(R.string.place_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.set_cancel))
            }
        },
    )
}

@Composable
private fun ToggleLine(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(text = label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

/** Best-effort last-known fix from the platform providers (no listener). */
@SuppressLint("MissingPermission")
private fun lastKnownFix(context: Context): Pair<Double, Double>? {
    if (!hasAnyLocationPermission(context)) return null
    val lm = context.getSystemService(LocationManager::class.java) ?: return null
    val gps = try { lm.getLastKnownLocation(LocationManager.GPS_PROVIDER) } catch (_: Exception) { null }
    val net = try { lm.getLastKnownLocation(LocationManager.NETWORK_PROVIDER) } catch (_: Exception) { null }
    val best = listOfNotNull(gps, net).maxByOrNull { it.time } ?: return null
    return best.latitude to best.longitude
}
