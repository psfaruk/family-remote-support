package com.family.remote.support.ui.family

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.family.remote.support.LocationSharingPrefs
import com.family.remote.support.Nicknames
import com.family.remote.support.R
import com.family.remote.support.REL_KIND_GUEST
import com.family.remote.support.RelationshipView
import com.family.remote.support.ServerClock
import com.family.remote.support.SessionException
import com.family.remote.support.describeFirestoreError
import com.family.remote.support.grantLocationAuthorizations
import com.family.remote.support.isNotifGranted
import com.family.remote.support.localizedMessage
import com.family.remote.support.ui.LocalBrandColors
import com.family.remote.support.ui.components.AppChip
import com.family.remote.support.ui.components.AppIcons
import com.family.remote.support.ui.components.BigButton
import com.family.remote.support.ui.components.ConnectionTone
import com.family.remote.support.ui.components.DetailRow
import com.family.remote.support.ui.components.EmptyState
import com.family.remote.support.ui.components.KindChip
import com.family.remote.support.ui.components.PastelCircleIcon
import com.family.remote.support.ui.components.PermissionStatusPill
import com.family.remote.support.ui.components.PresenceBadge
import com.family.remote.support.ui.components.PresenceKind
import com.family.remote.support.ui.components.SettingsTile
import com.family.remote.support.ui.components.TransparencyDisclosureCard
import com.family.remote.support.ui.components.TwoPhoneConnectionCard
import com.family.remote.support.ui.components.WhiteCard
import com.family.remote.support.ui.components.presenceKind
import com.family.remote.support.ui.components.tickingNow
import com.family.remote.support.ui.home.HomeViewModel
import com.family.remote.support.ui.nav.AppRoutes
import com.google.firebase.auth.FirebaseUser
import java.util.Calendar
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MemberDetailScreen(
    user: FirebaseUser,
    vm: HomeViewModel,
    relId: String,
    onBack: () -> Unit,
    onOpenRoute: (String) -> Unit = {},
) {
    val ui by vm.ui.collectAsState()
    val context = LocalContext.current
    val brand = LocalBrandColors.current
    val scope = rememberCoroutineScope()

    val rel = ui.rels.firstOrNull { it.id == relId }
    val counterpart = rel?.let {
        if (it.helperUid == user.uid) it.recipientEmail else it.helperEmail
    } ?: ""
    val counterpartUid = rel?.let {
        if (it.helperUid == user.uid) it.recipientUid else it.helperUid
    } ?: ""
    val name = Nicknames.displayName(
        context,
        relId,
        counterpart,
        stringResource(R.string.shell_member),
        rel?.recipientDeviceModel,
    )

    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var notice by remember { mutableStateOf<String?>(null) }
    var confirmRevoke by rememberSaveable { mutableStateOf(false) }
    var confirmRemove by rememberSaveable { mutableStateOf(false) }
    var confirmRing by rememberSaveable { mutableStateOf(false) }
    var revokeTyped by rememberSaveable { mutableStateOf("") }
    var grantOpen by rememberSaveable { mutableStateOf(false) }
    var grantTick by remember { mutableIntStateOf(0) }
    val activeOutgoingRing = ui.outgoingRings.firstOrNull { it.relId == relId }

    fun act(block: suspend () -> Unit) {
        if (busy) return
        scope.launch {
            busy = true
            error = null
            notice = null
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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (rel == null) {
            EmptyState(
                icon = AppIcons.Smartphone,
                title = stringResource(R.string.fam_not_found),
                body = stringResource(R.string.fam_not_found_h),
            )
        } else {
            val usable = rel.status == "ACTIVE" && rel.guestLive
            val now = if (rel.kind == REL_KIND_GUEST) tickingNow(30_000L)
            else remember { ServerClock.now() }
            val rightOnline = presenceKind(
                ui.presence[rel.id]?.heartbeatAtMillis ?: 0L,
                now,
            ) == PresenceKind.ONLINE

            val locSharingToMember = remember(grantTick, counterpartUid) {
                LocationSharingPrefs.isSharingEnabled(context) &&
                    LocationSharingPrefs.authzRecipients(context).any { it.first == counterpartUid }
            }
            val notifOk = remember(grantTick) { isNotifGranted(context) }

            TwoPhoneConnectionCard(
                leftTitle = stringResource(R.string.conn_this_phone),
                leftRole = stringResource(
                    if (rel.helperUid == user.uid) R.string.conn_role_helping else R.string.conn_role_receiving,
                ),
                rightTitle = name,
                rightRole = stringResource(
                    if (rel.helperUid == user.uid) R.string.conn_role_receiving else R.string.conn_role_helping,
                ),
                bridgeLabel = if (usable) {
                    stringResource(R.string.conn_bridge_linked)
                } else {
                    stringResource(R.string.md_expired)
                },
                bridgeTone = if (usable) ConnectionTone.GREEN else ConnectionTone.AMBER,
                rightOnline = rightOnline,
                bidirectional = rel.kind != REL_KIND_GUEST,
                directionRight = rel.helperUid == user.uid,
                footerNote = stringResource(
                    if (usable) R.string.rel_always_permission else R.string.md_ask_disabled,
                ),
            )

            TransparencyDisclosureCard(
                title = stringResource(R.string.trans_member_perm_title),
                tone = if (locSharingToMember) ConnectionTone.GREEN else ConnectionTone.BLUE,
                note = stringResource(R.string.trans_no_hidden_access),
                badges = {
                    PermissionStatusPill(
                        label = stringResource(
                            if (locSharingToMember) R.string.loc_priv_receives else R.string.loc_share_stop,
                        ),
                        icon = Icons.Filled.LocationOn,
                        tone = if (locSharingToMember) ConnectionTone.GREEN else ConnectionTone.SLATE,
                    )
                    PermissionStatusPill(
                        label = stringResource(R.string.trans_screen_capture_note),
                        icon = AppIcons.Headset,
                        tone = ConnectionTone.BLUE,
                    )
                    PermissionStatusPill(
                        label = stringResource(
                            if (notifOk) R.string.trans_perm_notif_on else R.string.trans_perm_notif_off,
                        ),
                        icon = Icons.Filled.Notifications,
                        tone = if (notifOk) ConnectionTone.GREEN else ConnectionTone.AMBER,
                    )
                },
            )

            WhiteCard {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(16.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        PastelCircleIcon(
                            icon = AppIcons.Smartphone,
                            bgColor = brand.blueBg,
                            iconTint = brand.blueFg,
                            size = 38.dp,
                            iconSize = 20.dp,
                        )
                        Text(
                            text = stringResource(R.string.md_conn_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        PresenceBadge(presence = ui.presence[rel.id], now = now)
                        KindChip(
                            kind = rel.kind,
                            guestExpiresAtMillis = rel.guestExpiresAtMillis,
                            now = now,
                        )
                    }
                    if (rel.recipientDeviceModel.isNotBlank()) {
                        DetailRow(
                            label = stringResource(R.string.sess_recipient),
                            value = rel.recipientDeviceModel,
                        )
                    }
                    DetailRow(
                        label = stringResource(R.string.sess_kind),
                        value = when {
                            rel.status == "REVOKED" -> stringResource(
                                R.string.md_kind_meta,
                                stringResource(if (rel.kind == REL_KIND_GUEST) R.string.md_temp_link else R.string.md_perm_link),
                                stringResource(R.string.md_revoked),
                            )
                            rel.status == "EXPIRED" || !rel.guestLive -> stringResource(
                                R.string.md_kind_meta,
                                stringResource(if (rel.kind == REL_KIND_GUEST) R.string.md_temp_link else R.string.md_perm_link),
                                stringResource(R.string.md_expired),
                            )
                            else -> stringResource(
                                if (rel.kind == REL_KIND_GUEST) R.string.md_temp_link else R.string.md_perm_link,
                            )
                        },
                    )
                    DetailRow(
                        label = stringResource(R.string.sess_helper),
                        value = if (rel.helperUid == user.uid) {
                            stringResource(R.string.sess_you)
                        } else {
                            name
                        },
                    )
                    HorizontalDivider(color = brand.cardBorder)
                    NicknameRow(relId = rel.id, current = Nicknames.get(context, rel.id))
                }
            }

            WhiteCard {
                Column(modifier = Modifier.padding(10.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
                    ) {
                        PastelCircleIcon(
                            icon = AppIcons.FamilyGroup,
                            bgColor = brand.purpleBg,
                            iconTint = brand.purpleFg,
                            size = 38.dp,
                            iconSize = 20.dp,
                        )
                        Text(
                            text = stringResource(R.string.md_actions_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    if (usable) {
                        SettingsTile(
                            title = stringResource(R.string.md_view_location),
                            desc = stringResource(R.string.md_view_location_d),
                            icon = Icons.Filled.LocationOn,
                            onClick = { onOpenRoute(AppRoutes.trackingDetail(rel.id)) },
                            modifier = Modifier.testTag("member_view_location_tile"),
                        )
                        HorizontalDivider(color = brand.cardBorder)
                    }
                    if (usable && (rel.recipientUid == user.uid || rel.kind != REL_KIND_GUEST)) {
                        SettingsTile(
                            title = stringResource(R.string.md_grant_loc_t),
                            desc = stringResource(R.string.md_grant_loc_d),
                            icon = Icons.Filled.LocationOn,
                            onClick = { grantOpen = true },
                            modifier = Modifier.testTag("member_grant_location_tile"),
                        )
                        HorizontalDivider(color = brand.cardBorder)
                    }
                    if (usable && rel.kind != REL_KIND_GUEST) {
                        SettingsTile(
                            title = stringResource(
                                if (activeOutgoingRing != null) R.string.fmd_stop_btn else R.string.fmd_ring_btn,
                            ),
                            desc = if (activeOutgoingRing != null) {
                                stringResource(R.string.fmd_ringing_target, name)
                            } else {
                                stringResource(R.string.fmd_ring_desc)
                            },
                            icon = AppIcons.BellRing,
                            danger = activeOutgoingRing != null,
                            onClick = if (!busy) {
                                {
                                    if (activeOutgoingRing != null) {
                                        act {
                                            val res = vm.stopRing(activeOutgoingRing.id)
                                            if (res.isSuccess) {
                                                notice = context.getString(R.string.fmd_stopped_notice)
                                            } else {
                                                error = describeFirestoreError(
                                                    context,
                                                    res.exceptionOrNull() as? Exception ?: Exception("failed"),
                                                )
                                            }
                                        }
                                    } else {
                                        confirmRing = true
                                    }
                                }
                            } else {
                                null
                            },
                            modifier = Modifier.testTag("member_ring_device_tile"),
                        )
                        HorizontalDivider(color = brand.cardBorder)
                    }
                    if (rel.helperUid == user.uid || rel.kind != REL_KIND_GUEST) {
                        SettingsTile(
                            title = stringResource(R.string.md_ask_title),
                            desc = if (usable) {
                                stringResource(R.string.md_ask_desc, name)
                            } else {
                                stringResource(R.string.md_ask_disabled)
                            },
                            icon = Icons.Filled.PlayArrow,
                            onClick = if (usable && !busy) {
                                {
                                    act {
                                        vm.ask(rel)
                                        notice = context.getString(R.string.ph_req_sent, name)
                                    }
                                }
                            } else {
                                null
                            },
                            modifier = Modifier.testTag("member_ask_session_tile"),
                        )
                        HorizontalDivider(color = brand.cardBorder)
                    }
                    if (!usable) {
                        SettingsTile(
                            title = stringResource(R.string.md_repair),
                            desc = stringResource(R.string.md_expired),
                            icon = Icons.Filled.Person,
                            onClick = { onOpenRoute(AppRoutes.ADD) },
                            modifier = Modifier.testTag("member_repair_tile"),
                        )
                        HorizontalDivider(color = brand.cardBorder)
                    }
                    SettingsTile(
                        title = stringResource(R.string.md_remove_device),
                        desc = stringResource(R.string.md_remove_device_d),
                        icon = Icons.Filled.Warning,
                        danger = true,
                        onClick = { confirmRemove = true },
                        modifier = Modifier.testTag(
                            if (rel.kind == REL_KIND_GUEST) "member_remove_guest_tile" else "member_revoke_tile",
                        ),
                    )
                }
            }

            if (notice != null) {
                Surface3Notice(text = notice!!)
            }
            if (error != null) {
                Surface3Error(text = error!!)
            }
        }
    }

    if (confirmRevoke && rel != null) {
        AlertDialog(
            onDismissRequest = { confirmRevoke = false; revokeTyped = "" },
            title = { Text(stringResource(R.string.md_revoke_confirm_t, name)) },
            text = {
                Column {
                    Text(stringResource(R.string.md_revoke_typed_b, REVOKE_WORD))
                    Spacer(Modifier.heightIn(min = 12.dp))
                    OutlinedTextField(
                        value = revokeTyped,
                        onValueChange = { revokeTyped = it },
                        label = { Text(REVOKE_WORD) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("member_revoke_typed_input"),
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = revokeTyped.trim().uppercase() == REVOKE_WORD,
                    onClick = {
                        confirmRevoke = false
                        revokeTyped = ""
                        act { vm.revoke(rel.id) }
                    },
                    modifier = Modifier.testTag("member_revoke_confirm_button"),
                ) {
                    Text(
                        text = stringResource(R.string.md_revoke),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmRevoke = false; revokeTyped = "" }) {
                    Text(stringResource(R.string.set_cancel))
                }
            },
        )
    }

    if (grantOpen && rel != null) {
        LocationGrantDialog(
            myUid = user.uid,
            rel = rel,
            onDismiss = { grantOpen = false },
            onGranted = {
                grantOpen = false
                grantTick++
                notice = context.getString(R.string.md_grant_done)
            },
        )
    }
    if (confirmRemove && rel != null) {
        AlertDialog(
            onDismissRequest = { confirmRemove = false },
            title = { Text(stringResource(R.string.md_remove_confirm_t, name)) },
            text = { Text(stringResource(R.string.md_remove_device_confirm_b)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmRemove = false
                        act {
                            vm.removeDevice(rel.id)
                            onBack()
                        }
                    },
                    modifier = Modifier.testTag("member_remove_confirm_button"),
                ) {
                    Text(
                        text = stringResource(R.string.md_remove_device),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmRemove = false }) {
                    Text(stringResource(R.string.set_cancel))
                }
            },
        )
    }
    if (confirmRing && rel != null) {
        AlertDialog(
            onDismissRequest = { confirmRing = false },
            icon = {
                PastelCircleIcon(
                    icon = AppIcons.BellRing,
                    bgColor = MaterialTheme.colorScheme.errorContainer,
                    iconTint = MaterialTheme.colorScheme.error,
                    size = 44.dp,
                    iconSize = 22.dp,
                )
            },
            title = { Text(stringResource(R.string.fmd_confirm_title, name)) },
            text = { Text(stringResource(R.string.fmd_confirm_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmRing = false
                        act {
                            val res = vm.ringDevice(rel, name)
                            if (res.isSuccess) {
                                notice = context.getString(R.string.fmd_sent_notice, name)
                            } else {
                                val ex = res.exceptionOrNull()
                                error = if (ex is com.family.remote.support.RingAlertException && ex.code == "cooldown") {
                                    context.getString(R.string.fmd_cooldown_error)
                                } else {
                                    describeFirestoreError(context, ex as? Exception ?: Exception("failed"))
                                }
                            }
                        }
                    },
                    modifier = Modifier.testTag("member_ring_confirm_button"),
                ) {
                    Text(
                        text = stringResource(R.string.fmd_ring_now),
                        color = MaterialTheme.colorScheme.error,
                        fontWeight = FontWeight.Bold,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmRing = false }) {
                    Text(stringResource(R.string.set_cancel))
                }
            },
        )
    }
}

@Composable
private fun NicknameRow(relId: String, current: String?) {
    val context = LocalContext.current
    var value by rememberSaveable(current) { mutableStateOf(current ?: "") }
    var saved by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = stringResource(R.string.nick_label),
            style = MaterialTheme.typography.titleSmall,
        )
        OutlinedTextField(
            value = value,
            onValueChange = { value = it; if (saved) saved = false },
            placeholder = { Text(stringResource(R.string.nick_hint)) },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("member_nickname_input"),
        )
        BigButton(
            text = stringResource(R.string.nick_save),
            onClick = {
                Nicknames.set(context, relId, value)
                saved = true
            },
            enabled = value.trim() != (current ?: ""),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("member_nickname_save_button"),
        )
        if (saved) {
            Text(
                text = stringResource(R.string.nick_saved),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onTertiaryContainer,
            )
        }
    }
}

@Composable
private fun Surface3Notice(text: String) {
    Surface(
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.tertiaryContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onTertiaryContainer,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
        )
    }
}

@Composable
private fun Surface3Error(text: String) {
    Surface(
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.errorContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onErrorContainer,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
        )
    }
}

private const val REVOKE_WORD = "REMOVE"

@Composable
private fun LocationGrantDialog(
    myUid: String,
    rel: RelationshipView,
    onDismiss: () -> Unit,
    onGranted: () -> Unit,
) {
    val context = LocalContext.current
    var scope by rememberSaveable { mutableStateOf(LocationSharingPrefs.SCOPE_ONCE) }
    var tempChoice by rememberSaveable { mutableStateOf("1h") }
    var retention by rememberSaveable { mutableStateOf(LocationSharingPrefs.RETENTION_H24) }
    val counterpartUid = if (rel.helperUid == myUid) rel.recipientUid else rel.helperUid

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.md_grant_loc_t)) },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                GrantScopeRow(scope, LocationSharingPrefs.SCOPE_ONCE, R.string.scope_once, R.string.scope_once_help) {
                    scope = it
                }
                GrantScopeRow(scope, LocationSharingPrefs.SCOPE_TEMPORARY, R.string.scope_temp, R.string.scope_temp_help) {
                    scope = it
                }
                if (scope == LocationSharingPrefs.SCOPE_TEMPORARY) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                    ) {
                        for ((choice, res) in listOf(
                            "1h" to R.string.scope_1h,
                            "8h" to R.string.scope_8h,
                            "midnight" to R.string.scope_midnight,
                        )) {
                            AppChip(
                                selected = tempChoice == choice,
                                onClick = { tempChoice = choice },
                                label = stringResource(res),
                            )
                        }
                    }
                }
                GrantScopeRow(scope, LocationSharingPrefs.SCOPE_UNTIL_STOP, R.string.scope_until_stop, R.string.scope_until_stop_help) {
                    scope = it
                }
                GrantScopeRow(scope, LocationSharingPrefs.SCOPE_WITH_HISTORY, R.string.scope_with_history, R.string.scope_with_history_help) {
                    scope = it
                }
                if (scope == LocationSharingPrefs.SCOPE_WITH_HISTORY) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                    ) {
                        for ((k, res) in listOf(
                            LocationSharingPrefs.RETENTION_H24 to R.string.retention_h24,
                            LocationSharingPrefs.RETENTION_D7 to R.string.retention_d7,
                            LocationSharingPrefs.RETENTION_D30 to R.string.retention_d30,
                        )) {
                            AppChip(
                                selected = retention == k,
                                onClick = { retention = k },
                                label = stringResource(res),
                            )
                        }
                    }
                }
                Text(
                    text = stringResource(R.string.ret_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val tempMillis = when (tempChoice) {
                        "8h" -> System.currentTimeMillis() + 8L * 3_600_000L
                        "midnight" -> nextMidnightMillis()
                        else -> System.currentTimeMillis() + 3_600_000L
                    }
                    val effectiveRetention = if (scope == LocationSharingPrefs.SCOPE_WITH_HISTORY) {
                        retention
                    } else {
                        LocationSharingPrefs.RETENTION_NONE
                    }
                    grantLocationAuthorizations(
                        context = context,
                        recipients = listOf(counterpartUid to rel.kind),
                        scopeKind = scope,
                        tempMillis = tempMillis,
                        retentionKind = effectiveRetention,
                    )
                    onGranted()
                },
                modifier = Modifier.testTag("member_grant_confirm_button"),
            ) {
                Text(stringResource(R.string.md_grant_loc_t))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.set_cancel)) }
        },
    )
}

private fun nextMidnightMillis(): Long {
    val cal = Calendar.getInstance()
    cal.set(Calendar.HOUR_OF_DAY, 0)
    cal.set(Calendar.MINUTE, 0)
    cal.set(Calendar.SECOND, 0)
    cal.set(Calendar.MILLISECOND, 0)
    cal.add(Calendar.DAY_OF_YEAR, 1)
    return cal.timeInMillis
}

@Composable
private fun GrantScopeRow(
    current: String,
    kind: String,
    titleRes: Int,
    helpRes: Int,
    pick: (String) -> Unit,
) {
    Column {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clickable { pick(kind) },
        ) {
            RadioButton(selected = current == kind, onClick = null)
            Text(
                text = stringResource(titleRes),
                style = MaterialTheme.typography.bodyLarge,
            )
        }
        Text(
            text = stringResource(helpRes),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 44.dp),
        )
    }
}
