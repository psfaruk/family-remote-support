package com.family.remote.support

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import com.family.remote.support.ui.LocalBrandColors
import com.family.remote.support.ui.components.AppIcons
import com.family.remote.support.ui.components.ConnectionTone
import com.family.remote.support.ui.components.PastelCircleIcon
import com.family.remote.support.ui.components.PermissionStatusPill
import com.family.remote.support.ui.components.PrimaryPillButton
import com.family.remote.support.ui.components.SecondaryPillButton
import com.family.remote.support.ui.components.TransparencyDisclosureCard
import com.family.remote.support.ui.components.WhiteCard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

// ═══════════════════════════════════════════════════════════════════════
// v0.9.5 — PERMISSION WIZARD + the shared Bengali guide for the Remote-
// assist accessibility setup.
//
// The Owner asked: "যখন অ্যাপ ইনস্টল বা ওপেন করবে, তখন সকল পারমিশন দিয়ে
// ইনস্টল করতে হবে।" Android cannot grant runtime permissions at install
// time (security model), but this wizard is the closest honest equivalent:
// the FIRST time the app opens it walks the user through every permission
// the app can ever need, with live ✓/⬜ status per item, plain-Bengali
// instructions, and an automatic re-check when they come back from
// Settings. It is reachable any time from the Permissions card.
//
// Screen-capture consent is deliberately NOT here — Android requires the
// per-session projection dialog (that gate cannot and should not be
// pre-granted); the wizard says so explicitly.
// ═══════════════════════════════════════════════════════════════════════

private const val WIZARD_PREFS = "permission_wizard"
private const val WIZARD_DONE_KEY = "wizard_done_v1"

fun isPermissionWizardDone(context: Context): Boolean =
    context.getSharedPreferences(WIZARD_PREFS, Context.MODE_PRIVATE)
        .getBoolean(WIZARD_DONE_KEY, false)

fun markPermissionWizardDone(context: Context) {
    context.getSharedPreferences(WIZARD_PREFS, Context.MODE_PRIVATE)
        .edit().putBoolean(WIZARD_DONE_KEY, true).apply()
}

/** Live status of everything the wizard tracks. */
data class PermChecklist(
    val notifications: Boolean,
    val camera: Boolean,
    val assist: Boolean,
    val battery: Boolean
) {
    val doneCount: Int get() = listOf(notifications, camera, assist, battery).count { it }
    val allDone: Boolean get() = doneCount == 4
    // v0.27.0 (Phase 19.1): localized names via resources (was missingNamesBn()).
    fun missingNames(context: Context): String {
        val out = mutableListOf<String>()
        if (!notifications) out.add(context.getString(R.string.pw_perm_notif))
        if (!camera) out.add(context.getString(R.string.pw_perm_camera))
        if (!assist) out.add(context.getString(R.string.pw_perm_assist))
        if (!battery) out.add(context.getString(R.string.pw_perm_battery))
        return out.joinToString(" · ")
    }
}

/**
 * v0.37.0 (dedupe wave) — ONE POST_NOTIFICATIONS granted check (was 5
 * copies: readPermChecklist below, SettingsTab's test probe + toggle
 * state/poll, and the notifier's own gate). Pre-TIRAMISU (< 33) devices
 * have no runtime notification permission — granted by definition.
 */
fun isNotifGranted(context: Context): Boolean =
    Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
        ContextCompat.checkSelfPermission(
            context, Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED

/** Reads the current permission state (cheap — safe to poll). */
fun readPermChecklist(context: Context): PermChecklist {
    // v0.37.0 (dedupe wave) — the shared granted check (was an inline copy).
    val notifications = isNotifGranted(context)
    val camera = ContextCompat.checkSelfPermission(
        context, Manifest.permission.CAMERA
    ) == PackageManager.PERMISSION_GRANTED
    val assist = AssistSetup.isAssistEnabled(context)
    val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
    val battery = pm.isIgnoringBatteryOptimizations(context.packageName)
    return PermChecklist(notifications, camera, assist, battery)
}

/** Battery-optimization exemption: heartbeats + session alerts stay timely. */
@SuppressLint("BatteryLife")
fun requestBatteryExemption(context: Context) {
    val specific = Intent(
        Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
        Uri.parse("package:${context.packageName}")
    )
    val general = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
    val activity = context.unwrapActivitySafely()
    if (activity != null) {
        try {
            activity.startActivity(specific)
            return
        } catch (_: Exception) {
        }
        try {
            activity.startActivity(general)
        } catch (_: Exception) {
        }
    } else {
        try {
            context.startActivity(specific.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return
        } catch (_: Exception) {
        }
        try {
            context.startActivity(general.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: Exception) {
        }
    }
}

private tailrec fun Context.unwrapActivitySafely(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.unwrapActivitySafely()
    else -> null
}

/**
 * v0.9.5 — the SHARED Bengali step-by-step guide shown before opening
 * system accessibility settings.
 */
@Composable
fun AssistSetupGuide(onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val brand = LocalBrandColors.current
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        WhiteCard(
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    PastelCircleIcon(
                        icon = AppIcons.Accessibility,
                        bgColor = brand.blueBg,
                        iconTint = brand.blueFg,
                        size = 44.dp,
                        iconSize = 22.dp,
                    )
                    Text(
                        text = stringResource(R.string.pw_guide_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f),
                    )
                }
                Text(
                    text = stringResource(R.string.pw_guide_intro),
                    style = MaterialTheme.typography.bodyMedium
                )
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, brand.cardBorder),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(12.dp),
                    ) {
                        GuideStep(
                            num = stringResource(R.string.pw_step_1),
                            text = stringResource(R.string.pw_guide_step1_text)
                        )
                        GuideStep(
                            num = stringResource(R.string.pw_step_2),
                            text = stringResource(R.string.pw_guide_step2_text)
                        )
                        GuideStep(
                            num = stringResource(R.string.pw_step_3),
                            text = stringResource(R.string.pw_guide_step3_text)
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = stringResource(R.string.pw_guide_warning),
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(12.dp)
                    )
                }
                Text(
                    text = stringResource(R.string.pw_guide_privacy),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                PrimaryPillButton(
                    text = stringResource(R.string.pw_open_settings),
                    onClick = {
                        onDismiss()
                        AssistSetup.openAssistSettings(ctx)
                    },
                )
                SecondaryPillButton(
                    text = stringResource(R.string.pw_later),
                    onClick = onDismiss,
                )
            }
        }
    }
}

@Composable
private fun GuideStep(num: String, text: String) {
    val brand = LocalBrandColors.current
    Row(
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(26.dp)
                .background(brand.blueBg, CircleShape),
        ) {
            Text(
                text = num,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = brand.blueFg,
            )
        }
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f),
        )
    }
}

/**
 * v0.9.5 — the permission wizard itself: a full-screen checklist with live
 * state. Auto re-checks whenever the user returns from a Settings page.
 */
@Composable
fun PermissionWizard(
    visible: Boolean,
    onDismiss: () -> Unit
) {
    if (!visible) return
    val ctx = LocalContext.current
    val brand = LocalBrandColors.current
    var st by remember { mutableStateOf(readPermChecklist(ctx)) }
    var showAssistGuide by remember { mutableStateOf(false) }

    // Live refresh while open (covers return from Settings + switch flips).
    LaunchedEffect(Unit) {
        while (true) {
            st = withContext(Dispatchers.IO) { readPermChecklist(ctx) }
            delay(1500)
        }
    }

    val notifLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { st = readPermChecklist(ctx) }
    val camLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { st = readPermChecklist(ctx) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        WhiteCard(
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    PastelCircleIcon(
                        icon = AppIcons.ShieldCheck,
                        bgColor = brand.blueBg,
                        iconTint = brand.blueFg,
                        size = 44.dp,
                        iconSize = 22.dp,
                    )
                    Text(
                        text = stringResource(R.string.pw_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f),
                    )
                }
                LinearProgressIndicator(
                    progress = { st.doneCount / 4f },
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(CircleShape),
                )
                Text(
                    text = stringResource(R.string.pw_intro),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (st.allDone) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = brand.greenBg,
                        border = BorderStroke(1.dp, brand.greenFg.copy(alpha = 0.28f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CheckCircle,
                                contentDescription = null,
                                tint = brand.greenFg,
                                modifier = Modifier.size(22.dp)
                            )
                            Text(
                                text = stringResource(R.string.pw_all_done),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold,
                                color = brand.greenFg
                            )
                        }
                    }
                } else {
                    Text(
                        text = stringResource(R.string.pw_progress, st.doneCount, st.missingNames(ctx)),
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = brand.amberFg,
                    )
                }

                PermRow(
                    step = stringResource(R.string.pw_step_1),
                    title = stringResource(R.string.pw_perm_notif),
                    desc = stringResource(R.string.pw_perm_notif_desc),
                    done = st.notifications,
                    actionLabel = stringResource(R.string.pw_allow_btn),
                    onAction = {
                        if (Build.VERSION.SDK_INT >= 33) {
                            notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    }
                )
                PermRow(
                    step = stringResource(R.string.pw_step_2),
                    title = stringResource(R.string.pw_perm_camera),
                    desc = stringResource(R.string.pw_perm_camera_desc),
                    done = st.camera,
                    actionLabel = stringResource(R.string.pw_allow_btn),
                    onAction = { camLauncher.launch(Manifest.permission.CAMERA) }
                )
                PermRow(
                    step = stringResource(R.string.pw_step_3),
                    title = stringResource(R.string.pw_perm_assist_title),
                    desc = stringResource(R.string.pw_perm_assist_desc),
                    done = st.assist,
                    actionLabel = stringResource(R.string.pw_setup_open_btn),
                    onAction = { showAssistGuide = true }
                )
                PermRow(
                    step = stringResource(R.string.pw_step_4),
                    title = stringResource(R.string.pw_perm_battery),
                    desc = stringResource(R.string.pw_perm_battery_desc),
                    done = st.battery,
                    actionLabel = stringResource(R.string.pw_allow_btn),
                    onAction = { requestBatteryExemption(ctx) }
                )

                TransparencyDisclosureCard(
                    title = stringResource(R.string.pw_screen_share_note),
                    tone = ConnectionTone.BLUE,
                    note = stringResource(R.string.trans_no_hidden_access),
                    badges = {
                        PermissionStatusPill(
                            label = stringResource(R.string.trans_screen_capture_note),
                            icon = AppIcons.ShieldCheck,
                            tone = ConnectionTone.BLUE,
                        )
                        PermissionStatusPill(
                            label = stringResource(
                                if (st.notifications) R.string.trans_perm_notif_on else R.string.trans_perm_notif_off,
                            ),
                            icon = Icons.Filled.Notifications,
                            tone = if (st.notifications) ConnectionTone.GREEN else ConnectionTone.AMBER,
                        )
                    },
                )

                HorizontalDivider(color = brand.cardBorder)

                if (st.allDone) {
                    PrimaryPillButton(
                        text = stringResource(R.string.pw_done_btn),
                        onClick = onDismiss,
                    )
                } else {
                    SecondaryPillButton(
                        text = stringResource(R.string.pw_later),
                        onClick = onDismiss,
                    )
                }
            }
        }
    }
    if (showAssistGuide) {
        AssistSetupGuide(onDismiss = { showAssistGuide = false })
    }
}

@Composable
private fun PermRow(
    step: String,
    title: String,
    desc: String,
    done: Boolean,
    actionLabel: String,
    onAction: () -> Unit
) {
    val brand = LocalBrandColors.current
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = if (done) brand.greenBg.copy(alpha = 0.55f) else brand.slateBg.copy(alpha = 0.6f),
        border = BorderStroke(
            width = 1.dp,
            color = if (done) brand.greenFg.copy(alpha = 0.25f) else brand.cardBorder,
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val doneWord = stringResource(R.string.cd_done)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .background(
                            color = if (done) brand.greenBg else brand.blueBg,
                            shape = CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (done) {
                        Text(
                            text = "✓",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = brand.greenFg,
                            modifier = Modifier.semantics {
                                contentDescription = doneWord
                            }
                        )
                    } else {
                        Text(
                            text = step,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = brand.blueFg
                        )
                    }
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                PermissionStatusPill(
                    label = if (done) stringResource(R.string.pw_status_done) else stringResource(R.string.pw_status_pending),
                    icon = if (done) Icons.Filled.CheckCircle else Icons.Filled.Warning,
                    tone = if (done) ConnectionTone.GREEN else ConnectionTone.AMBER,
                )
            }
            Text(
                text = desc,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (!done) {
                SecondaryPillButton(
                    text = actionLabel,
                    onClick = onAction,
                )
            }
        }
    }
}
