package com.family.remote.support.ui.add

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.family.remote.support.AssistSetupGuide
import com.family.remote.support.PermissionWizard
import com.family.remote.support.R
import com.family.remote.support.hasAnyLocationPermission
import com.family.remote.support.readPermChecklist
import com.family.remote.support.requestBatteryExemption
import com.family.remote.support.ui.LocalBrandColors
import com.family.remote.support.ui.components.AppIcons
import com.family.remote.support.ui.components.PastelCircleIcon
import com.family.remote.support.ui.components.SecondaryPillButton
import com.family.remote.support.ui.components.WhiteCard

/**
 * ui/add/PermissionsScreen.kt — Reference Image 1 "Permission Center".
 * Lists Notifications, Camera, Location, Accessibility, and Battery Optimization
 * with pastel icons, live status pills (Granted ✓ vs Allow), plus an optional
 * guided step-by-step setup wizard trigger.
 */
@Composable
fun PermissionsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val brand = LocalBrandColors.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var perms by remember { mutableStateOf(readPermChecklist(context)) }
    var locGranted by remember { mutableStateOf(hasAnyLocationPermission(context)) }
    var wizardOpen by rememberSaveable { mutableStateOf(false) }
    var guideOpen by rememberSaveable { mutableStateOf(false) }

    fun refreshState() {
        perms = readPermChecklist(context)
        locGranted = hasAnyLocationPermission(context)
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) refreshState()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val notifLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        refreshState()
        if (!granted) openAppNotificationSettings(context)
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        refreshState()
        if (!granted) openAppDetailsSettings(context)
    }

    val locationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        refreshState()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = stringResource(R.string.perm_center_heading),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 6.dp),
        )

        PermissionItemCard(
            icon = Icons.Filled.Notifications,
            bgColor = brand.amberBg,
            fgColor = brand.amberFg,
            title = stringResource(R.string.pw_perm_notif),
            subtitle = stringResource(R.string.perm_notif_sub),
            granted = perms.notifications,
            onAction = {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !perms.notifications) {
                    notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    openAppNotificationSettings(context)
                }
            },
        )

        PermissionItemCard(
            icon = AppIcons.Camera,
            bgColor = brand.purpleBg,
            fgColor = brand.purpleFg,
            title = stringResource(R.string.pw_perm_camera),
            subtitle = stringResource(R.string.perm_camera_sub),
            granted = perms.camera,
            onAction = {
                if (!perms.camera) {
                    cameraLauncher.launch(Manifest.permission.CAMERA)
                } else {
                    openAppDetailsSettings(context)
                }
            },
        )

        PermissionItemCard(
            icon = Icons.Filled.LocationOn,
            bgColor = brand.greenBg,
            fgColor = brand.greenFg,
            title = stringResource(R.string.perm_location_title),
            subtitle = stringResource(R.string.perm_location_sub),
            granted = locGranted,
            onAction = {
                if (!locGranted) {
                    locationLauncher.launch(
                        arrayOf(
                            Manifest.permission.ACCESS_FINE_LOCATION,
                            Manifest.permission.ACCESS_COARSE_LOCATION,
                        )
                    )
                } else {
                    openAppDetailsSettings(context)
                }
            },
        )

        PermissionItemCard(
            icon = AppIcons.Accessibility,
            bgColor = brand.purpleBg,
            fgColor = brand.purpleFg,
            title = stringResource(R.string.perm_access_title),
            subtitle = stringResource(R.string.perm_access_sub),
            granted = perms.assist,
            onAction = { guideOpen = true },
        )

        PermissionItemCard(
            icon = AppIcons.BatteryBolt,
            bgColor = brand.blueBg,
            fgColor = brand.blueFg,
            title = stringResource(R.string.perm_battery_title),
            subtitle = stringResource(R.string.perm_battery_sub),
            granted = perms.battery,
            onAction = { requestBatteryExemption(context) },
        )

        Spacer(Modifier.height(4.dp))

        // Bottom soft-blue shield note banner
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = brand.blueBg,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            ) {
                Icon(
                    imageVector = AppIcons.ShieldCheck,
                    contentDescription = null,
                    tint = brand.blueFg,
                    modifier = Modifier.size(30.dp),
                )
                Text(
                    text = stringResource(R.string.perm_footer_note),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }

        SecondaryPillButton(
            text = stringResource(R.string.btn_setup),
            onClick = { wizardOpen = true },
            modifier = Modifier
                .padding(top = 4.dp)
                .testTag("permissions_open_wizard_button"),
        )

        Spacer(Modifier.height(8.dp))
    }

    if (guideOpen) {
        AssistSetupGuide(
            onDismiss = {
                guideOpen = false
                refreshState()
            },
        )
    }

    if (wizardOpen) {
        PermissionWizard(
            visible = true,
            onDismiss = {
                wizardOpen = false
                refreshState()
            },
        )
    }
}

@Composable
private fun PermissionItemCard(
    icon: ImageVector,
    bgColor: Color,
    fgColor: Color,
    title: String,
    subtitle: String,
    granted: Boolean,
    onAction: () -> Unit,
) {
    val brand = LocalBrandColors.current
    WhiteCard(shape = RoundedCornerShape(22.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp),
        ) {
            PastelCircleIcon(
                icon = icon,
                bgColor = bgColor,
                iconTint = fgColor,
                size = 46.dp,
                iconSize = 23.dp,
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (granted) {
                Surface(
                    shape = CircleShape,
                    color = brand.greenBg,
                    border = BorderStroke(1.dp, brand.greenFg.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .clip(CircleShape)
                        .heightIn(min = 48.dp)
                        .clickable(role = Role.Button, onClick = onAction),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.perm_granted_pill),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = brand.greenFg,
                        )
                        Icon(
                            imageVector = Icons.Filled.CheckCircle,
                            contentDescription = null,
                            tint = brand.greenFg,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            } else {
                Surface(
                    shape = CircleShape,
                    color = brand.blueBg,
                    border = BorderStroke(1.dp, brand.blueFg.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .clip(CircleShape)
                        .heightIn(min = 48.dp)
                        .clickable(role = Role.Button, onClick = onAction),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.perm_allow_pill),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = brand.blueFg,
                        )
                    }
                }
            }
        }
    }
}

private tailrec fun Context.unwrapActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.unwrapActivity()
    else -> null
}

private fun openAppNotificationSettings(context: Context) {
    try {
        val activity = context.unwrapActivity()
        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        if (activity == null) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        (activity ?: context).startActivity(intent)
    } catch (_: Exception) {
        openAppDetailsSettings(context)
    }
}

private fun openAppDetailsSettings(context: Context) {
    try {
        val activity = context.unwrapActivity()
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.parse("package:${context.packageName}"),
        )
        if (activity == null) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        (activity ?: context).startActivity(intent)
    } catch (_: Exception) {
    }
}
