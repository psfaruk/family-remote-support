package com.family.remote.support.ui.tracking

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.family.remote.support.LocationHistoryRecord
import com.family.remote.support.MovementClassifier
import com.family.remote.support.MovementKind
import com.family.remote.support.MovementSample
import com.family.remote.support.Nicknames
import com.family.remote.support.R
import com.family.remote.support.deleteAllOwnHistory
import com.family.remote.support.deleteHistoryRecords
import com.family.remote.support.describeFirestoreError
import com.family.remote.support.distanceMeters
import com.family.remote.support.readHistoryDay
import com.family.remote.support.ui.components.AppChip
import com.family.remote.support.ui.components.BigButton
import com.family.remote.support.ui.components.EmptyState
import com.family.remote.support.ui.components.Fmt
import com.family.remote.support.ui.components.LoadingSkeleton
import com.family.remote.support.ui.components.RetryRow
import com.family.remote.support.ui.components.SectionCard
import com.family.remote.support.ui.components.PremiumPageHeader
import com.family.remote.support.ui.components.appLocale
import com.family.remote.support.ui.home.HomeViewModel
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/**
 * ui/tracking/HistoryScreen.kt — v0.59 (usability phase 3) — the REAL
 * history screen (route tracking/{relId}/history, previously an UNREACHABLE
 * WipTab: the trackingHistory() helper had zero callers). The backend
 * (writeHistoryRecord / readHistoryDay / deletes + retention rules)
 * existed with zero UI consumers.
 *
 * Senior model: pick a day (chips: Today / Yesterday / a few more days),
 * see the honest record list + journey summary. Empty is HONEST — history
 * only exists when the sharer picked "keep history" (the Phase 2 scope
 * picker); the empty state says exactly that, never a fake blank.
 *
 * Deletes are the OWNER's own-data affordance only (the rules' delete
 * path is owner-only): shown solely when the tracked member is this user
 * (trackedUid == user.uid — the own-device member).
 *
 * Quota: ONE bounded day-query per screen open + on day change (a user
 * action); no listener, no polling. Retention rules remain the authority
 * — the UI never claims to keep more than retention allows.
 */
@Composable
fun HistoryScreen(
    user: FirebaseUser,
    vm: HomeViewModel,
    relId: String,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val locale = appLocale()
    val scope = rememberCoroutineScope()
    val ui by vm.ui.collectAsState()

    val rel = ui.rels.firstOrNull { it.id == relId }
    val trackedUid = rel?.recipientUid
    val trackedDeviceId = rel?.recipientDeviceId
    val ownData = trackedUid == user.uid
    val counterpart = rel?.let {
        if (it.helperUid == user.uid) it.recipientEmail else it.helperEmail
    } ?: ""
    val name = Nicknames.displayName(context, relId, counterpart, counterpart)

    // ── the day picker: today + 6 previous days as chips ──
    var dayOffset by rememberSaveable { mutableStateOf(0) }
    val dayFormat = remember(locale) {
        SimpleDateFormat("EEE d MMM", locale)
    }

    // ── the bounded day read (user action = screen open / day change) ──
    var records by remember(dayOffset) { mutableStateOf<List<LocationHistoryRecord>?>(null) }
    var histError by remember(dayOffset) { mutableStateOf<Exception?>(null) }
    var readRetry by remember(dayOffset) { mutableStateOf(0) }
    LaunchedEffect(trackedUid, trackedDeviceId, dayOffset, readRetry) {
        if (trackedUid.isNullOrBlank() || trackedDeviceId.isNullOrBlank()) {
            records = emptyList()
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

    // ── delete state (own data only) ──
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
        PremiumPageHeader(
            title = stringResource(R.string.hist_title),
            subtitle = stringResource(R.string.hist_ret, name),
            icon = Icons.Filled.LocationOn,
        )
        if (rel == null) {
            EmptyState(
                icon = Icons.Filled.LocationOn,
                title = stringResource(R.string.fam_not_found),
                body = stringResource(R.string.fam_not_found_h),
            )
        } else {
            Text(
                text = stringResource(R.string.hist_ret, name),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            // v2 (Phase 9): the retention FACTS line — expiry is server-real
            // (the Worker /purge makes physical deletion true, T4), so the
            // screen says so instead of implying a hidden archive.
            Text(
                text = stringResource(R.string.hist_purge_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            // ── day chips ──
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
                    )
                }
            }

            when {
                histError != null -> RetryRow(
                    message = describeFirestoreError(context, histError!!),
                    onRetry = { readRetry++ },
                )
                records == null -> LoadingSkeleton(rows = 5)
                records!!.isEmpty() -> EmptyState(
                    icon = Icons.Filled.LocationOn,
                    title = stringResource(R.string.hist_none),
                    // The honest tie to the scope picker: without
                    // WITH_HISTORY no records exist — by design.
                    body = stringResource(R.string.hist_empty_scope_hint),
                )
                else -> {
                    val list = records!!
                    JourneySummaryCard(list, locale)
                    SectionCard(title = stringResource(R.string.hist_title)) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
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

            // ── own-data deletes (owner-only per the rules) ──
            if (ownData && records?.isNotEmpty() == true) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedButton(onClick = { deleteAll = false; deleteAsk = true }) {
                        Text(stringResource(R.string.del_scope_today))
                    }
                    OutlinedButton(onClick = { deleteAll = true; deleteAsk = true }) {
                        Text(stringResource(R.string.del_scope_all))
                    }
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

    // ── the delete confirmations ──
    if (deleteAsk) {
        AlertDialog(
            onDismissRequest = { deleteAsk = false },
            title = { Text(stringResource(R.string.del_title)) },
            text = { Text(stringResource(R.string.del_confirm_body)) },
            confirmButton = {
                TextButton(onClick = {
                    deleteAsk = false
                    deleting = true
                    scope.launch {
                        try {
                            if (deleteAll) {
                                deleteAllOwnHistory(context)
                            } else {
                                deleteHistoryRecords(
                                    user.uid,
                                    records.orEmpty().map { it.docId },
                                )
                            }
                            val (start, end) = dayBounds(dayOffset)
                            records = readHistoryDay(
                                user.uid, trackedDeviceId ?: "", start, end
                            )
                            deleteNote = context.getString(R.string.del_done)
                        } catch (e: Exception) {
                            deleteNote = describeFirestoreError(context, e)
                        } finally {
                            deleting = false
                        }
                    }
                }) {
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

/** The journey summary: points, distance, span, movement, honesty note. */
@Composable
private fun JourneySummaryCard(
    records: List<LocationHistoryRecord>,
    locale: Locale,
) {
    SectionCard(title = stringResource(R.string.hist_title)) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = stringResource(R.string.hist_sum_points, records.size),
                style = MaterialTheme.typography.bodyMedium,
            )
            // Straight-line approximation between consecutive points —
            // the note says exactly that (never "exact path").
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
            // Movement kind where the classifier's evidence supports it.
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

/** Local-midnight day start for an offset (0 = today). */
private fun dayStartOf(offset: Int): Long {
    val cal = Calendar.getInstance()
    cal.set(Calendar.HOUR_OF_DAY, 0)
    cal.set(Calendar.MINUTE, 0)
    cal.set(Calendar.SECOND, 0)
    cal.set(Calendar.MILLISECOND, 0)
    cal.add(Calendar.DAY_OF_YEAR, -offset)
    return cal.timeInMillis
}

/** [start, end) day window for an offset. */
private fun dayBounds(offset: Int): Pair<Long, Long> {
    val start = dayStartOf(offset)
    return start to (start + 24L * 3_600_000)
}
