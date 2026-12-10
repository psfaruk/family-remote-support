package com.family.remote.support.ui.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.family.remote.support.Nicknames
import com.family.remote.support.PresenceView
import com.family.remote.support.R
import com.family.remote.support.REL_KIND_GUEST
import com.family.remote.support.RelationshipView
import com.family.remote.support.ScreenShareEngine
import com.family.remote.support.ServerClock
import com.family.remote.support.SessionException
import com.family.remote.support.SessionView
import com.family.remote.support.ShareState
import com.family.remote.support.describeFirestoreError
import com.family.remote.support.localizedMessage
import com.family.remote.support.readPermChecklist
import com.family.remote.support.ui.LocalWarningColor
import com.family.remote.support.ui.components.AppListTile
import com.family.remote.support.ui.components.BigButton
import com.family.remote.support.ui.components.CountdownChip
import com.family.remote.support.ui.components.EmptyState
import com.family.remote.support.ui.components.ErrorPanel
import com.family.remote.support.ui.components.Fmt
import com.family.remote.support.ui.components.KindChip
import com.family.remote.support.ui.components.LoadingSkeleton
import com.family.remote.support.ui.components.PremiumPageHeader
import com.family.remote.support.ui.components.SectionCard
import com.family.remote.support.ui.components.StatusBadge
import com.family.remote.support.ui.components.TextActionButton
import com.family.remote.support.ui.components.WideOutlinedButton
import com.family.remote.support.ui.components.appLocale
import com.family.remote.support.ui.components.presenceMeta
import com.family.remote.support.ui.components.relTime
import com.family.remote.support.ui.components.tickingNow
import com.family.remote.support.ui.components.timeGreetingRes
import com.family.remote.support.ui.nav.AppRoutes
import com.google.firebase.auth.FirebaseUser
import java.util.Calendar
import kotlinx.coroutines.launch

@Composable
fun HomeTab(
    user: FirebaseUser,
    vm: HomeViewModel,
    onOpenRoute: (String) -> Unit,
) {
    val ui by vm.ui.collectAsState()
    val context = LocalContext.current

    var perms by remember { mutableStateOf(readPermChecklist(context)) }
    var wizardOpen by rememberSaveable { mutableStateOf(false) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                perms = readPermChecklist(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val incomingAsk = ui.sessions.firstOrNull {
        it.status == "REQUESTED" && it.recipientUid == user.uid
    }
    val outgoingAsk = ui.sessions.firstOrNull {
        it.status == "REQUESTED" && it.helperUid == user.uid
    }
    val active = ui.sessions.firstOrNull { it.status == "ACTIVE" }

    val engineState by ScreenShareEngine.state.collectAsState()
    val sharingNow = engineState !in setOf(ShareState.IDLE, ShareState.ENDED)

    when {
        ui.loading && ui.rels.isEmpty() && ui.sessions.isEmpty() ->
            LoadingSkeleton(rows = 4, modifier = Modifier.fillMaxSize())
        ui.error != null && ui.rels.isEmpty() && ui.sessions.isEmpty() ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
            ) {
                ErrorPanel(
                    message = describeFirestoreError(context, ui.error!!),
                    onRetry = vm::retry,
                )
            }
        else -> Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val hour = remember { Calendar.getInstance().get(Calendar.HOUR_OF_DAY) }
            val who = user.displayName?.takeIf { it.isNotBlank() }
                ?: user.email ?: stringResource(R.string.home_not_signed_in)
            PremiumPageHeader(
                title = stringResource(R.string.home_greeting, stringResource(timeGreetingRes(hour)), who),
                subtitle = stringResource(R.string.home_signed_in_as, user.email ?: ""),
                icon = Icons.Filled.Home,
            )

            ui.error?.let {
                ErrorPanel(
                    message = describeFirestoreError(context, it),
                    onRetry = vm::retry,
                )
            }

            if (incomingAsk != null) ConsentCard(incomingAsk, vm, onOpenRoute)

            if (active != null) {
                LiveHintCard(active, user.uid, vm, onOpenRoute)
                if (active.recipientUid == user.uid) {
                    if (sharingNow) {
                        RecipientShareCard(session = active, user = user)
                    } else {
                        SessionFlowLauncher(
                            onOpen = { onOpenRoute(AppRoutes.sessionFlow(active.id)) },
                        )
                    }
                }
            } else if (outgoingAsk != null) {
                AwaitingCard(outgoingAsk, vm)
            }

            if (!perms.allDone) {
                SetupIncompleteBanner(
                    doneCount = perms.doneCount,
                    onClick = { wizardOpen = true },
                )
            }

            if (ui.rels.isEmpty()) {
                FirstFamilyCard(onOpenRoute = onOpenRoute)
            }

            ActivityCard(user.uid, ui, onOpenRoute)
        }
    }

    if (wizardOpen) {
        com.family.remote.support.PermissionWizard(
            visible = true,
            onDismiss = { wizardOpen = false },
        )
    }
}

@Composable
private fun SetupIncompleteBanner(
    doneCount: Int,
    onClick: () -> Unit,
) {
    val warning = LocalWarningColor.current
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = warning.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, warning.copy(alpha = 0.45f)),
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable(role = Role.Button, onClick = onClick)
            .testTag("home_setup_banner"),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .background(warning.copy(alpha = 0.18f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.Warning,
                    contentDescription = stringResource(R.string.sg_setup),
                    tint = warning,
                    modifier = Modifier.size(18.dp),
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = stringResource(R.string.home_setup_pending, doneCount),
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(
                    text = stringResource(R.string.home_setup_pending_sub),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun ConsentCard(session: SessionView, vm: HomeViewModel, onOpenRoute: (String) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val locale = appLocale()
    val now = tickingNow()
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    val helperName =
        Nicknames.displayName(context, session.relId, session.helperEmail, session.helperEmail)
    val left = session.respondDeadlineMillis - now

    if (left < -2_000L) {
        LaunchedEffect(session.id) { vm.expireIfStale(session) }
    }

    fun act(block: suspend () -> Unit) {
        scope.launch {
            busy = true
            error = null
            try {
                block()
            } catch (e: SessionException) {
                error = e.localizedMessage(context)
            } catch (e: Exception) {
                error = describeFirestoreError(context, e)
            } finally {
                busy = false
            }
        }
    }

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.primaryContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = stringResource(R.string.cons_body, helperName),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                    Text(
                        text = if (session.recipientDeviceModel.isNotBlank()) {
                            stringResource(R.string.cons_from_device, session.helperEmail, session.recipientDeviceModel)
                        } else {
                            session.helperEmail
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                    )
                }
                CountdownChip(
                    timeText = Fmt.mmss(left, locale),
                    label = stringResource(R.string.cd_expires),
                    remainingMillis = left,
                )
            }
            Text(
                text = stringResource(R.string.cons_advice),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.9f),
            )
            if (session.kind == REL_KIND_GUEST) {
                Text(
                    text = stringResource(R.string.cons_guest_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.9f),
                )
            }
            if (error != null) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = error!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                BigButton(
                    text = stringResource(R.string.sf_consent_open),
                    onClick = {
                        onOpenRoute(AppRoutes.sessionFlow(session.id))
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("home_consent_allow_button"),
                )
                WideOutlinedButton(
                    text = stringResource(R.string.btn_deny),
                    onClick = { act { vm.deny(session.id) } },
                    enabled = !busy,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("home_consent_deny_button"),
                )
            }
        }
    }
}

@Composable
private fun LiveHintCard(
    session: SessionView,
    myUid: String,
    vm: HomeViewModel,
    onOpenRoute: (String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val locale = appLocale()
    val now = tickingNow()
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    val isHelper = session.helperUid == myUid
    val counterpartEmail = if (isHelper) session.recipientEmail else session.helperEmail
    val counterpartName =
        Nicknames.displayName(context, session.relId, counterpartEmail, counterpartEmail)
    val left = session.sessionEndsAtMillis - now

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.primaryContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .background(MaterialTheme.colorScheme.tertiary, CircleShape),
                )
                Text(
                    text = if (isHelper) {
                        stringResource(R.string.lh_live_title)
                    } else {
                        stringResource(R.string.feed_active_mine, counterpartName)
                    },
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = stringResource(
                        R.string.lh_ends_at,
                        Fmt.clockTime(session.sessionEndsAtMillis, locale),
                        Fmt.mmss(left, locale),
                    ),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                )
            }
            Text(
                text = if (isHelper) {
                    stringResource(R.string.lh_helper_note, counterpartName, session.recipientDeviceModel)
                } else {
                    stringResource(R.string.lh_recipient_note)
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
            )
            if (error != null) {
                Text(
                    text = error!!,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (isHelper) {
                    BigButton(
                        text = stringResource(R.string.btn_return_session),
                        onClick = { onOpenRoute(AppRoutes.homeSession(session.id)) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("home_return_session_button"),
                    )
                }
                WideOutlinedButton(
                    text = stringResource(R.string.btn_end_session),
                    danger = true,
                    onClick = {
                        if (busy) return@WideOutlinedButton
                        scope.launch {
                            busy = true
                            error = null
                            try {
                                vm.end(session.id)
                            } catch (e: SessionException) {
                                error = e.localizedMessage(context)
                            } catch (e: Exception) {
                                error = describeFirestoreError(context, e)
                            } finally {
                                busy = false
                            }
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("home_end_session_button"),
                )
            }
        }
    }
}

@Composable
private fun AwaitingCard(session: SessionView, vm: HomeViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val locale = appLocale()
    val now = tickingNow()
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    val recipientEmail = session.recipientEmail
    val name = Nicknames.displayName(context, session.relId, recipientEmail, recipientEmail)
    val left = session.respondDeadlineMillis - now
    if (left < -2_000L) {
        LaunchedEffect(session.id) { vm.expireIfStale(session) }
    }

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = LocalWarningColor.current.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, LocalWarningColor.current.copy(alpha = 0.4f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(R.string.aw_title, name, Fmt.mmss(left, locale)),
                style = MaterialTheme.typography.titleSmall,
            )
            Text(
                text = stringResource(
                    R.string.aw_meta,
                    stringResource(R.string.aw_sent_at, Fmt.clockTime(session.requestedAtMillis, locale)),
                    stringResource(R.string.aw_note),
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (error != null) {
                Text(
                    text = error!!,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            TextActionButton(
                text = stringResource(R.string.btn_cancel_request),
                error = true,
                onClick = {
                    if (busy) return@TextActionButton
                    scope.launch {
                        busy = true
                        error = null
                        try {
                            vm.cancelAsk(session.id)
                        } catch (e: SessionException) {
                            error = e.localizedMessage(context)
                        } catch (e: Exception) {
                            error = describeFirestoreError(context, e)
                        } finally {
                            busy = false
                        }
                    }
                },
                modifier = Modifier.testTag("home_cancel_request_button"),
            )
        }
    }
}

@Composable
internal fun RelRow(
    myUid: String,
    rel: RelationshipView,
    presence: PresenceView?,
    onOpenRoute: (String) -> Unit,
    dimmed: Boolean = false,
) {
    val context = LocalContext.current
    val now = if (rel.kind == REL_KIND_GUEST) {
        tickingNow(30_000L)
    } else {
        remember { ServerClock.now() }
    }
    val counterpart = if (rel.helperUid == myUid) rel.recipientEmail else rel.helperEmail
    val name = Nicknames.displayName(context, rel.id, counterpart, counterpart)
    val roleLabel = stringResource(
        if (rel.helperUid == myUid) R.string.rel_you_help else R.string.rel_helps_you
    )
    val presenceLabel = presenceMeta(presence, now).second
    AppListTile(
        avatarText = name,
        title = name,
        subtitle = "$roleLabel · $presenceLabel",
        onClick = { onOpenRoute(AppRoutes.familyDetail(rel.id)) },
        modifier = Modifier.testTag("rel_row_${rel.id}"),
        trailing = {
            KindChip(
                kind = rel.kind,
                guestExpiresAtMillis = rel.guestExpiresAtMillis,
                now = now,
            )
        },
    )
}

@Composable
internal fun ActivityCard(
    myUid: String,
    ui: HomeViewModel.UiState,
    onOpenRoute: (String) -> Unit,
) {
    SectionCard(
        title = stringResource(R.string.feed_title),
        icon = Icons.AutoMirrored.Filled.List,
        infoText = stringResource(R.string.feed_info),
        trailing = {
            TextActionButton(
                text = stringResource(R.string.home_see_all),
                onClick = { onOpenRoute(AppRoutes.HOME_SESSIONS) },
                modifier = Modifier.testTag("home_see_all_sessions_button"),
            )
        },
    ) {
        if (ui.sessions.isEmpty() && ui.finished.isEmpty()) {
            EmptyState(
                icon = Icons.AutoMirrored.Filled.List,
                title = stringResource(R.string.feed_empty_title),
                body = stringResource(R.string.feed_empty_hint),
            )
        } else {
            Column {
                ui.sessions.forEach { session ->
                    OpenSessionRow(myUid, session, onOpenRoute)
                }
                if (ui.finished.isNotEmpty()) {
                    Text(
                        text = stringResource(R.string.feed_last_title),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 8.dp, bottom = 4.dp),
                    )
                    ui.finished.take(3).forEach { session ->
                        FinishedSessionRow(myUid, session, onOpenRoute)
                    }
                }
            }
        }
    }
}

@Composable
internal fun OpenSessionRow(
    myUid: String,
    session: SessionView,
    onOpenRoute: (String) -> Unit,
) {
    val context = LocalContext.current
    val locale = appLocale()
    val counterpartEmail =
        if (session.helperUid == myUid) session.recipientEmail else session.helperEmail
    val name = Nicknames.displayName(context, session.relId, counterpartEmail, counterpartEmail)
    val isHelper = session.helperUid == myUid
    val now = if (session.status == "REQUESTED") tickingNow() else remember { ServerClock.now() }

    val title = when {
        session.status == "ACTIVE" && isHelper ->
            stringResource(R.string.feed_active_theirs, name)
        session.status == "ACTIVE" ->
            stringResource(R.string.feed_active_mine, name)
        !isHelper -> stringResource(R.string.feed_req_received, name)
        else -> stringResource(R.string.feed_req_sent, name)
    }
    val subtitle = when {
        session.status == "ACTIVE" ->
            stringResource(
                R.string.feed_ends,
                stringResource(R.string.sess_ends_at),
                Fmt.clockTime(session.sessionEndsAtMillis, locale),
            )
        !isHelper -> stringResource(
            R.string.feed_need_decision,
            Fmt.mmss(session.respondDeadlineMillis - now, locale),
        )
        else -> stringResource(
            R.string.feed_awaiting,
            Fmt.mmss(session.respondDeadlineMillis - now, locale),
        )
    }
    AppListTile(
        avatarText = name,
        title = title,
        subtitle = subtitle,
        onClick = { onOpenRoute(AppRoutes.homeSession(session.id)) },
        trailing = { StatusBadge(session.status) },
    )
}

@Composable
internal fun FinishedSessionRow(
    myUid: String,
    session: SessionView,
    onOpenRoute: (String) -> Unit,
) {
    val context = LocalContext.current
    val locale = appLocale()
    val counterpartEmail =
        if (session.helperUid == myUid) session.recipientEmail else session.helperEmail
    val name = Nicknames.displayName(context, session.relId, counterpartEmail, counterpartEmail)
    val isHelper = session.helperUid == myUid
    val now = remember { ServerClock.now() }
    val resolvedAt =
        if (session.sessionEndsAtMillis > 0) session.sessionEndsAtMillis
        else session.respondDeadlineMillis

    val enderSuffix = when (session.endedBy) {
        "timeout" -> stringResource(R.string.ended_auto)
        session.helperUid -> stringResource(R.string.ended_by_helper)
        session.recipientUid -> stringResource(R.string.ended_by_recipient)
        else -> ""
    }
    AppListTile(
        avatarText = name,
        title = stringResource(
            R.string.feed_last_sub,
            name,
            stringResource(if (isHelper) R.string.sess_you else R.string.sess_this_phone),
        ),
        subtitle = stringResource(
            R.string.feed_last_meta,
            Fmt.clockTime(resolvedAt, locale),
            relTime(resolvedAt, now),
            enderSuffix,
        ),
        onClick = { onOpenRoute(AppRoutes.homeSession(session.id)) },
        trailing = { StatusBadge(session.status) },
    )
}

@Composable
private fun FirstFamilyCard(onOpenRoute: (String) -> Unit) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.primaryContainer,
        border = BorderStroke(
            1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(R.string.home_first_title),
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                text = stringResource(R.string.home_first_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            BigButton(
                text = stringResource(R.string.home_first_cta),
                onClick = { onOpenRoute(AppRoutes.ADD) },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("home_first_family_cta"),
            )
        }
    }
}
