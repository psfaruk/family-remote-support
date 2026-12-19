package com.family.remote.support.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Phone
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.family.remote.support.EventBanner
import com.family.remote.support.EventBannerBus
import com.family.remote.support.NotifCategory
import com.family.remote.support.NotifEvent
import com.family.remote.support.R
import com.family.remote.support.notifCategoryOf
import kotlinx.coroutines.delay

/** How long the banner stays up before it dismisses itself. */
private const val BANNER_AUTO_MS = 6_000L

/**
 * The shell banner host — renders at most ONE floating banner (the newest offer)
 * with smooth enter/exit animation and non-layout-shifting overlay elevation.
 */
@Composable
fun EventBannerHost(
    onOpenRoute: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val banner by EventBannerBus.current.collectAsState()

    LaunchedEffect(banner?.id, banner?.atMillis) {
        if (banner != null) {
            delay(BANNER_AUTO_MS)
            EventBannerBus.dismiss()
        }
    }

    AnimatedVisibility(
        visible = banner != null,
        enter = slideInVertically { -it } + fadeIn(),
        exit = slideOutVertically { -it } + fadeOut(),
        modifier = modifier,
    ) {
        val b: EventBanner = banner ?: return@AnimatedVisibility
        val category = notifCategoryOf(b.type)
        val (bg, fg, icon) = when (category) {
            NotifCategory.SECURITY -> Triple(
                MaterialTheme.colorScheme.tertiaryContainer,
                MaterialTheme.colorScheme.onTertiaryContainer,
                Icons.Filled.Lock,
            )
            NotifCategory.LOCATION -> Triple(
                MaterialTheme.colorScheme.secondaryContainer,
                MaterialTheme.colorScheme.onSecondaryContainer,
                Icons.Filled.LocationOn,
            )
            NotifCategory.CONNECTION -> Triple(
                MaterialTheme.colorScheme.primaryContainer,
                MaterialTheme.colorScheme.onPrimaryContainer,
                AppIcons.Headset,
            )
            null -> Triple(
                MaterialTheme.colorScheme.secondaryContainer,
                MaterialTheme.colorScheme.onSecondaryContainer,
                Icons.Filled.Notifications,
            )
        }

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("event_banner_card"),
            shape = MaterialTheme.shapes.medium,
            color = bg,
            border = BorderStroke(1.dp, fg.copy(alpha = 0.18f)),
            shadowElevation = 6.dp,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = fg,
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
                    color = fg,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                TextButton(
                    onClick = {
                        EventBannerBus.dismiss()
                        onOpenRoute(b.route)
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("event_banner_view"),
                ) {
                    Text(stringResource(R.string.cmn_view), color = fg)
                }
                IconButton(
                    onClick = { EventBannerBus.dismiss() },
                    modifier = Modifier.testTag("event_banner_dismiss"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = stringResource(R.string.cd_close),
                        tint = fg,
                    )
                }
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
        "ring_sent" -> stringResource(R.string.notif_ev_ring_sent, who)
        "ring_received" -> stringResource(R.string.notif_ev_ring_received, who)
        "ring_stopped" -> stringResource(R.string.notif_ev_ring_stopped)
        // v0.58 (audit 5.25): an unknown FUTURE type gets the generic
        // localized label — visible, never a raw type string in the UI.
        else -> stringResource(R.string.notif_ev_unknown)
    }
}
