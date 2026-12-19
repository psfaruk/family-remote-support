package com.family.remote.support.ui.tracking

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.family.remote.support.LocationHistoryLog
import com.family.remote.support.LocationHistoryRecord
import com.family.remote.support.LocationSharingPrefs
import com.family.remote.support.MovementClassifier
import com.family.remote.support.MovementKind
import com.family.remote.support.MovementSample
import com.family.remote.support.Nicknames
import com.family.remote.support.R
import com.family.remote.support.counterpartDeviceId
import com.family.remote.support.deleteAllOwnHistory
import com.family.remote.support.deleteHistoryRecords
import com.family.remote.support.deleteOwnHistoryForDay
import com.family.remote.support.describeFirestoreError
import com.family.remote.support.distanceMeters
import com.family.remote.support.isFirestoreUnreachable
import com.family.remote.support.readHistoryDay
import com.family.remote.support.stableDeviceId
import com.family.remote.support.ui.LocalBrandColors
import com.family.remote.support.ui.components.AppChip
import com.family.remote.support.ui.components.AppIcons
import com.family.remote.support.ui.components.EmptyState
import com.family.remote.support.ui.components.Fmt
import com.family.remote.support.ui.components.LoadingSkeleton
import com.family.remote.support.ui.components.PastelCircleIcon
import com.family.remote.support.ui.components.RetryRow
import com.family.remote.support.ui.components.SecondaryPillButton
import com.family.remote.support.ui.components.WhiteCard
import com.family.remote.support.ui.components.appLocale
import com.family.remote.support.ui.home.HomeViewModel
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.launch
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polyline
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

@Composable
fun HistoryScreen(
    user: FirebaseUser,
    vm: HomeViewModel,
    relId: String,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val brand = LocalBrandColors.current
    val locale = appLocale()
    val scope = rememberCoroutineScope()
    val ui by vm.ui.collectAsState()

    val isOwnRoute = relId == "own"
    val rel = if (isOwnRoute) null else ui.rels.firstOrNull { it.id == relId }
    val isHelper = rel?.helperUid == user.uid
    val trackedUid = when {
        isOwnRoute -> user.uid
        rel == null -> null
        isHelper -> rel.recipientUid
        else -> rel.helperUid
    }
    var resolvedDeviceId by remember(trackedUid, isOwnRoute) { mutableStateOf<String?>(null) }
    LaunchedEffect(trackedUid, isHelper, isOwnRoute) {
        resolvedDeviceId = when {
            isOwnRoute -> stableDeviceId(context)
            rel != null && !isHelper && trackedUid != null -> counterpartDeviceId(trackedUid)
            else -> null
        }
    }
    val trackedDeviceId = when {
        isOwnRoute -> resolvedDeviceId ?: stableDeviceId(context)
        rel == null -> null
        isHelper -> rel.recipientDeviceId
        else -> resolvedDeviceId
    }
    val ownData = isOwnRoute || trackedUid == user.uid
    val counterpart = rel?.let {
        if (isHelper) it.recipientEmail else it.helperEmail
    } ?: ""
    val name = if (isOwnRoute) {
        stringResource(R.string.hist_own_name)
    } else {
        Nicknames.displayName(
            context,
            relId,
            counterpart,
            stringResource(R.string.shell_member),
            rel?.recipientDeviceModel,
        )
    }

    var dayOffset by rememberSaveable { mutableIntStateOf(0) }
    val dayFormat = remember(locale) {
        SimpleDateFormat("EEE d MMM", locale)
    }

    var records by remember(dayOffset, trackedUid, trackedDeviceId) {
        mutableStateOf<List<LocationHistoryRecord>?>(null)
    }
    var histError by remember(dayOffset, trackedUid, trackedDeviceId) {
        mutableStateOf<Exception?>(null)
    }
    var readRetry by remember(dayOffset) { mutableIntStateOf(0) }
    LaunchedEffect(trackedUid, trackedDeviceId, dayOffset, readRetry) {
        if (trackedUid.isNullOrBlank() || trackedDeviceId.isNullOrBlank()) {
            records = if (rel == null && !isOwnRoute) emptyList() else null
            return@LaunchedEffect
        }
        records = null
        histError = null
        try {
            val (start, end) = dayBounds(dayOffset)
            records = readHistoryDay(trackedUid, trackedDeviceId, start, end)
        } catch (e: Exception) {
            histError = e
        }
    }

    var deleteAsk by remember { mutableStateOf(false) }
    var deleteAll by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    var deleteNote by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (!isOwnRoute && rel == null) {
            WhiteCard {
                EmptyState(
                    icon = Icons.Filled.LocationOn,
                    title = stringResource(R.string.fam_not_found),
                    body = stringResource(R.string.fam_not_found_h),
                )
            }
        } else {
            WhiteCard(shape = RoundedCornerShape(18.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.padding(14.dp),
                ) {
                    PastelCircleIcon(
                        icon = AppIcons.History,
                        bgColor = brand.blueBg,
                        iconTint = brand.blueFg,
                        size = 40.dp,
                        iconSize = 20.dp,
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = stringResource(R.string.hist_ret, name),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = stringResource(R.string.hist_purge_note),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.horizontalScroll(rememberScrollState()),
            ) {
                (0..6).forEach { offset ->
                    val label = when (offset) {
                        0 -> stringResource(R.string.hist_today)
                        1 -> stringResource(R.string.hist_yesterday)
                        else -> dayFormat.format(dayStartOf(offset))
                    }
                    AppChip(
                        selected = dayOffset == offset,
                        onClick = { dayOffset = offset },
                        label = label,
                        modifier = Modifier.testTag("history_day_chip_$offset"),
                    )
                }
            }

            when {
                histError != null -> RetryRow(
                    message = describeFirestoreError(context, histError!!),
                    onRetry = { readRetry++ },
                )
                records == null -> LoadingSkeleton(rows = 5)
                records!!.isEmpty() -> WhiteCard {
                    EmptyState(
                        icon = Icons.Filled.LocationOn,
                        title = stringResource(R.string.hist_none),
                        body = stringResource(R.string.hist_empty_scope_hint),
                    )
                }
                else -> {
                    val list = records!!.sortedBy { it.recordedAtMillis }
                    WhiteCard(shape = RoundedCornerShape(22.dp)) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(14.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                PastelCircleIcon(
                                    icon = Icons.Filled.LocationOn,
                                    bgColor = brand.blueBg,
                                    iconTint = brand.blueFg,
                                    size = 36.dp,
                                    iconSize = 18.dp,
                                )
                                Text(
                                    text = stringResource(R.string.hist_map_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                border = BorderStroke(1.dp, brand.cardBorder),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(230.dp)
                                    .testTag("history_route_map"),
                            ) {
                                HistoryRouteMap(records = list, locale = locale)
                            }
                        }
                    }
                    JourneySummaryCard(list, locale)
                    WhiteCard(shape = RoundedCornerShape(22.dp)) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(16.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.hist_title),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                            )
                            HorizontalDivider(color = brand.cardBorder)
                            list.forEach { record ->
                                Text(
                                    text = Fmt.clockTime(record.recordedAtMillis, locale) +
                                        " · " + stringResource(
                                            R.string.loc_acc_m, record.accuracyMeters
                                        ),
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                            }
                        }
                    }
                }
            }

            if (ownData && records?.isNotEmpty() == true) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SecondaryPillButton(
                        text = stringResource(R.string.del_scope_today),
                        danger = true,
                        onClick = { deleteAll = false; deleteAsk = true },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("history_delete_day_button"),
                    )
                    SecondaryPillButton(
                        text = stringResource(R.string.del_scope_all),
                        danger = true,
                        onClick = { deleteAll = true; deleteAsk = true },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("history_delete_all_button"),
                    )
                }
            }
            if (deleting) {
                Text(
                    text = stringResource(R.string.del_progress),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (deleteNote != null) {
                Text(
                    text = deleteNote!!,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.tertiary,
                )
            }
        }
    }

    if (deleteAsk) {
        AlertDialog(
            onDismissRequest = { deleteAsk = false },
            title = { Text(stringResource(R.string.del_title)) },
            text = { Text(stringResource(R.string.del_confirm_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        deleteAsk = false
                        deleting = true
                        val (start, end) = dayBounds(dayOffset)
                        scope.launch {
                            try {
                                if (deleteAll) {
                                    deleteAllOwnHistory(context)
                                } else if (dayOffset == 0) {
                                    deleteOwnHistoryForDay(context, start)
                                } else {
                                    val ids = records.orEmpty().map { it.docId }
                                    deleteHistoryRecords(user.uid, ids)
                                    LocationHistoryLog.removeAll(context, ids.toSet())
                                }
                                records = readHistoryDay(
                                    user.uid, trackedDeviceId ?: "", start, end
                                )
                                deleteNote = context.getString(R.string.del_done)
                            } catch (e: Exception) {
                                if (isFirestoreUnreachable(e)) {
                                    if (deleteAll) {
                                        LocationSharingPrefs.setPendingDeleteAll(context, true)
                                    } else {
                                        LocationSharingPrefs.setPendingDeleteDayStart(context, start)
                                    }
                                    deleteNote = context.getString(R.string.del_offline)
                                } else {
                                    deleteNote = describeFirestoreError(context, e)
                                }
                            } finally {
                                deleting = false
                            }
                        }
                    },
                    modifier = Modifier.testTag("history_delete_confirm_button"),
                ) {
                    Text(stringResource(R.string.cmn_ok))
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteAsk = false }) {
                    Text(stringResource(R.string.set_cancel))
                }
            },
        )
    }
}

@Composable
private fun HistoryRouteMap(
    records: List<LocationHistoryRecord>,
    locale: Locale,
) {
    val context = LocalContext.current
    var mapRef by remember { mutableStateOf<MapView?>(null) }
    var renderedKey by remember { mutableStateOf<String?>(null) }
    val lineColor = MaterialTheme.colorScheme.primary.toArgb()
    val startLabel = stringResource(R.string.hist_start)
    val endLabel = stringResource(R.string.hist_end)

    Box(modifier = Modifier.fillMaxSize()) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                MapView(ctx).apply {
                    setTileSource(TileSourceFactory.MAPNIK)
                    setMultiTouchControls(true)
                    zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
                    controller.setZoom(14.0)
                }.also { mapRef = it }
            },
            update = { map ->
                val key = "${records.size}:${records.firstOrNull()?.docId}:${records.lastOrNull()?.docId}"
                if (key != renderedKey && records.isNotEmpty()) {
                    renderedKey = key
                    map.overlays.removeAll { it is Marker || it is Polyline }
                    val points = records.map { GeoPoint(it.lat, it.lng) }
                    if (points.size >= 2) {
                        val poly = Polyline(map).apply {
                            setPoints(points)
                            outlinePaint.color = lineColor
                            outlinePaint.strokeWidth = 7f
                        }
                        map.overlays.add(poly)
                    }
                    val first = records.first()
                    val startMarker = Marker(map).apply {
                        position = GeoPoint(first.lat, first.lng)
                        setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                        ContextCompat.getDrawable(context, R.drawable.ic_hist_start)?.let { icon = it }
                        title = startLabel
                        snippet = Fmt.clockTime(first.recordedAtMillis, locale)
                    }
                    map.overlays.add(startMarker)

                    if (records.size >= 2) {
                        val last = records.last()
                        val endMarker = Marker(map).apply {
                            position = GeoPoint(last.lat, last.lng)
                            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                            ContextCompat.getDrawable(context, R.drawable.ic_hist_end)?.let { icon = it }
                            title = endLabel
                            snippet = Fmt.clockTime(last.recordedAtMillis, locale)
                        }
                        map.overlays.add(endMarker)
                    }

                    map.post {
                        if (points.size == 1) {
                            map.controller.setZoom(15.5)
                            map.controller.setCenter(points.first())
                        } else {
                            try {
                                val box = BoundingBox.fromGeoPointsSafe(points)
                                map.zoomToBoundingBox(box, false, 48)
                            } catch (_: Exception) {
                                map.controller.setCenter(points.last())
                            }
                        }
                    }
                    map.invalidate()
                }
            },
        )

        Column(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(8.dp),
        ) {
            listOf(
                "+" to stringResource(R.string.cd_map_zoom_in),
                "–" to stringResource(R.string.cd_map_zoom_out),
            ).forEach { (glyph, label) ->
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .clickable(
                            role = Role.Button,
                            onClickLabel = label,
                            onClick = {
                                if (glyph == "+") mapRef?.controller?.zoomIn()
                                else mapRef?.controller?.zoomOut()
                            },
                        ),
                ) {
                    Text(
                        text = glyph,
                        fontSize = 20.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        Text(
            text = stringResource(R.string.map_attribution_osm),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 8.dp, bottom = 4.dp),
        )
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> mapRef?.onResume()
                Lifecycle.Event.ON_PAUSE -> mapRef?.onPause()
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            mapRef?.onPause()
        }
    }
}

/** The journey summary: points, distance, span, movement, honesty note. */
@Composable
private fun JourneySummaryCard(
    records: List<LocationHistoryRecord>,
    locale: Locale,
) {
    val brand = LocalBrandColors.current
    WhiteCard(shape = RoundedCornerShape(22.dp)) {
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(16.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                PastelCircleIcon(
                    icon = AppIcons.History,
                    bgColor = brand.greenBg,
                    iconTint = brand.greenFg,
                    size = 36.dp,
                    iconSize = 18.dp,
                )
                Text(
                    text = stringResource(R.string.hist_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
            }
            HorizontalDivider(color = brand.cardBorder)
            Text(
                text = stringResource(R.string.hist_sum_points, records.size),
                style = MaterialTheme.typography.bodyMedium,
            )
            val distance = records.zipWithNext().sumOf { (a, b) ->
                distanceMeters(a.lat, a.lng, b.lat, b.lng)
            }
            val kmText = String.format(locale, "%.1f km", distance / 1000.0)
            Text(
                text = stringResource(R.string.hist_sum_dist, kmText),
                style = MaterialTheme.typography.bodyMedium,
            )
            val first = records.first().recordedAtMillis
            val last = records.last().recordedAtMillis
            Text(
                text = stringResource(
                    R.string.hist_sum_time,
                    Fmt.clockTime(first, locale),
                    Fmt.clockTime(last, locale),
                ),
                style = MaterialTheme.typography.bodyMedium,
            )
            val samples = records.map {
                MovementSample(
                    timeMillis = it.recordedAtMillis,
                    lat = it.lat,
                    lng = it.lng,
                    speedMetersPerSecond = it.speedMetersPerSecond,
                )
            }
            val estimate = MovementClassifier.classifyJourneyTail(samples)
            if (estimate != null && !estimate.insufficientEvidence) {
                val kindLabel = when (estimate.kind) {
                    MovementKind.WALK -> stringResource(R.string.ins_walk)
                    MovementKind.CYCLE -> stringResource(R.string.ins_cycle)
                    MovementKind.VEHICLE -> stringResource(R.string.ins_vehicle)
                    MovementKind.STILL -> stringResource(R.string.ins_still)
                }
                Text(
                    text = stringResource(R.string.ins_move, kindLabel),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            Text(
                text = stringResource(R.string.hist_sum_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private fun dayStartOf(offset: Int): Long {
    val cal = Calendar.getInstance()
    cal.set(Calendar.HOUR_OF_DAY, 0)
    cal.set(Calendar.MINUTE, 0)
    cal.set(Calendar.SECOND, 0)
    cal.set(Calendar.MILLISECOND, 0)
    cal.add(Calendar.DAY_OF_YEAR, -offset)
    return cal.timeInMillis
}

private fun dayBounds(offset: Int): Pair<Long, Long> {
    val start = dayStartOf(offset)
    return start to (start + 24L * 3_600_000)
}
