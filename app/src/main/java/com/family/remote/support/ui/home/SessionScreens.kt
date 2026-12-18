package com.family.remote.support.ui.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.family.remote.support.AssistSetup
import com.family.remote.support.EndedByWho
import com.family.remote.support.Nicknames
import com.family.remote.support.R
import com.family.remote.support.REL_KIND_GUEST
import com.family.remote.support.ScreenShareEngine
import com.family.remote.support.ServerClock
import com.family.remote.support.SessionException
import com.family.remote.support.SessionView
import com.family.remote.support.ShareState
import com.family.remote.support.classifyEndedBy
import com.family.remote.support.describeFirestoreError
import com.family.remote.support.getSession
import com.family.remote.support.localizedMessage
import com.family.remote.support.ui.LocalBrandColors
import com.family.remote.support.ui.components.AppIcons
import com.family.remote.support.ui.components.AppListTile
import com.family.remote.support.ui.components.BigButton
import com.family.remote.support.ui.components.ConnectionTone
import com.family.remote.support.ui.components.DetailRow
import com.family.remote.support.ui.components.EmptyState
import com.family.remote.support.ui.components.Fmt
import com.family.remote.support.ui.components.LoadingSkeleton
import com.family.remote.support.ui.components.PastelCircleIcon
import com.family.remote.support.ui.components.PermissionStatusPill
import com.family.remote.support.ui.components.PipelineNode
import com.family.remote.support.ui.components.PrimaryPillButton
import com.family.remote.support.ui.components.SecondaryPillButton
import com.family.remote.support.ui.components.StatusBadge
import com.family.remote.support.ui.components.TransparencyDisclosureCard
import com.family.remote.support.ui.components.TwoPhoneConnectionCard
import com.family.remote.support.ui.components.WhiteCard
import com.family.remote.support.ui.components.appLocale
import com.family.remote.support.ui.components.relTime
import com.family.remote.support.ui.components.tickingNow
import com.family.remote.support.ui.nav.AppRoutes
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.launch

/**
 * ui/home/SessionScreens.kt — Remote Assist hub (`SessionsScreen`) &
 * active/past session detail (`SessionDetailScreen`).
 */
@Composable
fun SessionsScreen(
    user: FirebaseUser,
    vm: HomeViewModel,
    onOpenRoute: (String) -> Unit,
    onBack: () -> Unit,
) {
    val ui by vm.ui.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val brand = LocalBrandColors.current

    var pickerOpen by remember { mutableStateOf(false) }
    var busyRelId by remember { mutableStateOf<String?>(null) }
    var askError by remember { mutableStateOf<String?>(null) }

    val activeRels = remember(ui.rels) {
        ui.rels.filter { it.status == "ACTIVE" && it.guestLive }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // ── Reference Hero Card (Image 4) ────────────────────────────────
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = brand.blueBg,
            border = BorderStroke(1.dp, brand.cardBorder),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.padding(16.dp),
            ) {
                Image(
                    painter = painterResource(R.drawable.img_remote_assist),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(190.dp)
                        .clip(RoundedCornerShape(18.dp)),
                )

                Text(
                    text = stringResource(R.string.ra_hero_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurface,
                )

                Text(
                    text = stringResource(R.string.ra_hero_sub),
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 6.dp),
                )

                PrimaryPillButton(
                    text = stringResource(R.string.ra_start_btn),
                    icon = Icons.Filled.PlayArrow,
                    onClick = {
                        askError = null
                        if (activeRels.isEmpty()) {
                            onOpenRoute(AppRoutes.ADD)
                        } else {
                            pickerOpen = true
                        }
                    },
                    modifier = Modifier.testTag("remote_assist_start_button"),
                )

                // Three trust bullets card matching Reference Image 4
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.78f),
                    border = BorderStroke(1.dp, brand.cardBorder),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                    ) {
                        AssistTrustLine(stringResource(R.string.ra_feat_secure))
                        AssistTrustLine(stringResource(R.string.ra_feat_permission))
                        AssistTrustLine(stringResource(R.string.ra_feat_control))
                    }
                }
            }
        }

        TwoPhoneConnectionCard(
            leftTitle = stringResource(R.string.conn_this_phone),
            leftRole = stringResource(R.string.conn_role_asking),
            rightTitle = stringResource(R.string.conn_partner_phone),
            rightRole = stringResource(R.string.conn_role_reviewing),
            bridgeLabel = stringResource(R.string.conn_bridge_waiting),
            bridgeTone = ConnectionTone.BLUE,
            directionRight = true,
            pipelineSteps = listOf(
                PipelineNode(stringResource(R.string.pipe_step_request), active = true),
                PipelineNode(stringResource(R.string.pipe_step_approve)),
                PipelineNode(stringResource(R.string.pipe_step_live)),
            ),
            footerNote = stringResource(R.string.trans_pair_safety_banner),
        )

        // ── Live / Open sessions ─────────────────────────────────────────
        if (ui.sessions.isNotEmpty()) {
            Text(
                text = stringResource(R.string.sess_open_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            WhiteCard {
                ui.sessions.forEachIndexed { idx, s ->
                    if (idx > 0) HorizontalDivider(color = brand.cardBorder)
                    SessionListRow(user.uid, s, onOpenRoute)
                }
            }
        }

        // ── Just-ended sessions ──────────────────────────────────────────
        if (ui.finished.isNotEmpty()) {
            Text(
                text = stringResource(R.string.sess_recent_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            WhiteCard {
                ui.finished.forEachIndexed { idx, s ->
                    if (idx > 0) HorizontalDivider(color = brand.cardBorder)
                    FinishedSessionRow(user.uid, s, onOpenRoute)
                }
            }
        }

        Spacer(Modifier.height(12.dp))
    }

    if (pickerOpen) {
        AlertDialog(
            onDismissRequest = { if (busyRelId == null) pickerOpen = false },
            title = { Text(stringResource(R.string.ra_pick_device)) },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .heightIn(max = 360.dp)
                        .verticalScroll(rememberScrollState()),
                ) {
                    if (activeRels.isEmpty()) {
                        Text(
                            text = stringResource(R.string.ra_no_devices),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        activeRels.forEach { rel ->
                            val counterpart =
                                if (rel.helperUid == user.uid) rel.recipientEmail else rel.helperEmail
                            val name = Nicknames.displayName(context, rel.id, counterpart, counterpart)
                            val isBusy = busyRelId == rel.id
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                border = BorderStroke(1.dp, brand.cardBorder),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable(
                                        enabled = busyRelId == null,
                                        role = Role.Button,
                                        onClick = {
                                            scope.launch {
                                                busyRelId = rel.id
                                                askError = null
                                                try {
                                                    val created = vm.ask(rel)
                                                    pickerOpen = false
                                                    onOpenRoute(AppRoutes.homeSession(created.id))
                                                } catch (e: SessionException) {
                                                    askError = e.localizedMessage(context)
                                                } catch (e: Exception) {
                                                    askError = describeFirestoreError(context, e)
                                                } finally {
                                                    busyRelId = null
                                                }
                                            }
                                        },
                                    ),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                                ) {
                                    PastelCircleIcon(
                                        icon = AppIcons.Smartphone,
                                        bgColor = brand.blueBg,
                                        iconTint = brand.blueFg,
                                        size = 38.dp,
                                        iconSize = 18.dp,
                                    )
                                    Text(
                                        text = name,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    if (isBusy) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(18.dp),
                                            strokeWidth = 2.dp,
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                    }
                    if (askError != null) {
                        Text(
                            text = askError!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = busyRelId == null,
                    onClick = { pickerOpen = false },
                ) {
                    Text(stringResource(R.string.set_cancel))
                }
            },
        )
    }
}

@Composable
private fun AssistTrustLine(text: String) {
    val brand = LocalBrandColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Icon(
            imageVector = Icons.Filled.CheckCircle,
            contentDescription = null,
            tint = brand.greenFg,
            modifier = Modifier.size(22.dp),
        )
        Text(
            text = text,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun SessionListRow(
    myUid: String,
    session: SessionView,
    onOpenRoute: (String) -> Unit,
) {
    val context = LocalContext.current
    val counterpartEmail =
        if (session.helperUid == myUid) session.recipientEmail else session.helperEmail
    val name = Nicknames.displayName(context, session.relId, counterpartEmail, counterpartEmail)
    val isHelper = session.helperUid == myUid
    AppListTile(
        avatarText = name,
        title = name +
            (if (session.recipientDeviceModel.isNotBlank()) {
                " · " + session.recipientDeviceModel
            } else {
                ""
            }),
        subtitle = stringResource(
            if (isHelper) R.string.rel_you_help else R.string.rel_helps_you
        ),
        onClick = { onOpenRoute(AppRoutes.homeSession(session.id)) },
        trailing = { StatusBadge(session.status) },
    )
}

// ── home/sessions/{id} ────────────────────────────────────────────────────

@Composable
fun SessionDetailScreen(
    sessionId: String,
    user: FirebaseUser,
    vm: HomeViewModel,
    onOpenRoute: (String) -> Unit,
    onBack: () -> Unit,
) {
    val ui by vm.ui.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val locale = appLocale()
    val brand = LocalBrandColors.current

    var fetched by remember(sessionId) { mutableStateOf<SessionView?>(null) }
    var fetching by remember(sessionId) { mutableStateOf(false) }
    val session = ui.sessions.firstOrNull { it.id == sessionId }
        ?: ui.finished.firstOrNull { it.id == sessionId }
        ?: fetched
    if (session == null && !fetching) {
        fetching = true
        LaunchedEffect(sessionId) {
            try {
                fetched = getSession(sessionId)
            } catch (_: Exception) {
                fetched = null
            }
        }
    }

    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        when {
            session == null && fetching ->
                LoadingSkeleton(rows = 2)
            session == null ->
                EmptyState(
                    icon = Icons.AutoMirrored.Filled.List,
                    title = stringResource(R.string.sess_not_found),
                    body = stringResource(R.string.sess_not_found_h),
                )
            else -> {
                val isHelper = session.helperUid == user.uid
                val counterpartEmail =
                    if (isHelper) session.recipientEmail else session.helperEmail
                val name = Nicknames.displayName(
                    context, session.relId, counterpartEmail, counterpartEmail,
                )
                val now =
                    if (session.status == "REQUESTED" || session.status == "ACTIVE") {
                        tickingNow()
                    } else {
                        remember { ServerClock.now() }
                    }
                val engineState by ScreenShareEngine.state.collectAsState()
                val sharingNow = engineState !in setOf(ShareState.IDLE, ShareState.ENDED)
                val assistReady = remember(isHelper, session.status) { AssistSetup.isAssistEnabled(context) }

                val bridgeTone = when (session.status) {
                    "ACTIVE" -> ConnectionTone.GREEN
                    "REQUESTED" -> ConnectionTone.AMBER
                    else -> ConnectionTone.SLATE
                }
                val bridgeLabel = when (session.status) {
                    "ACTIVE" -> stringResource(R.string.conn_bridge_live)
                    "REQUESTED" -> stringResource(
                        if (isHelper) R.string.conn_bridge_waiting else R.string.conn_bridge_pending,
                    )
                    else -> stringResource(R.string.md_expired)
                }

                TwoPhoneConnectionCard(
                    leftTitle = if (isHelper) stringResource(R.string.conn_this_phone) else name,
                    leftRole = stringResource(
                        if (session.status == "ACTIVE") R.string.conn_role_helping else R.string.conn_role_asking,
                    ),
                    rightTitle = if (isHelper) name else stringResource(R.string.conn_this_phone),
                    rightRole = stringResource(
                        if (session.status == "ACTIVE") R.string.conn_role_receiving else R.string.conn_role_reviewing,
                    ),
                    bridgeLabel = bridgeLabel,
                    bridgeTone = bridgeTone,
                    leftHighlight = isHelper,
                    directionRight = true,
                    pipelineSteps = listOf(
                        PipelineNode(stringResource(R.string.pipe_step_request), done = true),
                        PipelineNode(
                            label = stringResource(R.string.pipe_step_approve),
                            done = session.status != "REQUESTED",
                            active = session.status == "REQUESTED",
                        ),
                        PipelineNode(
                            label = stringResource(R.string.pipe_step_live),
                            done = session.status == "ACTIVE",
                            active = session.status == "ACTIVE",
                        ),
                    ),
                )

                if (session.status == "REQUESTED" || session.status == "ACTIVE") {
                    TransparencyDisclosureCard(
                        title = stringResource(R.string.trans_title_live),
                        tone = if (session.status == "ACTIVE") ConnectionTone.GREEN else ConnectionTone.BLUE,
                        note = stringResource(R.string.trans_no_hidden_access),
                        badges = {
                            PermissionStatusPill(
                                label = stringResource(
                                    if (sharingNow) R.string.trans_screen_live else R.string.trans_screen_off,
                                ),
                                icon = AppIcons.Smartphone,
                                tone = if (sharingNow) ConnectionTone.GREEN else ConnectionTone.BLUE,
                            )
                            if (!isHelper) {
                                PermissionStatusPill(
                                    label = stringResource(
                                        if (assistReady) R.string.trans_touch_on else R.string.trans_touch_watch_only,
                                    ),
                                    icon = AppIcons.Accessibility,
                                    tone = if (assistReady) ConnectionTone.BLUE else ConnectionTone.AMBER,
                                )
                            }
                        },
                    )
                }

                WhiteCard {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(16.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            PastelCircleIcon(
                                icon = Icons.Filled.Phone,
                                bgColor = brand.blueBg,
                                iconTint = brand.blueFg,
                                size = 40.dp,
                                iconSize = 20.dp,
                            )
                            Text(
                                text = name,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            StatusBadge(session.status)
                        }
                        HorizontalDivider(color = brand.cardBorder)
                        DetailRow(
                            label = stringResource(R.string.sess_helper),
                            value = if (isHelper) stringResource(R.string.sess_you) else name,
                        )
                        DetailRow(
                            label = stringResource(R.string.sess_recipient),
                            value = if (isHelper) {
                                session.recipientDeviceModel.ifBlank {
                                    stringResource(R.string.sess_this_phone)
                                }
                            } else {
                                stringResource(R.string.sess_this_phone)
                            },
                        )
                        DetailRow(
                            label = stringResource(R.string.sess_kind),
                            value = stringResource(
                                if (session.kind == REL_KIND_GUEST) {
                                    R.string.sess_guest
                                } else {
                                    R.string.sess_family
                                }
                            ),
                        )
                        DetailRow(
                            label = stringResource(R.string.sess_requested_at),
                            value = Fmt.clockTime(session.requestedAtMillis, locale) +
                                " · " + relTime(session.requestedAtMillis, now),
                        )
                        if (session.status == "REQUESTED") {
                            DetailRow(
                                label = stringResource(R.string.sess_deadline),
                                value = stringResource(
                                    R.string.sess_left_fmt,
                                    Fmt.mmss(session.respondDeadlineMillis - now, locale),
                                ),
                            )
                        }
                        if (session.status == "ACTIVE") {
                            DetailRow(
                                label = stringResource(R.string.sess_ends_at),
                                value = Fmt.clockTime(session.sessionEndsAtMillis, locale) +
                                    " · " + stringResource(
                                        R.string.sess_left_fmt,
                                        Fmt.mmss(session.sessionEndsAtMillis - now, locale),
                                    ),
                            )
                        }
                        if (session.status != "REQUESTED" && session.status != "ACTIVE") {
                            val resolvedAt =
                                if (session.sessionEndsAtMillis > 0) session.sessionEndsAtMillis
                                else session.respondDeadlineMillis
                            DetailRow(
                                label = stringResource(R.string.sess_ended_at),
                                value = Fmt.clockTime(resolvedAt, locale) +
                                    " · " + relTime(resolvedAt, now),
                            )
                            DetailRow(
                                label = stringResource(R.string.sess_endedby),
                                value = when (classifyEndedBy(
                                    session.endedBy,
                                    session.helperUid,
                                    session.recipientUid,
                                    user.uid,
                                )) {
                                    EndedByWho.NONE -> "—"
                                    EndedByWho.TIMEOUT ->
                                        stringResource(R.string.sess_ender_timeout)
                                    EndedByWho.HELPER ->
                                        stringResource(R.string.sess_ender_helper)
                                    EndedByWho.RECIPIENT ->
                                        stringResource(R.string.sess_ender_recipient)
                                    EndedByWho.THIS_DEVICE ->
                                        stringResource(R.string.sess_ender_this_device)
                                    EndedByWho.OTHER ->
                                        stringResource(R.string.sess_ender_other)
                                },
                            )
                        }
                    }
                }

                if (error != null) {
                    Text(
                        text = error!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }

                if (session.status == "REQUESTED" && !isHelper) {
                    PrimaryPillButton(
                        text = stringResource(R.string.sf_consent_open),
                        onClick = { onOpenRoute(AppRoutes.sessionFlow(session.id)) },
                        modifier = Modifier.testTag("session_consent_open_button"),
                    )
                    SecondaryPillButton(
                        text = stringResource(R.string.btn_deny),
                        danger = true,
                        onClick = {
                            scope.launch {
                                busy = true
                                error = null
                                try {
                                    vm.deny(session.id)
                                } catch (e: SessionException) {
                                    error = e.localizedMessage(context)
                                } catch (e: Exception) {
                                    error = describeFirestoreError(context, e)
                                } finally {
                                    busy = false
                                }
                            }
                        },
                        enabled = !busy,
                        modifier = Modifier.testTag("session_deny_button"),
                    )
                }

                if (session.status == "ACTIVE") {
                    val engineState by ScreenShareEngine.state.collectAsState()
                    val sharingNow = engineState !in setOf(ShareState.IDLE, ShareState.ENDED)
                    if (isHelper) {
                        HelperViewerSection(session = session, user = user, vm = vm)
                    } else if (sharingNow) {
                        RecipientShareCard(session = session, user = user)
                        BigButton(
                            text = stringResource(R.string.btn_end_session),
                            danger = true,
                            loading = busy,
                            onClick = {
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
                                .fillMaxWidth()
                                .testTag("session_end_button"),
                        )
                    } else {
                        SessionFlowLauncher(
                            onOpen = { onOpenRoute(AppRoutes.sessionFlow(session.id)) },
                        )
                        BigButton(
                            text = stringResource(R.string.btn_end_session),
                            danger = true,
                            loading = busy,
                            onClick = {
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
                                .fillMaxWidth()
                                .testTag("session_end_button"),
                        )
                    }
                }
            }
        }
    }
}
