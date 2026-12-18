package com.family.remote.support.ui.tracking

import android.annotation.SuppressLint
import android.content.Context
import android.location.LocationManager
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Place
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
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
import com.family.remote.support.ui.LocalBrandColors
import com.family.remote.support.ui.components.AppIcons
import com.family.remote.support.ui.components.ConnectionTone
import com.family.remote.support.ui.components.EmptyState
import com.family.remote.support.ui.components.LoadingSkeleton
import com.family.remote.support.ui.components.PastelCircleIcon
import com.family.remote.support.ui.components.PermissionStatusPill
import com.family.remote.support.ui.components.PrimaryPillButton
import com.family.remote.support.ui.components.RetryRow
import com.family.remote.support.ui.components.SecondaryPillButton
import com.family.remote.support.ui.components.WhiteCard
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PlacesScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val brand = LocalBrandColors.current
    val scope = rememberCoroutineScope()

    var places by remember { mutableStateOf<List<SavedPlace>?>(null) }
    var loadError by remember { mutableStateOf<Exception?>(null) }
    var loadRetry by remember { mutableIntStateOf(0) }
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
        WhiteCard(shape = RoundedCornerShape(18.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.padding(14.dp),
            ) {
                PastelCircleIcon(
                    icon = Icons.Filled.Notifications,
                    bgColor = brand.blueBg,
                    iconTint = brand.blueFg,
                    size = 38.dp,
                    iconSize = 18.dp,
                )
                Text(
                    text = stringResource(R.string.place_future_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        when {
            loadError != null -> RetryRow(
                message = describeFirestoreError(context, loadError!!),
                onRetry = { loadRetry++ },
            )
            places == null -> LoadingSkeleton(rows = 4)
            places!!.isEmpty() -> WhiteCard {
                EmptyState(
                    icon = Icons.Filled.Place,
                    title = stringResource(R.string.place_none),
                    body = stringResource(R.string.place_future_note),
                )
            }
            else -> places!!.forEach { place ->
                WhiteCard(shape = RoundedCornerShape(22.dp)) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(16.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            PastelCircleIcon(
                                icon = Icons.Filled.LocationOn,
                                bgColor = brand.greenBg,
                                iconTint = brand.greenFg,
                                size = 40.dp,
                                iconSize = 20.dp,
                            )
                            Text(
                                text = place.name,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        HorizontalDivider(color = brand.cardBorder)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            PermissionStatusPill(
                                label = stringResource(R.string.place_radius_fmt, place.radiusMeters),
                                icon = Icons.Filled.LocationOn,
                                tone = ConnectionTone.BLUE,
                            )
                            PermissionStatusPill(
                                label = stringResource(R.string.place_cooldown_min, place.cooldownMinutes),
                                icon = AppIcons.History,
                                tone = ConnectionTone.SLATE,
                            )
                            if (place.arriveOn) {
                                PermissionStatusPill(
                                    label = stringResource(R.string.place_arrive),
                                    icon = Icons.Filled.Notifications,
                                    tone = ConnectionTone.GREEN,
                                )
                            }
                            if (place.departOn) {
                                PermissionStatusPill(
                                    label = stringResource(R.string.place_depart),
                                    icon = Icons.Filled.Notifications,
                                    tone = ConnectionTone.AMBER,
                                )
                            }
                        }
                        Text(
                            text = stringResource(R.string.place_status),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            SecondaryPillButton(
                                text = stringResource(R.string.cmn_edit),
                                onClick = { editorFor = place },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("place_edit_button_${place.id}"),
                            )
                            SecondaryPillButton(
                                text = stringResource(R.string.place_remove),
                                danger = true,
                                onClick = { deleting = place },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("place_remove_button_${place.id}"),
                            )
                        }
                    }
                }
            }
        }

        val atCap = (places?.size ?: 0) >= MAX_SAVED_PLACES
        if (atCap) {
            Text(
                text = stringResource(R.string.place_limit, MAX_SAVED_PLACES),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        PrimaryPillButton(
            text = stringResource(R.string.place_add),
            icon = Icons.Filled.Add,
            enabled = !atCap && !busy,
            onClick = {
                editorFor = SavedPlace(
                    id = "", name = "",
                    lat = 0.0, lng = 0.0,
                    radiusMeters = 200,
                    arriveOn = true, departOn = true,
                    cooldownMinutes = 15,
                )
            },
            modifier = Modifier.testTag("places_add_button"),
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

    deleting?.let { place ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text(stringResource(R.string.place_del_title)) },
            text = { Text(stringResource(R.string.place_del_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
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
                    },
                    modifier = Modifier.testTag("place_delete_confirm_button"),
                ) {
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

@Composable
private fun PlaceEditorDialog(
    existing: Boolean,
    initial: SavedPlace,
    onSave: (SavedPlace) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    var name by remember { mutableStateOf(initial.name) }
    var radius by remember { mutableFloatStateOf(initial.radiusMeters.toFloat()) }
    var arrive by remember { mutableStateOf(initial.arriveOn) }
    var depart by remember { mutableStateOf(initial.departOn) }
    var cooldown by remember { mutableIntStateOf(initial.cooldownMinutes) }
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
                    modifier = Modifier.testTag("place_name_input"),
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
                    steps = 18,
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
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                ) {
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
                modifier = Modifier.testTag("place_save_button"),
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
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp),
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
