package com.family.remote.support.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import com.family.remote.support.LocationSharingPrefs
import com.family.remote.support.Nicknames
import com.family.remote.support.R
import com.family.remote.support.RelationshipView
import com.family.remote.support.stopLocationSharing
import com.family.remote.support.ui.LocalBrandColors

enum class ConnectionTone { BLUE, GREEN, AMBER, SLATE }

data class PipelineNode(
    val label: String,
    val done: Boolean = false,
    val active: Boolean = false,
)

/**
 * Visualizes the two-phone environment ("This Phone" ⇄ "Other Phone"), direction of
 * request/sharing, and optional 3-step request/pairing pipeline inside a cohesive WhiteCard.
 */
@Composable
fun TwoPhoneConnectionCard(
    leftTitle: String,
    leftRole: String,
    rightTitle: String,
    rightRole: String,
    bridgeLabel: String,
    modifier: Modifier = Modifier,
    bridgeTone: ConnectionTone = ConnectionTone.BLUE,
    leftHighlight: Boolean = true,
    rightOnline: Boolean? = null,
    directionRight: Boolean = true,
    bidirectional: Boolean = false,
    pipelineSteps: List<PipelineNode> = emptyList(),
    footerNote: String? = null,
) {
    val brand = LocalBrandColors.current
    val (bridgeBg, bridgeFg) = when (bridgeTone) {
        ConnectionTone.GREEN -> brand.greenBg to brand.greenFg
        ConnectionTone.AMBER -> brand.amberBg to brand.amberFg
        ConnectionTone.SLATE -> brand.slateBg to brand.slateFg
        ConnectionTone.BLUE -> brand.blueBg to brand.blueFg
    }

    WhiteCard(
        shape = RoundedCornerShape(22.dp),
        borderColor = bridgeFg.copy(alpha = 0.25f),
        modifier = modifier,
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(14.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                PhoneEndpointBox(
                    title = leftTitle,
                    role = leftRole,
                    bg = if (leftHighlight) brand.blueBg else brand.slateBg,
                    fg = if (leftHighlight) brand.blueFg else brand.slateFg,
                    onlineDot = null,
                    modifier = Modifier.weight(1f),
                )

                // Directional Bridge
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.width(86.dp),
                ) {
                    Surface(
                        shape = CircleShape,
                        color = bridgeBg,
                        border = BorderStroke(1.dp, bridgeFg.copy(alpha = 0.35f)),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        ) {
                            Text(
                                text = when {
                                    bidirectional -> "⇄"
                                    directionRight -> "──▶"
                                    else -> "◀──"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = bridgeFg,
                            )
                        }
                    }
                    Text(
                        text = bridgeLabel,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = bridgeFg,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                PhoneEndpointBox(
                    title = rightTitle,
                    role = rightRole,
                    bg = if (!leftHighlight) brand.blueBg else brand.greenBg,
                    fg = if (!leftHighlight) brand.blueFg else brand.greenFg,
                    onlineDot = rightOnline,
                    modifier = Modifier.weight(1f),
                )
            }

            if (pipelineSteps.isNotEmpty()) {
                HorizontalDivider(color = brand.cardBorder)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    pipelineSteps.forEachIndexed { idx, step ->
                        val stepBg = when {
                            step.done -> brand.greenBg
                            step.active -> brand.blueBg
                            else -> brand.slateBg
                        }
                        val stepFg = when {
                            step.done -> brand.greenFg
                            step.active -> brand.blueFg
                            else -> brand.slateFg
                        }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = stepBg,
                            border = if (step.active) BorderStroke(1.dp, stepFg.copy(alpha = 0.45f)) else null,
                            modifier = Modifier.weight(1f),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 7.dp),
                            ) {
                                if (step.done) {
                                    Icon(
                                        imageVector = Icons.Filled.CheckCircle,
                                        contentDescription = null,
                                        tint = stepFg,
                                        modifier = Modifier.size(14.dp),
                                    )
                                    Spacer(Modifier.width(4.dp))
                                }
                                Text(
                                    text = step.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (step.active || step.done) FontWeight.Bold else FontWeight.Medium,
                                    color = stepFg,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        if (idx < pipelineSteps.lastIndex) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.outline,
                                modifier = Modifier.size(12.dp),
                            )
                        }
                    }
                }
            }

            if (!footerNote.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = footerNote,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun PhoneEndpointBox(
    title: String,
    role: String,
    bg: Color,
    fg: Color,
    onlineDot: Boolean?,
    modifier: Modifier = Modifier,
) {
    val brand = LocalBrandColors.current
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = bg.copy(alpha = 0.65f),
        border = BorderStroke(1.dp, fg.copy(alpha = 0.22f)),
        modifier = modifier,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
        ) {
            Box(contentAlignment = Alignment.TopEnd) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(36.dp)
                        .background(MaterialTheme.colorScheme.surface, CircleShape),
                ) {
                    Icon(
                        imageVector = AppIcons.Smartphone,
                        contentDescription = null,
                        tint = fg,
                        modifier = Modifier.size(20.dp),
                    )
                }
                if (onlineDot != null) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .background(
                                if (onlineDot) brand.onlineDot else brand.offlineDot,
                                CircleShape,
                            ),
                    )
                }
            }
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = role,
                style = MaterialTheme.typography.labelSmall,
                color = fg,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * Compact semantic status pill used in on-screen permission & activity disclosure panels.
 * Clickable badges automatically preserve the >= 48.dp touch target guideline.
 */
@Composable
fun PermissionStatusPill(
    label: String,
    icon: ImageVector,
    tone: ConnectionTone,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    val brand = LocalBrandColors.current
    val (bg, fg) = when (tone) {
        ConnectionTone.GREEN -> brand.greenBg to brand.greenFg
        ConnectionTone.AMBER -> brand.amberBg to brand.amberFg
        ConnectionTone.SLATE -> brand.slateBg to brand.slateFg
        ConnectionTone.BLUE -> brand.blueBg to brand.blueFg
    }
    Surface(
        shape = CircleShape,
        color = bg,
        border = BorderStroke(1.dp, fg.copy(alpha = 0.35f)),
        modifier = modifier
            .then(
                if (onClick != null) {
                    Modifier
                        .heightIn(min = 48.dp)
                        .clip(CircleShape)
                        .clickable(role = Role.Button, onClick = onClick)
                } else {
                    Modifier
                }
            ),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(15.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = fg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * Honest on-screen transparency card listing exactly what permissions or live sharing
 * channels are active right now, ensuring nothing runs silently or hidden.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TransparencyDisclosureCard(
    title: String,
    modifier: Modifier = Modifier,
    tone: ConnectionTone = ConnectionTone.BLUE,
    note: String? = null,
    badges: @Composable () -> Unit,
    actions: (@Composable () -> Unit)? = null,
) {
    val brand = LocalBrandColors.current
    val (bg, fg) = when (tone) {
        ConnectionTone.GREEN -> brand.greenBg to brand.greenFg
        ConnectionTone.AMBER -> brand.amberBg to brand.amberFg
        ConnectionTone.SLATE -> brand.slateBg to brand.slateFg
        ConnectionTone.BLUE -> brand.blueBg to brand.blueFg
    }

    WhiteCard(
        shape = RoundedCornerShape(20.dp),
        borderColor = fg.copy(alpha = 0.28f),
        modifier = modifier,
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(14.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                PastelCircleIcon(
                    icon = AppIcons.ShieldCheck,
                    bgColor = bg,
                    iconTint = fg,
                    size = 36.dp,
                    iconSize = 19.dp,
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                badges()
            }

            if (!note.isNullOrBlank()) {
                Text(
                    text = note,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (actions != null) {
                actions()
            }
        }
    }
}

/**
 * Prominent top-level disclosure banner shown whenever this phone is actively
 * sharing its live location. Prevents silent background sharing by surfacing
 * exact recipients, system-notification indicator, and a 1-tap Stop action.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LiveLocationDisclosureBanner(
    myUid: String,
    rels: List<RelationshipView>,
    modifier: Modifier = Modifier,
    onManageTracking: (() -> Unit)? = null,
    onStopped: () -> Unit = {},
) {
    val context = LocalContext.current
    val brand = LocalBrandColors.current
    if (!LocationSharingPrefs.isSharingEnabled(context)) return

    var stopConfirmOpen by remember { mutableStateOf(false) }

    val granted = LocationSharingPrefs.authzRecipients(context)
    val recipientNames = remember(granted, rels, myUid) {
        granted.map { (uid, _) ->
            val rel = rels.firstOrNull { r ->
                (r.helperUid == uid && r.recipientUid == myUid) ||
                    (r.recipientUid == uid && r.helperUid == myUid)
            }
            val email = rel?.let { r -> if (r.recipientUid == myUid) r.helperEmail else r.recipientEmail } ?: ""
            Nicknames.displayName(
                context,
                rel?.id ?: "",
                email,
                context.getString(R.string.shell_member),
                rel?.recipientDeviceModel,
            )
        }.distinct().joinToString(", ")
    }

    val scopeLabel = when (LocationSharingPrefs.scopeKind(context)) {
        LocationSharingPrefs.SCOPE_ONCE -> stringResource(R.string.scope_once)
        LocationSharingPrefs.SCOPE_TEMPORARY -> stringResource(R.string.scope_temp)
        LocationSharingPrefs.SCOPE_WITH_HISTORY -> stringResource(R.string.scope_with_history)
        else -> stringResource(R.string.scope_until_stop)
    }

    WhiteCard(
        shape = RoundedCornerShape(20.dp),
        borderColor = brand.greenFg.copy(alpha = 0.45f),
        modifier = modifier.testTag("live_location_disclosure_banner"),
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(14.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                PastelCircleIcon(
                    icon = Icons.Filled.LocationOn,
                    bgColor = brand.greenBg,
                    iconTint = brand.greenFg,
                    size = 40.dp,
                    iconSize = 22.dp,
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.trans_loc_active_banner),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = brand.greenFg,
                    )
                    if (recipientNames.isNotBlank()) {
                        Text(
                            text = stringResource(R.string.trans_loc_recipients_fmt, recipientNames),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                PermissionStatusPill(
                    label = stringResource(R.string.loc_scope_current, scopeLabel),
                    icon = Icons.Filled.LocationOn,
                    tone = ConnectionTone.GREEN,
                )
                PermissionStatusPill(
                    label = stringResource(R.string.trans_perm_notif_on),
                    icon = Icons.Filled.Notifications,
                    tone = ConnectionTone.BLUE,
                )
            }

            Text(
                text = stringResource(R.string.trans_loc_notif_bar),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                OutlinedButton(
                    onClick = { stopConfirmOpen = true },
                    shape = CircleShape,
                    border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.error),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = MaterialTheme.colorScheme.error,
                    ),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("disclosure_banner_stop_loc_button"),
                ) {
                    Text(
                        text = stringResource(R.string.trans_loc_stop_now),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (onManageTracking != null) {
                    OutlinedButton(
                        onClick = onManageTracking,
                        shape = CircleShape,
                        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.primary,
                        ),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("disclosure_banner_manage_loc_button"),
                    ) {
                        Text(
                            text = stringResource(R.string.trans_loc_manage),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }

    if (stopConfirmOpen) {
        AlertDialog(
            onDismissRequest = { stopConfirmOpen = false },
            title = { Text(stringResource(R.string.loc_stop_confirm_title)) },
            text = { Text(stringResource(R.string.loc_stop_confirm_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        LocationSharingPrefs.setSharingEnabled(context, false)
                        stopLocationSharing(context)
                        stopConfirmOpen = false
                        onStopped()
                    },
                ) {
                    Text(
                        text = stringResource(R.string.loc_share_stop),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { stopConfirmOpen = false }) {
                    Text(stringResource(R.string.set_cancel))
                }
            },
        )
    }
}
