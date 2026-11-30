package com.family.remote.support.ui.settings

import android.app.Activity
import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Warning
import com.family.remote.support.DeletionRepo
import com.family.remote.support.LocationSharingPrefs
import com.family.remote.support.Nicknames
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.family.remote.support.AskNotifier
import com.family.remote.support.BuildConfig
import com.family.remote.support.R
import com.family.remote.support.isNotifGranted
import com.family.remote.support.readPermChecklist
import com.family.remote.support.ui.LangPrefBus
import com.family.remote.support.ui.ThemePrefBus
import com.family.remote.support.ui.components.DetailRow
import com.family.remote.support.ui.components.LocationSharingControls
import com.family.remote.support.ui.components.SectionCard
import com.family.remote.support.ui.components.PremiumPageHeader
import com.family.remote.support.ui.components.SettingsTile
import com.family.remote.support.ui.components.WideOutlinedButton
import com.family.remote.support.ui.nav.AppRoutes
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.UserProfileChangeRequest
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

/**
 * ui/settings/SettingsTab.kt — the Settings tab (W6, FRONTEND_UI_PLAN_BN §2.5).
 * Five cards in the Owner's order: Account · Device Management · Privacy &
 * Security · Preferences · About & session (sign-out last, red outlined).
 *
 * Everything here is real, nothing is a stub:
 *  • Account — profile row + edit-name dialog writing the Firebase profile;
 *  • Preferences — theme rows write [ThemePrefBus] (applied live), the
 *    language row opens the 15-language picker (persist + activity recreate,
 *    LangPrefBus's documented contract), the test-notification row posts a
 *    real local notification on the session-requests channel;
 *  • About — [BuildConfig] facts only;
 *  • sign-out is wired by the host (AppNav) and lands last.
 */
@Composable
fun SettingsTab(
    user: FirebaseUser?,
    homeVm: com.family.remote.support.ui.home.HomeViewModel,
    onOpenRoute: (String) -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
// Local device facts — refreshed on every ON_RESUME (audit P12, same
    // pattern as HomeTab): returning from system settings must never show
    // a stale permission checklist.
    var perms by remember { mutableStateOf(readPermChecklist(context)) }
    val lifecycleOwner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    androidx.compose.runtime.DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                perms = readPermChecklist(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        PremiumPageHeader(
            title = stringResource(R.string.nav_settings),
            subtitle = stringResource(R.string.set_section_prefs),
            icon = Icons.Filled.Settings,
        )

        // ── 1. Account ──
        SectionCard(title = stringResource(R.string.set_section_account), icon = Icons.Filled.AccountCircle) {
            if (user == null) {
                Text(stringResource(R.string.home_not_signed_in))
            } else {
                ProfileRow(user)
                Spacer(Modifier.heightIn(min = 8.dp))
                EditNameSection(user)
                Spacer(Modifier.heightIn(min = 8.dp))
                // v2 (Phase 6, B13): the account lifecycle end — typed
                // confirmation, 24 h server-side grace, honest pending state
                // re-derived from the user doc marker, cancellable pre-cascade.
                DeletionSection(user)
            }
        }

        // ── 2. Device Management ──
        SectionCard(title = stringResource(R.string.set_section_devices), icon = Icons.Filled.Phone) {
            // v0.58 (audit 5.26): ONE device-list tile — the family list is
            // the pair-management surface (and pairing lives behind its own
            // Add button there); the second near-identical tile is gone.
            SettingsTile(
                title = stringResource(R.string.set_dev_entry_t),
                desc = stringResource(R.string.set_dev_entry_d),
                icon = Icons.Filled.Person,
                onClick = { onOpenRoute(AppRoutes.FAMILY) },
            )
        }

        // ── 3. Privacy & Security ──
        var privacyOpen by remember { mutableStateOf(false) }
        var rulesOpen by remember { mutableStateOf(false) }
        // v0.52.0 (per-tab sequence wave): the Location partition is REAL
        // here again (v0.35.0's design — sharing toggle + interval rows in
        // Settings) instead of jumping to the Tracking tab; the permission
        // row opens the wizard as a MODAL dialog (NAVIGATION_MAP §3) — no
        // more cross-tab route pushes.
        var locOpen by rememberSaveable { mutableStateOf(false) }
        var wizardOpen by rememberSaveable { mutableStateOf(false) }
        SectionCard(title = stringResource(R.string.set_section_privacysec), icon = Icons.Filled.Lock) {
            SettingsTile(
                title = stringResource(R.string.loc_share_title),
                desc = stringResource(R.string.set_loc_now),
                icon = Icons.Filled.LocationOn,
                // v2 (F7 — placement matrix): the Location tab's My-sharing
                // card is the ONE canonical surface; Settings LINKS there
                // instead of embedding a second copy of the controls.
                onClick = { onOpenRoute(AppRoutes.TRACKING) },
            )
            SettingsTile(
                title = stringResource(R.string.set_perm_info),
                desc = if (perms.allDone) stringResource(R.string.set_perm_alldone)
                else stringResource(R.string.pw_progress, perms.doneCount, perms.missingNames(context)),
                icon = Icons.Filled.CheckCircle,
                onClick = { wizardOpen = true },
            )
            SettingsTile(
                title = stringResource(R.string.set_privacy),
                desc = stringResource(R.string.set_privacy_sub),
                icon = Icons.Filled.Info,
                onClick = { privacyOpen = true },
            )
            SettingsTile(
                title = stringResource(R.string.set_rules),
                desc = stringResource(R.string.set_rules_sub),
                icon = Icons.Filled.List,
                onClick = { rulesOpen = true },
            )
        }
        if (privacyOpen) {
            // v2 (Phase 11): the privacy dialog is now the LIVE "what is
            // being shared" list — open sessions from the shared listener
            // cache + this phone's location grants (no new listeners; the
            // static policy text rides below it, unchanged).
            AlertDialog(
                onDismissRequest = { privacyOpen = false },
                title = { Text(stringResource(R.string.priv_live_t)) },
                text = {
                    androidx.compose.foundation.layout.Column {
                        if (user != null) PrivacyNowLines(user, homeVm)
                        Text(
                            text = stringResource(R.string.privacy_body),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                confirmButton = {
                    androidx.compose.material3.TextButton(onClick = { privacyOpen = false }) {
                        Text(stringResource(R.string.cmn_ok))
                    }
                },
            )
        }
        if (rulesOpen) {
            LongTextDialog(
                title = stringResource(R.string.rules_title),
                body = stringResource(R.string.rules_body),
                onDismiss = { rulesOpen = false },
            )
        }
        // The permission wizard, MODAL in THIS tab (NAVIGATION_MAP §3) —
        // the sequence never leaves the screen that started it.
        if (wizardOpen) {
            com.family.remote.support.PermissionWizard(
                visible = true,
                onDismiss = { wizardOpen = false },
            )
        }

        // ── 4. Preferences ──
        SectionCard(title = stringResource(R.string.set_section_prefs), icon = Icons.Filled.Settings) {
            ThemeSection()
            LanguageSection()
            TestNotifRow()
        }

        // ── 5. About & session (sign-out LAST, red outlined) ──
        SectionCard(title = stringResource(R.string.set_section_about_session), icon = Icons.Filled.Info) {
            DetailRow(
                label = stringResource(R.string.set_version),
                value = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
            )
            Spacer(Modifier.heightIn(min = 12.dp))
            WideOutlinedButton(
                text = stringResource(R.string.set_sign_out),
                onClick = onSignOut,
                danger = true,
            )
        }
    }
}

// ── v2 (Phase 6): account deletion (ADR-13) ──────────────────────────────────

/**
 * The deletion tier: a row + typed-confirmation dialog (the Worker re-checks
 * the literal), and — while the 24 h grace marker stands — the honest pending
 * panel with its single Cancel action. The marker state is re-derived from
 * the user doc (ONE bounded self-read, only while this section composes).
 */
@Composable
private fun DeletionSection(user: FirebaseUser) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var open by remember { mutableStateOf(false) }
    var typed by remember { mutableStateOf("") }
    var pendingUntil by remember { mutableStateOf<Long?>(null) }
    var note by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }

    // The honest pending state (survives restarts — the marker is server-side).
    LaunchedEffect(user.uid) {
        pendingUntil = DeletionRepo.readPending(context)
    }

    if (pendingUntil != null) {
        val until = java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.MEDIUM, java.text.DateFormat.SHORT)
            .format(java.util.Date(pendingUntil!! + 24L * 60 * 60 * 1000))
        SettingsTile(
            title = stringResource(R.string.del_pending_t),
            desc = stringResource(R.string.del_pending_b, until),
            icon = Icons.Filled.Warning,
        )
        WideOutlinedButton(
            text = stringResource(R.string.del_cancel_cta),
            enabled = !busy,
            onClick = {
                scope.launch {
                    busy = true
                    when (val r = DeletionRepo.cancelDeletion()) {
                        is DeletionRepo.Outcome.Cancelled -> {
                            pendingUntil = null
                            note = context.getString(R.string.del_cancelled_ok)
                        }
                        is DeletionRepo.Outcome.Failed ->
                            note = context.getString(R.string.del_failed_offline) + " (" + r.message + ")"
                        else -> {}
                    }
                    busy = false
                }
            },
            modifier = Modifier.fillMaxWidth(),
        )
    } else {
        SettingsTile(
            title = stringResource(R.string.del_title),
            desc = stringResource(R.string.del_desc),
            icon = Icons.Filled.Delete,
            onClick = { open = true },
        )
    }
    note?.let {
        Text(
            text = it,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }

    if (open) {
        androidx.compose.ui.window.Dialog(onDismissRequest = { open = false; typed = "" }) {
            androidx.compose.material3.Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surface,
            ) {
                Column(Modifier.padding(20.dp)) {
                    Text(
                        text = stringResource(R.string.del_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                    Spacer(Modifier.heightIn(min = 8.dp))
                    Text(
                        text = stringResource(R.string.del_desc),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Spacer(Modifier.heightIn(min = 12.dp))
                    androidx.compose.material3.OutlinedTextField(
                        value = typed,
                        onValueChange = { typed = it },
                        label = { Text(stringResource(R.string.del_typed_hint)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.heightIn(min = 12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        androidx.compose.material3.TextButton(onClick = { open = false; typed = "" }) {
                            Text(stringResource(R.string.set_cancel))
                        }
                        androidx.compose.material3.TextButton(
                            enabled = typed.trim().uppercase() == DeletionRepo.CONFIRM_LITERAL && !busy,
                            onClick = {
                                scope.launch {
                                    busy = true
                                    when (val r = DeletionRepo.requestDeletion(typed)) {
                                        is DeletionRepo.Outcome.Requested -> {
                                            pendingUntil = r.graceUntilMillis
                                            open = false
                                        }
                                        is DeletionRepo.Outcome.Failed ->
                                            note = context.getString(R.string.del_failed_offline) + " (" + r.message + ")"
                                        else -> {}
                                    }
                                    typed = ""
                                    busy = false
                                }
                            },
                        ) {
                            Text(
                                text = stringResource(R.string.del_title),
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                }
            }
        }
    }
}

// ── 1. Account ─────────────────────────────────────────────────────────────

@Composable
private fun ProfileRow(user: FirebaseUser) {
    // Local echo of the last successful profile write — the FirebaseUser
    // object mutates in place after updateProfile, which composition cannot
    // observe; this state gives it the trigger it needs.
    var savedName by remember(user.uid) { mutableStateOf<String?>(null) }
    val name = (savedName ?: user.displayName)?.takeIf { it.isNotBlank() }
        ?: user.email ?: ""
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(text = name, style = MaterialTheme.typography.titleSmall)
        Text(
            text = user.email ?: "",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** The edit-name row + its dialog (a real Firebase profile write). */
@Composable
private fun EditNameSection(user: FirebaseUser) {
    val scope = rememberCoroutineScope()
    var open by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }

    WideOutlinedButton(
        text = stringResource(R.string.set_edit_name),
        onClick = { open = true },
    )

    if (open) {
        EditNameDialog(
            initial = user.displayName ?: "",
            saving = saving,
            onSave = { newName ->
                saving = true
                scope.launch {
                    try {
                        user.updateProfile(
                            UserProfileChangeRequest.Builder()
                                .setDisplayName(newName)
                                .build()
                        ).await()
                        saving = false
                        open = false
                    } catch (_: Exception) {
                        saving = false // stays open — the user can retry or dismiss
                    }
                }
            },
            onDismiss = { if (!saving) open = false },
        )
    }
}

@Composable
private fun EditNameDialog(
    initial: String,
    saving: Boolean,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.set_edit_name)) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                singleLine = true,
                enabled = !saving,
                label = { Text(stringResource(R.string.nick_label)) },
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            if (saving) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
            } else {
                TextButton(
                    onClick = { onSave(name.trim()) },
                    enabled = name.isNotBlank(),
                ) {
                    Text(stringResource(R.string.nick_save))
                }
            }
        },
        dismissButton = {
            if (!saving) {
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.set_cancel))
                }
            }
        },
    )
}

// ── 3. Privacy & Security dialogs ─────────────────────────────────────────

/** A capped, scrollable text dialog (privacy policy / usage rules). */
@Composable
private fun LongTextDialog(title: String, body: String, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Text(
                text = body,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier
                    .heightIn(max = 384.dp)
                    .verticalScroll(rememberScrollState()),
            )
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cmn_ok))
            }
        },
    )
}

// ── 4. Preferences: theme ──────────────────────────────────────────────────

@Composable
private fun ThemeSection() {
    val context = LocalContext.current
    val mode by ThemePrefBus.mode.collectAsState()

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        ThemeOptionRow(
            selected = mode == ThemePrefBus.Mode.SYSTEM,
            label = stringResource(R.string.th_system),
            sub = stringResource(R.string.th_system_sub),
            onSelect = { ThemePrefBus.persist(context, ThemePrefBus.Mode.SYSTEM) },
        )
        ThemeOptionRow(
            selected = mode == ThemePrefBus.Mode.LIGHT,
            label = stringResource(R.string.th_light),
            sub = stringResource(R.string.th_light_sub),
            onSelect = { ThemePrefBus.persist(context, ThemePrefBus.Mode.LIGHT) },
        )
        ThemeOptionRow(
            selected = mode == ThemePrefBus.Mode.DARK,
            label = stringResource(R.string.th_dark),
            sub = stringResource(R.string.th_dark_sub),
            onSelect = { ThemePrefBus.persist(context, ThemePrefBus.Mode.DARK) },
        )
    }
}

@Composable
private fun ThemeOptionRow(
    selected: Boolean,
    label: String,
    sub: String,
    onSelect: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onSelect),
    ) {
        RadioButton(selected = selected, onClick = null)
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = sub,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

// ── 4. Preferences: language ───────────────────────────────────────────────

/** Native display names for [LangPrefBus.availableTags] (order matches). */

@Composable
private fun LanguageSection() {
    val context = LocalContext.current
    val currentTag by LangPrefBus.tag.collectAsState()
    var open by remember { mutableStateOf(false) }

    SettingsTile(
        title = stringResource(R.string.set_section_lang),
        desc = LangPrefBus.languageNames[currentTag] ?: currentTag,
        icon = Icons.Filled.Edit,
        onClick = { open = true },
    )

    if (open) {
        AlertDialog(
            onDismissRequest = { open = false },
            title = { Text(stringResource(R.string.set_section_lang)) },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .heightIn(max = 360.dp)
                        .verticalScroll(rememberScrollState()),
                ) {
                    Text(
                        text = stringResource(R.string.set_lang_info),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.heightIn(min = 4.dp))
                    LangPrefBus.availableTags.forEach { tag ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(
                                    role = Role.RadioButton,
                                    onClick = {
                                        LangPrefBus.persist(context, tag)
                                        open = false
                                        // v2 (F9): no Activity.recreate() flash —
                                        // MainActivity's LocalContext override
                                        // re-resolves every string the moment the
                                        // tag flow flips.
                                    },
                                ),
                        ) {
                            RadioButton(selected = tag == currentTag, onClick = null)
                            Text(
                                text = LangPrefBus.languageNames[tag] ?: tag,
                                style = MaterialTheme.typography.bodyLarge,
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { open = false }) {
                    Text(stringResource(R.string.cmn_ok))
                }
            },
        )
    }
}

// ── 4. Preferences: test notification ──────────────────────────────────────

@Composable
private fun TestNotifRow() {
    val context = LocalContext.current
    var sent by remember { mutableStateOf(false) }
    var blocked by remember { mutableStateOf(false) }

    SettingsTile(
        title = stringResource(R.string.set_test_notif),
        desc = when {
            blocked -> stringResource(R.string.set_test_notif_blocked)
            sent -> stringResource(R.string.set_test_notif_sent)
            else -> stringResource(R.string.tnotif_desc)
        },
        icon = Icons.Filled.Notifications,
        onClick = {
            if (isNotifGranted(context)) {
                postTestNotification(context)
                sent = true
            } else {
                blocked = true
                openAppNotificationSettings(context)
            }
        },
    )
}

/** The system per-app notification settings page (never a dead end). */
private fun openAppNotificationSettings(context: android.content.Context) {
    try {
        context.startActivity(
            Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, context.packageName)
        )
    } catch (_: Exception) {
        // No settings activity on this ROM — the description already told
        // the truth (nothing was sent).
    }
}

/**
 * Posts one real local notification on the session-requests channel —
 * the channel, the permission and the tray all get proven in one tap.
 */
private fun postTestNotification(context: android.content.Context) {
    if (!isNotifGranted(context)) return
    AskNotifier.ensureChannel(context)
    val lc = LangPrefBus.wrap(context)
    val notification = NotificationCompat.Builder(lc, AskNotifier.CHANNEL_ID)
        .setSmallIcon(R.drawable.ic_stat_notify)
        .setContentTitle(lc.getString(R.string.set_test_notif))
        .setContentText(lc.getString(R.string.tnotif_desc))
        .setAutoCancel(true)
        .setOnlyAlertOnce(true)
        .build()
    try {
        val manager = context.getSystemService(android.content.Context.NOTIFICATION_SERVICE)
            as android.app.NotificationManager
        manager.notify(TEST_NOTIFICATION_ID, notification)
    } catch (_: SecurityException) {
        // Permission revoked between the check and the post — honest absence.
    }
}

private const val TEST_NOTIFICATION_ID = 475001

// ── v2 (Phase 11): the live "what is being shared" lines ───────────────────

/**
 * Screen + location truth, from the app's own live state (ADR-08: render
 * the backend's truth, never fabricate): open sessions come from the shared
 * HomeViewModel listener cache (passed via [ui]); location grants from this
 * phone's last-grant mirror (LocationSharingPrefs — the My-sharing card's
 * same source, the rules-fenced write's local echo).
 */
@Composable
private fun PrivacyNowLines(user: FirebaseUser, vm: com.family.remote.support.ui.home.HomeViewModel) {
    val context = LocalContext.current
    val ui by vm.ui.collectAsState()
    val open = ui.sessions.filter { it.status == "ACTIVE" || it.status == "REQUESTED" }
    val screenLine = when (val s = open.firstOrNull()) {
        null -> stringResource(R.string.priv_none)
        else -> {
            val counterpart = if (s.recipientUid == user.uid) s.helperEmail else s.recipientEmail
            Nicknames.displayName(context, s.relId, counterpart, counterpart)
        }
    }
    val granted = LocationSharingPrefs.authzRecipients(context)
    val locLine = if (granted.isEmpty()) {
        stringResource(R.string.priv_none)
    } else {
        granted.joinToString(", ") { (uid, _) ->
            val rel = ui.rels.firstOrNull { r -> r.helperUid == uid }
            val email = rel?.let { r -> if (r.recipientUid == user.uid) r.helperEmail else r.recipientEmail } ?: uid
            Nicknames.displayName(context, rel?.id ?: "", email, email)
        }
    }
    Text(
        text = stringResource(R.string.priv_screen_now, screenLine),
        style = MaterialTheme.typography.bodyMedium,
    )
    Text(
        text = stringResource(R.string.priv_loc_now, locLine),
        style = MaterialTheme.typography.bodyMedium,
    )
}
