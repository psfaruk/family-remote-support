package com.family.remote.support.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.family.remote.support.LiveLocationView
import com.family.remote.support.watchLiveLocation

/**
 * v2 (Phase 8, F2) — the ONE live-location watcher composable.
 *
 * The audit's F2: TrackingTab and TrackingDetailScreen copy-pasted the SAME
 * keyed-retry watcher block (18 lines each, drifting one comment apart).
 * This state-holder composable is the single implementation:
 *
 *   val watch = rememberLiveLocationWatcher(trackedUid, trackedDeviceId)
 *   watch.live / watch.error / watch.retry()          // state + keyed restart
 *
 * Screen-scoped single-doc listener discipline is unchanged (ONE watcher
 * per screen, DisposableEffect-removed on leave; [retry] bumps the effect
 * key for an honest keyed restart).
 */
class LiveLocationWatchState {
    /** The live fix (null = no doc / stopped). */
    var live by mutableStateOf<LiveLocationView?>(null)

    /** The watch failure (null while healthy) — a STATE, not a screen error. */
    var error by mutableStateOf<Exception?>(null)

    /** The keyed-restart counter (bumped by [retry]). */
    var retryKey by mutableIntStateOf(0)

    /** Honest keyed restart — the DisposableEffect re-runs, listener re-opens. */
    fun retry() { retryKey += 1 }
}

@Composable
fun rememberLiveLocationWatcher(
    trackedUid: String?,
    trackedDeviceId: String?,
): LiveLocationWatchState {
    val state = remember(trackedUid, trackedDeviceId) { LiveLocationWatchState() }
    DisposableEffect(trackedUid, trackedDeviceId, state.retryKey) {
        var stop: (() -> Unit)? = null
        if (!trackedUid.isNullOrBlank() && !trackedDeviceId.isNullOrBlank()) {
            stop = watchLiveLocation(
                uid = trackedUid,
                deviceId = trackedDeviceId,
                onChange = { view ->
                    state.live = view
                    state.error = null
                },
                onError = { e -> state.error = e },
            )
        }
        onDispose { stop?.invoke() }
    }
    return state
}
