package com.family.remote.support.ui.home

import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.family.remote.support.ConfigRepo
import com.family.remote.support.FindMyDeviceService
import com.family.remote.support.NotificationsLog
import com.family.remote.support.PresenceView
import com.family.remote.support.RelationshipView
import com.family.remote.support.RingAlertView
import com.family.remote.support.ServerClock
import com.family.remote.support.SessionView
import com.family.remote.support.UserIdentity
import com.family.remote.support.cancelSession
import com.family.remote.support.counterpartDeviceId
import com.family.remote.support.denySession
import com.family.remote.support.endSession
import com.family.remote.support.expireRingAlert
import com.family.remote.support.expireSession
import com.family.remote.support.getSession
import com.family.remote.support.grantSession
import com.family.remote.support.isActiveAt
import com.family.remote.support.isStaleRinging
import com.family.remote.support.removeGuestRelationship
import com.family.remote.support.removeRelationship
import com.family.remote.support.requestSession
import com.family.remote.support.revokeRelationship
import com.family.remote.support.ringCooldownRemainingMillis
import com.family.remote.support.stopRingAlert
import com.family.remote.support.triggerRingAlert
import com.family.remote.support.watchDevicePresence
import com.family.remote.support.watchIncomingRingAlerts
import com.family.remote.support.watchOutgoingRingAlerts
import com.family.remote.support.watchRelationships
import com.family.remote.support.watchSessions
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * ui/home/HomeViewModel.kt — the ONE watcher of the home subtree
 * (FRONTEND_ARCHITECTURE §4: one ViewModel per screen area owning
 * StateFlow&lt;UiState&gt;).
 *
 * Quota discipline (§75) drove the shape: the dashboard, the family list,
 * the member detail and the session screens all read THIS state — the
 * Firestore listeners (sessions ×2, relationships ×2, one presence doc
 * per live link) open exactly ONCE for the whole subtree, in
 * [viewModelScope], and are swapped deterministically when the signed-in
 * user changes. Screens never open their own listeners.
 *
 * Finished sessions are fetched ONE-SHOT, only when a session that was
 * open a moment ago disappears from the live watch (the documented
 * SessionRepo contract) — there is deliberately no "history query".
 */
class HomeViewModel(app: android.app.Application) : AndroidViewModel(app) {

    /** Application context — local-only log records (never an Activity). */
    private val appCtx = app

    /** Everything the home subtree renders. */
    data class UiState(
        val loading: Boolean = true,
        /** Live OPEN sessions (both roles), newest first (watchSessions). */
        val sessions: List<SessionView> = emptyList(),
        /** All relationships (both roles), unsorted. */
        val rels: List<RelationshipView> = emptyList(),
        /**
         * Sessions that were open and have since closed — one-shot reads,
         * kept newest-first, bounded (the honest "just ended" list).
         */
        val finished: List<SessionView> = emptyList(),
        /** Linked-phone presence by relationship id (null = unavailable). */
        val presence: Map<String, PresenceView?> = emptyMap(),
        /** Live incoming emergency Find My Device ring alerts targeting this user. */
        val incomingRings: List<RingAlertView> = emptyList(),
        /** Live outgoing emergency ring alerts sent by this user. */
        val outgoingRings: List<RingAlertView> = emptyList(),
        /** Local timestamp (epoch ms) of the last ring triggered per relationship id (cooldown). */
        val lastRingSentByRel: Map<String, Long> = emptyMap(),
        /** Primary-listener failure (routed, never swallowed — audit #5). */
        val error: Exception? = null,
    )

    private val _ui = MutableStateFlow(UiState())
    val ui: StateFlow<UiState> = _ui.asStateFlow()

    private var user: FirebaseUser? = null
    private var stopSessions: (() -> Unit)? = null
    private var stopRels: (() -> Unit)? = null
    private var stopIncomingRings: (() -> Unit)? = null
    private var stopOutgoingRings: (() -> Unit)? = null
    private val stopPresence = mutableMapOf<String, () -> Unit>()
    private var seenOpenIds: Set<String> = emptySet()
    private val startedRingIds = mutableSetOf<String>()
    private var prevIncomingRingIds: Set<String> = emptySet()

    /** v2 (Phase 10): the transition recorders' remembered snapshots — the
     * listener's own diffs (zero extra Firestore reads; the 10-minute
     * (type, arg2) dedupe absorbs overlaps with AskNotifier's FCM rows). */
    private val prevSessions = mutableMapOf<String, SessionView>()
    private val prevRels = mutableMapOf<String, RelationshipView>()
    private val warnedGuestExpiry = mutableSetOf<String>()

    /** v0.53.0 — session ids already config-prewarmed (the latency fix). */
    private val prewarmedIds = mutableSetOf<String>()

    /** v2 (F5) — per-stream failure flags: retry() re-opens only the stream
     * that actually failed; the healthy one and its cached rows are never
     * torn down. */
    private var sessionsFailed = false
    private var relsFailed = false

    /** The signed-in user changed (sign-in, sign-out) — swap every listener. */
    fun setUser(newUser: FirebaseUser?) {
        if (newUser?.uid == user?.uid) return
        user = newUser
        restart()
    }

    /**
     * Re-run after a transient failure (the ErrorPanel retry button).
     *
     * v2 (F5): GRANULAR — only the stream that failed is re-opened; the
     * old all-or-nothing restart() tore down every listener and reset
     * every cache (rows vanished, then reloaded from zero) for a failure
     * that belonged to one listener. When neither stream is flagged
     * (e.g. the error came from a one-shot action) the legacy full restart
     * remains as the honest fallback.
     */
    fun retry() {
        val anyFailed = sessionsFailed || relsFailed
        if (sessionsFailed) openSessions()
        if (relsFailed) openRels()
        if (!anyFailed) restart()
    }

    private fun restart() {
        stopAll()
        val u = user
        if (u == null) {
            _ui.value = UiState()
            return
        }
        _ui.value = UiState(loading = true)
        openSessions()
        openRels()
        openRingListeners()
    }

    private fun openRingListeners() {
        val u = user ?: return
        stopIncomingRings?.invoke()
        stopOutgoingRings?.invoke()

        stopIncomingRings = watchIncomingRingAlerts(
            u,
            onUpdate = { raw ->
                val now = ServerClock.now()
                val active = mutableListOf<RingAlertView>()
                for (alert in raw) {
                    if (alert.isStaleRinging(now)) {
                        viewModelScope.launch { expireRingAlert(alert.id, u.uid) }
                    } else if (alert.isActiveAt(now)) {
                        active += alert
                    }
                }
                val activeIds = active.map { it.id }.toSet()
                // If an alert that was ringing got stopped remotely, silence immediately.
                val gone = prevIncomingRingIds - activeIds
                val curServiceAlertId = FindMyDeviceService.activeRing.value?.alertId
                if (curServiceAlertId != null && curServiceAlertId in gone) {
                    FindMyDeviceService.stopRinging(appCtx, alertId = curServiceAlertId, notifyServer = false)
                }
                prevIncomingRingIds = activeIds

                // Trigger loud emergency ring for any newly received active alert.
                val newest = active.firstOrNull()
                if (newest != null && newest.id !in startedRingIds) {
                    startedRingIds += newest.id
                    FindMyDeviceService.startRinging(
                        context = appCtx,
                        alertId = newest.id,
                        relId = newest.relId,
                        senderName = newest.senderName,
                        expiresAtMillis = newest.expiresAtMillis,
                    )
                    NotificationsLog.recordAt(
                        appCtx,
                        "ring_received",
                        System.currentTimeMillis(),
                        newest.senderName.ifBlank { null },
                        newest.relId,
                    )
                }
                _ui.update { it.copy(incomingRings = active) }
            },
            onError = { _ ->
                // Best-effort secondary listener: never wipe primary Home UI on rules/network hiccup.
            },
        )

        stopOutgoingRings = watchOutgoingRingAlerts(
            u,
            onUpdate = { raw ->
                val now = ServerClock.now()
                val active = mutableListOf<RingAlertView>()
                for (alert in raw) {
                    if (alert.isStaleRinging(now)) {
                        viewModelScope.launch { expireRingAlert(alert.id, u.uid) }
                    } else if (alert.isActiveAt(now)) {
                        active += alert
                    }
                }
                _ui.update { it.copy(outgoingRings = active) }
            },
            onError = { _ -> },
        )
    }

    /** The sessions stream on its own (v2 F5 — also the granular retry path). */
    private fun openSessions() {
        val u = user ?: return
        stopSessions?.invoke()
        stopSessions = watchSessions(
            u,
            onUpdate = { open ->
                sessionsFailed = false
                // v2 (Phase 10): session_asked / session_started / session_ended
                // rows from the listener's own diff (the notification center's
                // honest feed; dedupe absorbs AskNotifier's FCM-time rows).
                NotificationsLog.recordSessionTransitions(appCtx, u.uid, prevSessions, open)
                prewarmSessionConfig(open)
                trackJustClosed(open)
                _ui.update { it.copy(sessions = open, loading = false, error = if (relsFailed) it.error else null) }
            },
            onError = { e ->
                sessionsFailed = true
                _ui.update { it.copy(loading = false, error = e) }
            },
        )
    }

    /** The relationships stream on its own (v2 F5 — also the granular retry path). */
    private fun openRels() {
        val u = user ?: return
        stopRels?.invoke()
        stopRels = watchRelationships(
            u,
            onUpdate = { rels ->
                relsFailed = false
                // v2 (Phase 10): rel_revoked / guest_expired rows from the
                // listener's own diff — the guest-expiry row the journey
                // matrix promises (Family deep link; dimmed row).
                NotificationsLog.recordRelationshipTransitions(appCtx, u.uid, prevRels, rels)
                NotificationsLog.recordGuestExpiryWarnings(
                    appCtx, rels, ServerClock.now(), warnedGuestExpiry, u.uid,
                )
                reconcilePresence(rels, u.uid)
                _ui.update { it.copy(rels = rels, loading = false, error = if (sessionsFailed) it.error else null) }
            },
            onError = { e ->
                relsFailed = true
                _ui.update { it.copy(loading = false, error = e) }
            },
        )
    }

    /**
     * v0.53.0 (worklog §100 — the "স্লো করে কাজ করছে, late এ কাজ করছে"
     * wave) — CONFIG PREWARM. The engine used to fetch config/turn +
     * config/quality (each with a 5 s cold-cache ceiling) at the very
     * moment a share/watch starts — the helper's "Watch screen" tap could
     * stall up to 5 s BEFORE its "watch" signal, and the recipient's offer
     * another 5 s after that, on every cold session. This listener sees a
     * REQUESTED/ACTIVE session the moment it exists — seconds or minutes
     * before anyone taps anything — so both fetches run there, once per
     * session id, best-effort. By the time the engine calls
     * ConfigRepo.fetchTurnServers()/fetchQuality() they hit the warm
     * 10-min/60-s caches and return instantly. Both fetches swallow their
     * own failures (documented ConfigRepo contract) — a config hiccup
     * still never blocks a session.
     */
    private fun prewarmSessionConfig(open: List<SessionView>) {
        val fresh = open.asSequence()
            .filter { it.status == "REQUESTED" || it.status == "ACTIVE" }
            .map { it.id }
            .filter { it !in prewarmedIds }
            .toList()
        if (fresh.isEmpty()) return
        prewarmedIds += fresh
        viewModelScope.launch {
            try {
                ConfigRepo.fetchTurnServers()
                ConfigRepo.fetchQuality()
            } catch (_: Exception) {
                // best-effort only; the engine re-fetches on its own anyway
            }
        }
    }

    /**
     * A session id that was in the open set and no longer is has just
     * finished — one-shot [getSession] keeps its final state for the
     * "just ended" list (SessionRepo's documented pattern).
     */
    private fun trackJustClosed(open: List<SessionView>) {
        val openIds = open.map { it.id }.toSet()
        val justClosed = seenOpenIds - openIds
        seenOpenIds = openIds
        justClosed.forEach { id ->
            if (_ui.value.finished.any { it.id == id }) return@forEach
            viewModelScope.launch {
                try {
                    val final = getSession(id) ?: return@launch
                    _ui.update { s ->
                        s.copy(
                            finished = (listOf(final) + s.finished.filter { it.id != id })
                                .sortedByDescending { it.sessionEndsAtMillis }
                                .take(FINISHED_KEEP)
                        )
                    }
                } catch (_: Exception) {
                    // one-shot best effort; the row simply stays absent
                }
            }
        }
    }

    /**
     * One presence watcher per LIVE link (the linked phone = the
     * recipient device — readable by both sides under the rules). Past
     * (REVOKED/EXPIRED/dead-guest) links are NOT watched: the rules would
     * refuse the read, and the honest label is "presence unavailable".
     */
    private var wantedPresenceIds: Set<String> = emptySet()

    private fun reconcilePresence(rels: List<RelationshipView>, myUid: String) {
        val live = rels.filter {
            it.status == "ACTIVE" && it.guestLive
        }.distinctBy { it.id }
        val wanted = live.map { it.id }.toSet()
        wantedPresenceIds = wanted

        // stop watchers for links that went away / died
        stopPresence.keys.filter { it !in wanted }.forEach { key ->
            stopPresence.remove(key)?.invoke()
            _ui.update { s ->
                if (s.presence.containsKey(key)) s.copy(presence = s.presence - key) else s
            }
        }
        // start watchers for new links
        live.forEach { rel ->
            if (rel.id in stopPresence) return@forEach
            val isHelper = rel.helperUid == myUid
            val targetUid = if (isHelper) rel.recipientUid else rel.helperUid
            if (targetUid.isBlank()) return@forEach

            if (isHelper && rel.recipientDeviceId.isNotBlank()) {
                val stop = watchDevicePresence(
                    targetUid,
                    rel.recipientDeviceId,
                    onChange = { p ->
                        _ui.update { s -> s.copy(presence = s.presence + (rel.id to p)) }
                    },
                    onError = { _ ->
                        _ui.update { s ->
                            if (s.presence.containsKey(rel.id)) s
                            else s.copy(presence = s.presence + (rel.id to null))
                        }
                    },
                )
                stopPresence[rel.id] = stop
            } else if (!isHelper) {
                stopPresence[rel.id] = {}
                viewModelScope.launch {
                    val devId = counterpartDeviceId(targetUid)
                    if (rel.id !in wantedPresenceIds) return@launch
                    if (devId.isNullOrBlank()) {
                        stopPresence.remove(rel.id)
                        _ui.update { s -> s.copy(presence = s.presence + (rel.id to null)) }
                        return@launch
                    }
                    val stop = watchDevicePresence(
                        targetUid,
                        devId,
                        onChange = { p ->
                            _ui.update { s -> s.copy(presence = s.presence + (rel.id to p)) }
                        },
                        onError = { _ ->
                            _ui.update { s ->
                                if (s.presence.containsKey(rel.id)) s
                                else s.copy(presence = s.presence + (rel.id to null))
                            }
                        },
                    )
                    if (rel.id in wantedPresenceIds) {
                        stopPresence[rel.id] = stop
                    } else {
                        stop()
                    }
                }
            }
        }
    }

    private fun stopAll() {
        stopSessions?.invoke()
        stopSessions = null
        stopRels?.invoke()
        stopRels = null
        stopIncomingRings?.invoke()
        stopIncomingRings = null
        stopOutgoingRings?.invoke()
        stopOutgoingRings = null
        stopPresence.values.forEach { it() }
        stopPresence.clear()
        seenOpenIds = emptySet()
        startedRingIds.clear()
        prevIncomingRingIds = emptySet()
        prewarmedIds.clear()
        sessionsFailed = false
        relsFailed = false
        prevSessions.clear()
        prevRels.clear()
        warnedGuestExpiry.clear()
    }

    override fun onCleared() {
        stopAll()
        super.onCleared()
    }

    // ── Consent-flow actions (W2's dry-run gate) ─────────────────────────

    /** Recipient allows an ask. Throws the localized SessionException on failure. */
    suspend fun allow(sessionId: String) {
        val uid = user?.uid ?: throw IllegalStateException("not signed in")
        grantSession(sessionId, uid)
    }

    /** Recipient refuses an ask. */
    suspend fun deny(sessionId: String) {
        val uid = user?.uid ?: throw IllegalStateException("not signed in")
        denySession(sessionId, uid)
    }

    /** Helper takes back their own unanswered ask (REQUESTED → CANCELLED). */
    suspend fun cancelAsk(sessionId: String) {
        val uid = user?.uid ?: throw IllegalStateException("not signed in")
        cancelSession(sessionId, uid)
    }

    /** Either side ends the live session. */
    suspend fun end(sessionId: String) {
        val uid = user?.uid ?: throw IllegalStateException("not signed in")
        endSession(sessionId, uid)
    }

    /** Lazy expiry of a stale ask (the UI fires this once, best effort). */
    fun expireIfStale(session: SessionView) {
        viewModelScope.launch {
            try {
                expireSession(session.id)
            } catch (_: Exception) {
                // best effort — the server sweep also owns this transition
            }
        }
    }

    /** Helper asks a linked member for a session. Returns the REQUESTED view. */
    suspend fun ask(rel: RelationshipView): SessionView {
        val u = user ?: throw IllegalStateException("not signed in")
        return requestSession(u, rel, UserIdentity.myPublicName(appCtx, u))
    }

    /** Either side revokes the link (also kills open sessions). */
    suspend fun revoke(relId: String) {
        val uid = user?.uid ?: throw IllegalStateException("not signed in")
        revokeRelationship(relId, uid)
    }

    /** Removes ANY linked device (family or guest), ending open sessions first. */
    suspend fun removeDevice(relId: String) {
        val uid = user?.uid ?: throw IllegalStateException("not signed in")
        removeRelationship(relId, uid)
    }

    /** Removes a guest link entirely (delegates to unified removal). */
    suspend fun removeGuest(relId: String) {
        removeGuestRelationship(relId)
    }

    /** Triggers a loud emergency Find My Device ring on the connected family phone. */
    suspend fun ringDevice(rel: RelationshipView, counterpartDisplayName: String): Result<RingAlertView> {
        val u = user ?: return Result.failure(IllegalStateException("not signed in"))
        val now = System.currentTimeMillis()
        val last = _ui.value.lastRingSentByRel[rel.id] ?: 0L
        val cooldown = ringCooldownRemainingMillis(last, now)
        if (cooldown > 0L) {
            return Result.failure(
                com.family.remote.support.RingAlertException(
                    "Please wait a moment before ringing again.",
                    "cooldown",
                )
            )
        }
        val result = triggerRingAlert(
            sender = u,
            rel = rel,
            senderPublicName = UserIdentity.myPublicName(appCtx, u),
        )
        if (result.isSuccess) {
            _ui.update { s ->
                s.copy(lastRingSentByRel = s.lastRingSentByRel + (rel.id to now))
            }
            NotificationsLog.recordAt(
                appCtx,
                "ring_sent",
                now,
                counterpartDisplayName.ifBlank { null },
                rel.id,
            )
        }
        return result
    }

    /** Stops an active ring alert (from either target phone or sender phone). */
    suspend fun stopRing(alertId: String, stopLocalPlayback: Boolean = false): Result<Unit> {
        val uid = user?.uid ?: return Result.failure(IllegalStateException("not signed in"))
        if (stopLocalPlayback) {
            FindMyDeviceService.stopRinging(appCtx, alertId = alertId, notifyServer = false)
        }
        val res = stopRingAlert(alertId, uid)
        if (res.isSuccess) {
            NotificationsLog.recordAt(
                appCtx,
                "ring_stopped",
                System.currentTimeMillis(),
                null,
                null,
            )
        }
        return res
    }

    private companion object {
        /** The "just ended" list stays short — recent truth, not history. */
        const val FINISHED_KEEP = 6
    }
}
