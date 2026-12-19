package com.family.remote.support.ui.settings

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.family.remote.support.AskNotifier
import com.family.remote.support.BuildConfig
import com.family.remote.support.CrashJournal
import com.family.remote.support.DeletionRepo
import com.family.remote.support.LocationSharingPrefs
import com.family.remote.support.Nicknames
import com.family.remote.support.R
import com.family.remote.support.UserIdentity
import com.family.remote.support.isNotifGranted
import com.family.remote.support.readPermChecklist
import com.family.remote.support.stopLocationSharing
import com.family.remote.support.ui.DensityPrefBus
import com.family.remote.support.ui.LangPrefBus
import com.family.remote.support.ui.LocalBrandColors
import com.family.remote.support.ui.ThemePrefBus
import com.family.remote.support.ui.components.AppIcons
import com.family.remote.support.ui.components.ConnectionTone
import com.family.remote.support.ui.components.DetailRow
import com.family.remote.support.ui.components.PermissionStatusPill
import com.family.remote.support.ui.components.SecondaryPillButton
import com.family.remote.support.ui.components.SettingsTile
import com.family.remote.support.ui.components.TransparencyDisclosureCard
import com.family.remote.support.ui.components.WhiteCard
import com.family.remote.support.ui.components.WideOutlinedButton
import com.family.remote.support.ui.home.HomeViewModel
import com.family.remote.support.ui.nav.AppRoutes
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.UserProfileChangeRequest
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

/**
 * ui/settings/SettingsTab.kt — Reference Image 8 Settings screen.
 * Top Profile Card + single divider-separated 10-row menu card +
 * red-outlined Logout pill button. Every row opens a real backing dialog
 * or route (zero dead ends).
 */
@Composable
fun SettingsTab(
    user: FirebaseUser?,
    homeVm: HomeViewModel,
    onOpenRoute: (String) -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val brand = LocalBrandColors.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var perms by remember { mutableStateOf(readPermChecklist(context)) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) perms = readPermChecklist(context)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var savedDisplayName by remember(user?.uid) {
        mutableStateOf<String?>(UserIdentity.getLocalUsername(context))
    }
    val currentLangTag by LangPrefBus.tag.collectAsState()
    val themeMode by ThemePrefBus.mode.collectAsState()
    var crashReport by remember { mutableStateOf(CrashJournal.report(context)) }

    var accountOpen by remember { mutableStateOf(false) }
    var privacyOpen by remember { mutableStateOf(false) }
    var rulesOpen by remember { mutableStateOf(false) }
    var notifOpen by remember { mutableStateOf(false) }
    var assistOpen by remember { mutableStateOf(false) }
    var locationOpen by remember { mutableStateOf(false) }
    var langOpen by remember { mutableStateOf(false) }
    var themeOpen by remember { mutableStateOf(false) }
    var helpOpen by remember { mutableStateOf(false) }
    var aboutOpen by remember { mutableStateOf(false) }
    var crashOpen by remember { mutableStateOf(false) }

    val displayName = (savedDisplayName ?: UserIdentity.getLocalUsername(context) ?: user?.displayName)
        ?.takeIf { it.isNotBlank() && !it.contains('@') }
        ?: stringResource(R.string.shell_member)
    val initialChar = displayName.firstOrNull()?.uppercaseChar()?.toString() ?: "F"

    val themeLabel = when (themeMode) {
        ThemePrefBus.Mode.SYSTEM -> stringResource(R.string.th_system)
        ThemePrefBus.Mode.LIGHT -> stringResource(R.string.th_light)
        ThemePrefBus.Mode.DARK -> stringResource(R.string.th_dark)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // ── Profile Header Card ──────────────────────────────────────────
        WhiteCard(shape = RoundedCornerShape(22.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = user != null, role = Role.Button) {
                        accountOpen = true
                    }
                    .padding(horizontal = 16.dp, vertical = 14.dp),
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(brand.blueBg),
                ) {
                    Text(
                        text = initialChar,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = brand.blueFg,
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (user == null) stringResource(R.string.home_not_signed_in) else displayName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (!user?.email.isNullOrBlank()) {
                        Text(
                            text = stringResource(
                                R.string.set_private_email_note,
                                UserIdentity.maskEmail(user?.email),
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        // ── 10-Row Menu Card (Image 8) ───────────────────────────────────
        WhiteCard(shape = RoundedCornerShape(22.dp)) {
            SettingsMenuRow(
                icon = Icons.Filled.Person,
                iconTint = brand.tealFg,
                title = stringResource(R.string.set_row_account),
                onClick = { accountOpen = true },
                modifier = Modifier.testTag("settings_edit_name_button"),
            )
            HorizontalDivider(color = brand.cardBorder)
            SettingsMenuRow(
                icon = AppIcons.ShieldCheck,
                iconTint = brand.blueFg,
                title = stringResource(R.string.set_row_privacy),
                onClick = { privacyOpen = true },
                modifier = Modifier.testTag("settings_privacy_tile"),
            )
            HorizontalDivider(color = brand.cardBorder)
            SettingsMenuRow(
                icon = AppIcons.ShieldCheck,
                iconTint = brand.blueFg,
                title = stringResource(R.string.set_row_permissions),
                trailingValue = if (!perms.allDone) "${perms.doneCount}/4" else null,
                onClick = { onOpenRoute(AppRoutes.ADD_PERMISSIONS) },
                modifier = Modifier.testTag("settings_permissions_tile"),
            )
            HorizontalDivider(color = brand.cardBorder)
            SettingsMenuRow(
                icon = Icons.Filled.Notifications,
                iconTint = brand.amberFg,
                title = stringResource(R.string.set_row_notifications),
                onClick = { notifOpen = true },
                modifier = Modifier.testTag("settings_test_notif_tile"),
            )
            HorizontalDivider(color = brand.cardBorder)
            SettingsMenuRow(
                icon = AppIcons.Headset,
                iconTint = brand.amberFg,
                title = stringResource(R.string.set_row_remote_assist),
                onClick = { assistOpen = true },
                modifier = Modifier.testTag("settings_density_tile"),
            )
            HorizontalDivider(color = brand.cardBorder)
            SettingsMenuRow(
                icon = Icons.Filled.LocationOn,
                iconTint = brand.tealFg,
                title = stringResource(R.string.set_row_location),
                onClick = { locationOpen = true },
            )
            HorizontalDivider(color = brand.cardBorder)
            SettingsMenuRow(
                icon = AppIcons.Globe,
                iconTint = brand.purpleFg,
                title = stringResource(R.string.set_row_language),
                trailingValue = LangPrefBus.languageNames[currentLangTag] ?: currentLangTag,
                onClick = { langOpen = true },
                modifier = Modifier.testTag("settings_language_tile"),
            )
            HorizontalDivider(color = brand.cardBorder)
            SettingsMenuRow(
                icon = AppIcons.Palette,
                iconTint = brand.purpleFg,
                title = stringResource(R.string.set_row_theme),
                trailingValue = themeLabel,
                onClick = { themeOpen = true },
            )
            HorizontalDivider(color = brand.cardBorder)
            SettingsMenuRow(
                icon = AppIcons.HelpCircle,
                iconTint = brand.indigoFg,
                title = stringResource(R.string.set_row_help),
                onClick = { helpOpen = true },
                modifier = Modifier.testTag("settings_rules_tile"),
            )
            HorizontalDivider(color = brand.cardBorder)
            SettingsMenuRow(
                icon = Icons.Filled.Info,
                iconTint = brand.blueFg,
                title = stringResource(R.string.set_row_about),
                onClick = { aboutOpen = true },
            )
        }

        // ── Red-Outlined Logout Pill ─────────────────────────────────────
        SecondaryPillButton(
            text = stringResource(R.string.set_logout),
            icon = AppIcons.Logout,
            danger = true,
            onClick = onSignOut,
            modifier = Modifier
                .padding(top = 2.dp)
                .testTag("settings_sign_out_button"),
        )
        Spacer(Modifier.height(8.dp))
    }

    // ── Backing Dialogs ──────────────────────────────────────────────────

    if (accountOpen) {
        AccountDialog(
            user = user,
            savedName = savedDisplayName,
            onSaved = { savedDisplayName = it },
            onDismiss = { accountOpen = false },
        )
    }

    if (privacyOpen) {
        AlertDialog(
            onDismissRequest = { privacyOpen = false },
            title = { Text(stringResource(R.string.priv_live_t)) },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .heightIn(max = 400.dp)
                        .verticalScroll(rememberScrollState()),
                ) {
                    if (user != null) PrivacyNowLines(user, homeVm)
                    Text(
                        text = stringResource(R.string.privacy_body),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { privacyOpen = false }) {
                    Text(stringResource(R.string.cmn_ok))
                }
            },
        )
    }

    if (notifOpen) {
        AlertDialog(
            onDismissRequest = { notifOpen = false },
            title = { Text(stringResource(R.string.set_row_notifications)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    TestNotifRow()
                    SettingsTile(
                        title = stringResource(R.string.set_open_sys_notif),
                        desc = stringResource(R.string.pw_perm_notif),
                        icon = Icons.Filled.Notifications,
                        onClick = { openAppNotificationSettings(context) },
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { notifOpen = false }) {
                    Text(stringResource(R.string.cmn_ok))
                }
            },
        )
    }

    if (assistOpen) {
        AlertDialog(
            onDismissRequest = { assistOpen = false },
            title = { Text(stringResource(R.string.set_row_remote_assist)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    DensitySection()
                    SettingsTile(
                        title = stringResource(R.string.ra_title),
                        desc = stringResource(R.string.ra_hero_sub),
                        icon = AppIcons.Headset,
                        onClick = {
                            assistOpen = false
                            onOpenRoute(AppRoutes.HOME_SESSIONS)
                        },
                    )
                    SettingsTile(
                        title = stringResource(R.string.perm_center_title),
                        desc = if (perms.allDone) stringResource(R.string.set_perm_alldone)
                        else stringResource(R.string.pw_progress, perms.doneCount, perms.missingNames(context)),
                        icon = AppIcons.ShieldCheck,
                        onClick = {
                            assistOpen = false
                            onOpenRoute(AppRoutes.ADD_PERMISSIONS)
                        },
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { assistOpen = false }) {
                    Text(stringResource(R.string.cmn_ok))
                }
            },
        )
    }

    if (locationOpen) {
        AlertDialog(
            onDismissRequest = { locationOpen = false },
            title = { Text(stringResource(R.string.set_row_location)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.set_loc_now),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    SettingsTile(
                        title = stringResource(R.string.set_open_loc_tab),
                        desc = stringResource(R.string.loc_share_title),
                        icon = Icons.Filled.LocationOn,
                        onClick = {
                            locationOpen = false
                            onOpenRoute(AppRoutes.TRACKING)
                        },
                    )
                    SettingsTile(
                        title = stringResource(R.string.place_my_title),
                        desc = stringResource(R.string.place_status),
                        icon = Icons.Filled.LocationOn,
                        onClick = {
                            locationOpen = false
                            onOpenRoute(AppRoutes.TRACKING_PLACES)
                        },
                    )
                    SettingsTile(
                        title = stringResource(R.string.loc_own_history_title),
                        desc = stringResource(R.string.loc_own_history_desc),
                        icon = AppIcons.History,
                        onClick = {
                            locationOpen = false
                            onOpenRoute(AppRoutes.trackingHistory("own"))
                        },
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { locationOpen = false }) {
                    Text(stringResource(R.string.cmn_ok))
                }
            },
        )
    }

    if (langOpen) {
        LanguagePickerDialog(onDismiss = { langOpen = false })
    }

    if (themeOpen) {
        AlertDialog(
            onDismissRequest = { themeOpen = false },
            title = { Text(stringResource(R.string.set_row_theme)) },
            text = { ThemeSection() },
            confirmButton = {
                TextButton(onClick = { themeOpen = false }) {
                    Text(stringResource(R.string.cmn_ok))
                }
            },
        )
    }

    if (helpOpen) {
        AlertDialog(
            onDismissRequest = { helpOpen = false },
            title = { Text(stringResource(R.string.set_row_help)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SettingsTile(
                        title = stringResource(R.string.set_rules),
                        desc = stringResource(R.string.set_rules_sub),
                        icon = Icons.Filled.Info,
                        onClick = {
                            helpOpen = false
                            rulesOpen = true
                        },
                    )
                    if (crashReport != null) {
                        SettingsTile(
                            title = stringResource(R.string.crash_title),
                            desc = stringResource(R.string.crash_sub),
                            icon = Icons.Filled.Warning,
                            onClick = {
                                helpOpen = false
                                crashOpen = true
                            },
                            modifier = Modifier.testTag("settings_crash_tile"),
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { helpOpen = false }) {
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

    if (aboutOpen) {
        AlertDialog(
            onDismissRequest = { aboutOpen = false },
            title = { Text(stringResource(R.string.set_row_about)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    DetailRow(
                        label = stringResource(R.string.set_version),
                        value = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                    )
                    Text(
                        text = stringResource(R.string.privacy_body),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { aboutOpen = false }) {
                    Text(stringResource(R.string.cmn_ok))
                }
            },
        )
    }

    if (crashOpen && crashReport != null) {
        AlertDialog(
            onDismissRequest = { crashOpen = false },
            title = { Text(stringResource(R.string.crash_title)) },
            text = {
                Text(
                    text = crashReport ?: "",
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier
                        .heightIn(max = 360.dp)
                        .verticalScroll(rememberScrollState()),
                )
            },
            confirmButton = {
                @OptIn(ExperimentalLayoutApi::class)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    TextButton(
                        onClick = { CrashJournal.share(context) },
                        modifier = Modifier.testTag("settings_crash_share_button"),
                    ) {
                        Text(stringResource(R.string.crash_share))
                    }
                    TextButton(
                        onClick = {
                            CrashJournal.clear(context)
                            crashReport = null
                            crashOpen = false
                        },
                        modifier = Modifier.testTag("settings_crash_clear_button"),
                    ) {
                        Text(
                            text = stringResource(R.string.crash_clear),
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                    TextButton(onClick = { crashOpen = false }) {
                        Text(stringResource(R.string.cmn_ok))
                    }
                }
            },
        )
    }
}

@Composable
private fun SettingsMenuRow(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    modifier: Modifier = Modifier,
    trailingValue: String? = null,
    onClick: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 54.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(24.dp),
        )
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (trailingValue != null) {
            Text(
                text = trailingValue,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun AccountDialog(
    user: FirebaseUser?,
    savedName: String?,
    onSaved: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.set_row_account)) },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                if (user == null) {
                    Text(stringResource(R.string.home_not_signed_in))
                } else {
                    ProfileRow(user, savedName)
                    EditNameSection(user = user, onSaved = onSaved)
                    DeletionSection(user)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cmn_ok))
            }
        },
    )
}

@Composable
private fun DeletionSection(user: FirebaseUser) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var open by remember { mutableStateOf(false) }
    var typed by remember { mutableStateOf("") }
    var pendingUntil by remember { mutableStateOf<Long?>(null) }
    var note by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }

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
            modifier = Modifier
                .fillMaxWidth()
                .testTag("settings_cancel_deletion_button"),
        )
    } else {
        SettingsTile(
            title = stringResource(R.string.del_account_title),
            desc = stringResource(R.string.del_desc),
            icon = Icons.Filled.Delete,
            danger = true,
            onClick = { open = true },
            modifier = Modifier.testTag("settings_delete_account_tile"),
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
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surface,
            ) {
                Column(Modifier.padding(20.dp)) {
                    Text(
                        text = stringResource(R.string.del_account_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                    Spacer(Modifier.heightIn(min = 8.dp))
                    Text(
                        text = stringResource(R.string.del_desc),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Spacer(Modifier.heightIn(min = 12.dp))
                    OutlinedTextField(
                        value = typed,
                        onValueChange = { typed = it },
                        label = { Text(stringResource(R.string.del_typed_hint)) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_delete_typed_input"),
                    )
                    Spacer(Modifier.heightIn(min = 12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = { open = false; typed = "" }) {
                            Text(stringResource(R.string.set_cancel))
                        }
                        TextButton(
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
                            modifier = Modifier.testTag("settings_delete_confirm_button"),
                        ) {
                            Text(
                                text = stringResource(R.string.del_account_title),
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProfileRow(user: FirebaseUser, savedName: String?) {
    val context = LocalContext.current
    val name = (savedName ?: UserIdentity.getLocalUsername(context) ?: user.displayName)
        ?.takeIf { it.isNotBlank() && !it.contains('@') }
        ?: stringResource(R.string.shell_member)
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(text = name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        Text(
            text = stringResource(
                R.string.set_private_email_note,
                UserIdentity.maskEmail(user.email),
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = stringResource(R.string.set_username_privacy_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.primary,
        )
    }
}

@Composable
private fun EditNameSection(
    user: FirebaseUser,
    onSaved: (String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var open by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }

    WideOutlinedButton(
        text = stringResource(R.string.set_edit_name),
        onClick = { open = true },
    )

    if (open) {
        EditNameDialog(
            initial = UserIdentity.getLocalUsername(context)
                ?: user.displayName?.takeIf { !it.contains('@') }
                ?: "",
            saving = saving,
            onSave = { newName ->
                saving = true
                scope.launch {
                    try {
                        val saved = UserIdentity.saveUsername(context, user, newName)
                        onSaved(saved)
                        saving = false
                        open = false
                    } catch (_: Exception) {
                        saving = false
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
private fun DensitySection() {
    val context = LocalContext.current
    val tier by DensityPrefBus.tier.collectAsState()
    val isSenior = tier == DensityPrefBus.Tier.SENIOR

    SettingsTile(
        title = stringResource(R.string.set_large_layout),
        desc = stringResource(R.string.set_large_layout_d),
        icon = AppIcons.Headset,
        onClick = {
            DensityPrefBus.persist(
                context,
                if (isSenior) DensityPrefBus.Tier.STANDARD else DensityPrefBus.Tier.SENIOR,
            )
        },
        trailing = {
            Switch(
                checked = isSenior,
                onCheckedChange = { checked ->
                    DensityPrefBus.persist(
                        context,
                        if (checked) DensityPrefBus.Tier.SENIOR else DensityPrefBus.Tier.STANDARD,
                    )
                },
                modifier = Modifier.testTag("settings_density_switch"),
            )
        },
    )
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
            .heightIn(min = 48.dp)
            .clickable(onClick = onSelect)
            .padding(vertical = 4.dp),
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

@Composable
private fun LanguagePickerDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val currentTag by LangPrefBus.tag.collectAsState()

    AlertDialog(
        onDismissRequest = onDismiss,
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
                            .heightIn(min = 48.dp)
                            .clickable(
                                role = Role.RadioButton,
                                onClick = {
                                    LangPrefBus.persist(context, tag)
                                    onDismiss()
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
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cmn_ok))
            }
        },
    )
}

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

private fun openAppNotificationSettings(context: Context) {
    val intent = Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
        .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, context.packageName)
    val activity = context.unwrapActivity()
    if (activity != null) {
        try {
            activity.startActivity(intent)
        } catch (_: Exception) {
        }
    } else {
        try {
            context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: Exception) {
        }
    }
}

private tailrec fun Context.unwrapActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.unwrapActivity()
    else -> null
}

private fun postTestNotification(context: Context) {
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
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE)
            as android.app.NotificationManager
        manager.notify(TEST_NOTIFICATION_ID, notification)
    } catch (_: SecurityException) {
    }
}

private const val TEST_NOTIFICATION_ID = 475001

@Composable
private fun PrivacyNowLines(user: FirebaseUser, vm: HomeViewModel) {
    val context = LocalContext.current
    val ui by vm.ui.collectAsState()
    var sharingNow by remember { mutableStateOf(LocationSharingPrefs.isSharingEnabled(context)) }
    val notifOn = remember { isNotifGranted(context) }

    val memberFallback = stringResource(R.string.shell_member)
    val open = ui.sessions.filter { it.status == "ACTIVE" || it.status == "REQUESTED" }
    val screenLine = when (val s = open.firstOrNull()) {
        null -> stringResource(R.string.priv_none)
        else -> {
            val counterpart = if (s.recipientUid == user.uid) s.helperEmail else s.recipientEmail
            Nicknames.displayName(
                context,
                s.relId,
                counterpart,
                memberFallback,
                s.recipientDeviceModel,
            )
        }
    }
    val granted = LocationSharingPrefs.authzRecipients(context)
    val locLine = if (!sharingNow || granted.isEmpty()) {
        if (sharingNow) stringResource(R.string.loc_share_on) else stringResource(R.string.priv_none)
    } else {
        granted.joinToString(", ") { (uid, _) ->
            val rel = ui.rels.firstOrNull { r ->
                (r.helperUid == uid && r.recipientUid == user.uid) ||
                    (r.recipientUid == uid && r.helperUid == user.uid)
            }
            val email = rel?.let { r -> if (r.recipientUid == user.uid) r.helperEmail else r.recipientEmail } ?: ""
            Nicknames.displayName(
                context,
                rel?.id ?: "",
                email,
                memberFallback,
                rel?.recipientDeviceModel,
            )
        }
    }

    TransparencyDisclosureCard(
        title = stringResource(R.string.trans_title_live),
        tone = if (open.isNotEmpty() || sharingNow) ConnectionTone.GREEN else ConnectionTone.BLUE,
        note = stringResource(R.string.trans_no_hidden_access),
        badges = {
            PermissionStatusPill(
                label = stringResource(R.string.priv_screen_now, screenLine),
                icon = AppIcons.Smartphone,
                tone = if (open.isNotEmpty()) ConnectionTone.GREEN else ConnectionTone.SLATE,
            )
            PermissionStatusPill(
                label = stringResource(R.string.priv_loc_now, locLine),
                icon = Icons.Filled.LocationOn,
                tone = if (sharingNow) ConnectionTone.GREEN else ConnectionTone.SLATE,
            )
            PermissionStatusPill(
                label = stringResource(
                    if (notifOn) R.string.trans_perm_notif_on else R.string.trans_perm_notif_off,
                ),
                icon = Icons.Filled.Notifications,
                tone = if (notifOn) ConnectionTone.BLUE else ConnectionTone.AMBER,
            )
        },
        actions = if (sharingNow) {
            {
                SecondaryPillButton(
                    text = stringResource(R.string.trans_loc_stop_now),
                    danger = true,
                    onClick = {
                        LocationSharingPrefs.setSharingEnabled(context, false)
                        stopLocationSharing(context)
                        sharingNow = false
                    },
                )
            }
        } else {
            null
        },
    )
}
