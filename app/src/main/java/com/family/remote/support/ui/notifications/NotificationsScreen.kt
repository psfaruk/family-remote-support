package com.family.remote.support.ui.notifications

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.family.remote.support.NotifCategory
import com.family.remote.support.NotifEvent
import com.family.remote.support.NotifFilter
import com.family.remote.support.NotificationsLog
import com.family.remote.support.R
import com.family.remote.support.applyNotifFilter
import com.family.remote.support.notifCategoryOf
import com.family.remote.support.notifRouteFor
import com.family.remote.support.notifUnreadCount
import androidx.compose.foundation.layout.FlowRow
import com.family.remote.support.ui.components.AppChip
import com.family.remote.support.ui.components.NewChip
import com.family.remote.support.ui.components.EmptyState
import com.family.remote.support.ui.components.notifEventLabel
import com.family.remote.support.ui.components.SectionCard
import com.family.remote.support.ui.components.relTime

/**
 * ui/notifications/NotificationsScreen.kt — the Notifications centre (W7).
 * Shows the local event log with All/Unread/Connection/Location/Security
 * filter chips, per-row mark-as-read, Mark-all and Clear-history actions.
 * All data comes from the local [NotificationsLog] — zero Firestore reads.
 *
 * Every decision (category mapping, filter algebra, read-state, tap routes)
 * is the unit-tested NotifCenter.kt surface — this screen only renders it.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun NotificationsScreen(
    onOpenRoute: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val events by NotificationsLog.events.collectAsState()

    var filter by remember { mutableStateOf(NotifFilter.ALL) }
    var clearOpen by remember { mutableStateOf(false) }

    val filtered = events.applyNotifFilter(filter)
    val unread = events.notifUnreadCount()

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SectionCard(
            title = stringResource(R.string.notif_title),
            icon = Icons.AutoMirrored.Filled.List,
            infoText = stringResource(R.string.notif_hint),
        ) {
            // v0.58 (audit 5.24): the filters WRAP onto multiple lines —
            // nothing hides behind a horizontal scroll, and every chip is
            // the >=48 dp AppChip, not a stock ~32 dp FilterChip.
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                AppChip(
                    selected = filter == NotifFilter.ALL,
                    onClick = { filter = NotifFilter.ALL },
                    label = stringResource(R.string.notif_filter_all),
                    modifier = Modifier.testTag("notif_filter_all"),
                )
                AppChip(
                    selected = filter == NotifFilter.UNREAD,
                    onClick = { filter = NotifFilter.UNREAD },
                    label = stringResource(R.string.notif_filter_unread, unread),
                    modifier = Modifier.testTag("notif_filter_unread"),
                )
                AppChip(
                    selected = filter == NotifFilter.CONNECTION,
                    onClick = { filter = NotifFilter.CONNECTION },
                    label = stringResource(R.string.notif_filter_connection),
                    modifier = Modifier.testTag("notif_filter_connection"),
                )
                AppChip(
                    selected = filter == NotifFilter.LOCATION,
                    onClick = { filter = NotifFilter.LOCATION },
                    label = stringResource(R.string.notif_filter_location),
                    modifier = Modifier.testTag("notif_filter_location"),
                )
                AppChip(
                    selected = filter == NotifFilter.SECURITY,
                    onClick = { filter = NotifFilter.SECURITY },
                    label = stringResource(R.string.notif_filter_security),
                    modifier = Modifier.testTag("notif_filter_security"),
                )
            }

            if (filtered.isEmpty()) {
                EmptyState(
                    icon = Icons.Filled.CheckCircle,
                    title = stringResource(R.string.notif_empty_filter_title),
                    body = stringResource(R.string.notif_empty_filter_body),
                )
            } else {
                filtered.forEach { event ->
                    NotificationRow(
                        event = event,
                        onMarkRead = { NotificationsLog.markRead(context, event.id) },
                        onTap = {
                            NotificationsLog.markRead(context, event.id)
                            onOpenRoute(notifRouteFor(event.type, event.arg2))
                        },
                    )
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (unread > 0) {
                    TextButton(
                        onClick = { NotificationsLog.markAllRead(context) },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("notif_mark_all_button"),
                    ) {
                        Text(stringResource(R.string.notif_action_mark_all))
                    }
                }
                if (events.isNotEmpty()) {
                    TextButton(
                        onClick = { clearOpen = true },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("notif_clear_button"),
                    ) {
                        Text(stringResource(R.string.notif_action_clear))
                    }
                }
            }
        }
    }

    if (clearOpen) {
        AlertDialog(
            onDismissRequest = { clearOpen = false },
            title = { Text(stringResource(R.string.notif_clear_title)) },
            text = { Text(stringResource(R.string.notif_clear_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        NotificationsLog.clearHistory(context)
                        clearOpen = false
                    },
                ) {
                    Text(stringResource(R.string.notif_clear_yes))
                }
            },
            dismissButton = {
                TextButton(onClick = { clearOpen = false }) {
                    Text(stringResource(R.string.notif_clear_cancel))
                }
            },
        )
    }
}

/** One notification event row. */
@Composable
private fun NotificationRow(
    event: NotifEvent,
    onMarkRead: () -> Unit,
    onTap: () -> Unit,
) {
    val now = remember(event.id) { System.currentTimeMillis() }
    val category = notifCategoryOf(event.type)
    val isUnread = event.readAt == null
    // v0.59 (usability audit §6) — TalkBack gets a real button role, the
    // action name, and the read/unread STATE (the dot alone was color-
    // only; the "New" chip carried the text but read rows said nothing).
    val readState = stringResource(
        if (isUnread) R.string.cd_notif_unread else R.string.cd_notif_read
    )
    val openLabel = stringResource(R.string.cd_notif_open)

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .padding(vertical = 4.dp)
            .semantics { stateDescription = readState }
            .clickable(
                role = Role.Button,
                onClickLabel = openLabel,
                onClick = onTap,
            ),
    ) {
        if (isUnread) {
            // Status is never color alone: the dot AND the localized
            // "New" text chip (audit 5.23).
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .background(MaterialTheme.colorScheme.primary, CircleShape),
            )
            NewChip()
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = notifEventLabel(event),
                style = MaterialTheme.typography.titleSmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = relTime(event.at, now),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (category != null) {
                    CategoryChip(category)
                }
            }
        }
        if (isUnread) {
            TextButton(
                onClick = onMarkRead,
                contentPadding = PaddingValues(
                    horizontal = 8.dp, vertical = 4.dp,
                ),
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text(stringResource(R.string.notif_mark))
            }
        }
    }
}

/** A small tonal chip carrying the category's localized label. */
@Composable
private fun CategoryChip(category: NotifCategory) {
    val label = when (category) {
        NotifCategory.CONNECTION -> stringResource(R.string.notif_filter_connection)
        NotifCategory.LOCATION -> stringResource(R.string.notif_filter_location)
        NotifCategory.SECURITY -> stringResource(R.string.notif_filter_security)
    }
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}

