package com.family.remote.support.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.family.remote.support.EventBanner
import com.family.remote.support.EventBannerBus
import com.family.remote.support.NotifEvent
import com.family.remote.support.R
import kotlinx.coroutines.delay

/**
 * ui/components/EventBanner.kt — the shell's ONE in-app attention banner
 * (redesign Phase 2/3; audit §3.3 "EventBannerBus half-wired" closed).
 *
 * EventBannerBus has been offered events since v0.47.0 but nothing ever
 * collected it — the gap: while the app is foreground, a fresh event (a
 * session ended/denied, sharing stopped, a pairing completed, a guest
 * expiring…) only ever showed inside the screen that owns it. The shell
 * now renders the newest offer as ONE quiet, auto-dismissing banner whose
 * "view" tap routes exactly where the notification-center row would
 * (the bus pre-resolved the route — one mapping, one truth).
 *
 * Cost: ZERO Firestore reads (the log already recorded the event; §75
 * quota posture). Auto-dismiss 6 s; a newer offer replaces the older one
 * (banners are an attention hint, not a queue the user must drain).
 */

/** How long the banner stays up before it dismisses itself. */
private const val BANNER_AUTO_MS = 6_000L

/**
 * The shell banner host — renders at most ONE banner (the newest offer),
 * never on immersive routes (the caller decides placement).
 */
@Composable
fun EventBannerHost(
    onOpenRoute: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val banner by EventBannerBus.current.collectAsState()
    val b: EventBanner = banner ?: return

    // Auto-dismiss: the offer is a hint, not a queue. A newer offer
    // restarts the timer (LaunchedEffect keyed on the banner identity).
    LaunchedEffect(b.id, b.atMillis) {
        delay(BANNER_AUTO_MS)
        EventBannerBus.dismiss()
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.secondaryContainer,
        tonalElevation = 0.dp,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
        ) {
            Icon(
                imageVector = Icons.Filled.Notifications,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.size(20.dp),
            )
            Text(
                text = notifEventLabel(
                    NotifEvent(
                        id = b.id,
                        type = b.type,
                        at = b.atMillis,
                        arg = b.arg,
                        arg2 = null,
                        readAt = null,
                    )
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            TextButton(
                onClick = {
                    EventBannerBus.dismiss()
                    onOpenRoute(b.route)
                },
            ) {
                Text(stringResource(R.string.cmn_view))
            }
            IconButton(onClick = { EventBannerBus.dismiss() }) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = stringResource(R.string.cd_close),
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                )
            }
        }
    }
}

/**
 * The localized one-line label of an event (the notif_ev_* strings; the
 * counterpart name fills %1$s when the event carries one). An unknown
 * FUTURE type keeps its raw type string — visible, never mis-labeled.
 *
 * Shared by the notification center rows AND the shell banner (moved
 * here from NotificationsScreen so one mapping serves both — the honesty
 * rule lives in exactly one file).
 */
@Composable
fun notifEventLabel(event: NotifEvent): String {
    val who = event.arg ?: ""
    return when (event.type) {
        "session_asked" -> stringResource(R.string.notif_ev_asked, who)
        "session_started" -> stringResource(R.string.notif_ev_started, who)
        "session_ended" -> stringResource(R.string.notif_ev_ended, who)
        "session_denied" -> stringResource(R.string.notif_ev_denied, who)
        "session_cancelled" -> stringResource(R.string.notif_ev_cancelled, who)
        "sharing_started" -> stringResource(R.string.notif_ev_sharing_on)
        "sharing_stopped" -> stringResource(R.string.notif_ev_sharing_off)
        "sharing_perm_lost" -> stringResource(R.string.notif_ev_sharing_perm_lost)
        "place_alert" -> stringResource(R.string.notif_ev_place, who)
        "pairing_invited" -> stringResource(R.string.notif_ev_pairing_invited)
        "pairing_approved" -> stringResource(R.string.notif_ev_pairing_approved, who)
        "family_revoked" -> stringResource(R.string.notif_ev_family_revoked, who)
        "guest_removed" -> stringResource(R.string.notif_ev_guest_removed, who)
        "rel_revoked" -> stringResource(R.string.notif_ev_rel_revoked, who)
        "guest_expiring_soon" -> stringResource(R.string.notif_ev_guest_expiring_soon, who)
        "guest_expired" -> stringResource(R.string.notif_ev_guest_expired, who)
        "presence_online" -> stringResource(R.string.notif_ev_presence_online, who)
        "presence_offline" -> stringResource(R.string.notif_ev_presence_offline, who)
        // v0.58 (audit 5.25): an unknown FUTURE type gets the generic
        // localized label — visible, never a raw type string in the UI.
        else -> stringResource(R.string.notif_ev_unknown)
    }
}
