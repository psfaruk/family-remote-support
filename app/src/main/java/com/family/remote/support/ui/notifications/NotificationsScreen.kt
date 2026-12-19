package com.family.remote.support.ui.notifications

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.family.remote.support.NotifCategory
import com.family.remote.support.NotifEvent
import com.family.remote.support.NotificationsLog
import com.family.remote.support.R
import com.family.remote.support.notifCategoryOf
import com.family.remote.support.notifRouteFor
import com.family.remote.support.notifUnreadCount
import com.family.remote.support.ui.LocalBrandColors
import com.family.remote.support.ui.components.AppIcons
import com.family.remote.support.ui.components.Fmt
import com.family.remote.support.ui.components.PastelCircleIcon
import com.family.remote.support.ui.components.WhiteCard
import com.family.remote.support.ui.components.appLocale
import com.family.remote.support.ui.components.notifEventLabel
import com.family.remote.support.ui.components.relTime

private enum class NotifTab { ALL, IMPORTANT, SYSTEM }

/**
 * ui/notifications/NotificationsScreen.kt — Reference Image 7 Notifications center.
 * Renders 3 pill tabs (All / Important / System), a clean white feed card with
 * colored category circle icons, descriptions, timestamps, red unread dots, and
 * the "You're all caught up!" footer illustration.
 * Clear-all action lives in the top header Trash button inside RootShell.
 */
@Composable
fun NotificationsScreen(
    onOpenRoute: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val brand = LocalBrandColors.current
    val events by NotificationsLog.events.collectAsState()
    var tab by remember { mutableStateOf(NotifTab.ALL) }

    val filtered = remember(events, tab) {
        when (tab) {
            NotifTab.ALL -> events
            NotifTab.IMPORTANT -> events.filter { ev ->
                ev.readAt == null ||
                    notifCategoryOf(ev.type) == NotifCategory.SECURITY ||
                    notifCategoryOf(ev.type) == NotifCategory.CONNECTION
            }
            NotifTab.SYSTEM -> events.filter { ev ->
                val cat = notifCategoryOf(ev.type)
                cat == NotifCategory.LOCATION || cat == null
            }
        }
    }
    val unread = events.notifUnreadCount()

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // ── 3 Pill Tabs ──────────────────────────────────────────────────
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            FilterPillTab(
                label = stringResource(R.string.notif_tab_all, events.size),
                selected = tab == NotifTab.ALL,
                onClick = { tab = NotifTab.ALL },
                modifier = Modifier
                    .weight(1f)
                    .testTag("notif_filter_all"),
            )
            FilterPillTab(
                label = stringResource(R.string.notif_tab_important),
                selected = tab == NotifTab.IMPORTANT,
                onClick = { tab = NotifTab.IMPORTANT },
                modifier = Modifier
                    .weight(1f)
                    .testTag("notif_filter_unread"),
            )
            FilterPillTab(
                label = stringResource(R.string.notif_tab_system),
                selected = tab == NotifTab.SYSTEM,
                onClick = { tab = NotifTab.SYSTEM },
                modifier = Modifier
                    .weight(1f)
                    .testTag("notif_filter_location"),
            )
        }

        if (unread > 0) {
            Row(
                horizontalArrangement = Arrangement.End,
                modifier = Modifier.fillMaxWidth(),
            ) {
                TextButton(
                    onClick = { NotificationsLog.markAllRead(context) },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("notif_mark_all_button"),
                ) {
                    Text(
                        text = stringResource(R.string.notif_action_mark_all),
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }

        // ── Feed Card ────────────────────────────────────────────────────
        if (filtered.isNotEmpty()) {
            WhiteCard(shape = RoundedCornerShape(22.dp)) {
                filtered.forEachIndexed { idx, event ->
                    if (idx > 0) HorizontalDivider(color = brand.cardBorder)
                    NotificationFeedRow(
                        event = event,
                        onTap = {
                            NotificationsLog.markRead(context, event.id)
                            onOpenRoute(notifRouteFor(event.type, event.arg2))
                        },
                    )
                }
            }
        }

        // ── Caught-up illustration footer (Reference Image 7) ────────────
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = if (filtered.isEmpty()) 28.dp else 10.dp, bottom = 14.dp),
        ) {
            Image(
                painter = painterResource(R.drawable.img_notif_caught_up),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .size(width = 160.dp, height = 104.dp)
                    .clip(RoundedCornerShape(16.dp)),
            )
            Text(
                text = stringResource(R.string.notif_caught_up),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (filtered.isEmpty()) {
                Text(
                    text = stringResource(R.string.notif_empty_filter_body),
                    style = MaterialTheme.typography.bodySmall,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 24.dp),
                )
            }
        }
        Spacer(Modifier.height(4.dp))
    }
}

@Composable
private fun FilterPillTab(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val brand = LocalBrandColors.current
    Surface(
        shape = CircleShape,
        color = if (selected) MaterialTheme.colorScheme.primary else brand.blueBg,
        border = if (selected) null else BorderStroke(1.dp, brand.cardBorder),
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(CircleShape)
            .clickable(role = Role.Tab, onClick = onClick),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = if (selected) brand.onHeader else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun NotificationFeedRow(
    event: NotifEvent,
    onTap: () -> Unit,
) {
    val brand = LocalBrandColors.current
    val locale = appLocale()
    val now = remember(event.id) { System.currentTimeMillis() }
    val isUnread = event.readAt == null

    val readState = stringResource(
        if (isUnread) R.string.cd_notif_unread else R.string.cd_notif_read
    )
    val openLabel = stringResource(R.string.cd_notif_open)

    val (icon, bgColor, fgColor, subtitleRes) = notifVisualMeta(event.type, brand)

    val timeLabel = if (now - event.at < 24L * 60 * 60 * 1000) {
        Fmt.clockTime(event.at, locale)
    } else {
        relTime(event.at, now)
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 66.dp)
            .semantics { stateDescription = readState }
            .clickable(
                role = Role.Button,
                onClickLabel = openLabel,
                onClick = onTap,
            )
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        PastelCircleIcon(
            icon = icon,
            bgColor = bgColor,
            iconTint = fgColor,
            size = 42.dp,
            iconSize = 21.dp,
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = notifEventLabel(event),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = if (isUnread) FontWeight.Bold else FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = stringResource(subtitleRes),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = timeLabel,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (isUnread) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .background(brand.unreadDot, CircleShape),
                )
            }
        }
    }
}

private data class NotifVisual(
    val icon: ImageVector,
    val bg: Color,
    val fg: Color,
    val subtitleRes: Int,
)

private fun notifVisualMeta(
    type: String,
    brand: com.family.remote.support.ui.BrandPalette,
): NotifVisual = when (type) {
    "sharing_started", "sharing_stopped", "place_alert" ->
        NotifVisual(Icons.Filled.LocationOn, brand.blueBg, brand.blueFg, R.string.notif_desc_location)
    "sharing_perm_lost" ->
        NotifVisual(Icons.Filled.Warning, brand.amberBg, brand.amberFg, R.string.notif_desc_security)
    "session_asked", "session_started", "session_ended" ->
        NotifVisual(AppIcons.Headset, brand.purpleBg, brand.purpleFg, R.string.notif_desc_assist)
    "pairing_invited", "pairing_approved", "presence_online" ->
        NotifVisual(Icons.Filled.CheckCircle, brand.greenBg, brand.greenFg, R.string.notif_desc_connection)
    "session_denied", "session_cancelled",
    "family_revoked", "guest_removed", "rel_revoked",
    "guest_expiring_soon", "guest_expired", "presence_offline" ->
        NotifVisual(Icons.Filled.Warning, brand.amberBg, brand.amberFg, R.string.notif_desc_security)
    "ring_sent", "ring_received", "ring_stopped" ->
        NotifVisual(AppIcons.BellRing, brand.amberBg, brand.unreadDot, R.string.notif_desc_security)
    else ->
        NotifVisual(Icons.Filled.Info, brand.blueBg, brand.blueFg, R.string.notif_desc_system)
}
