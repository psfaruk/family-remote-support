package com.family.remote.support.ui.add

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.family.remote.support.R
import com.family.remote.support.ui.LocalBrandColors
import com.family.remote.support.ui.components.AppIcons
import com.family.remote.support.ui.components.ConnectionTone
import com.family.remote.support.ui.components.PastelCircleIcon
import com.family.remote.support.ui.components.PermissionStatusPill
import com.family.remote.support.ui.components.PipelineNode
import com.family.remote.support.ui.components.PrimaryPillButton
import com.family.remote.support.ui.components.TransparencyDisclosureCard
import com.family.remote.support.ui.components.TwoPhoneConnectionCard
import com.family.remote.support.ui.components.WhiteCard
import com.family.remote.support.ui.nav.AppRoutes

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PairingChooserScreen(
    onBack: () -> Unit,
    onOpenRoute: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val brand = LocalBrandColors.current

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        TwoPhoneConnectionCard(
            leftTitle = stringResource(R.string.conn_this_phone),
            leftRole = stringResource(R.string.conn_role_creator),
            rightTitle = stringResource(R.string.conn_partner_phone),
            rightRole = stringResource(R.string.conn_role_scanner),
            bridgeLabel = stringResource(R.string.conn_bridge_waiting),
            bridgeTone = ConnectionTone.BLUE,
            bidirectional = true,
            pipelineSteps = listOf(
                PipelineNode(stringResource(R.string.pipe_pair_create), active = true),
                PipelineNode(stringResource(R.string.pipe_pair_scan)),
                PipelineNode(stringResource(R.string.pipe_pair_done)),
            ),
            footerNote = stringResource(R.string.ph_role_hint),
        )

        PairingChoiceCard(
            icon = AppIcons.Smartphone,
            iconBg = brand.blueBg,
            iconFg = brand.blueFg,
            title = stringResource(R.string.ph_add_new_title),
            body = stringResource(R.string.ph_add_new_desc),
            tag = stringResource(R.string.ph_family_code_title),
            onClick = { onOpenRoute(AppRoutes.ADD_FAMILY) },
            modifier = Modifier.testTag("add_family_card"),
        )

        PairingChoiceCard(
            icon = Icons.Filled.Person,
            iconBg = brand.amberBg,
            iconFg = brand.amberFg,
            title = stringResource(R.string.ph_guest_code_title),
            body = stringResource(R.string.ph_guest_code_desc),
            tag = stringResource(R.string.ph_kind_guest_short),
            onClick = { onOpenRoute(AppRoutes.ADD_GUEST) },
            modifier = Modifier.testTag("add_guest_card"),
        )

        PrimaryPillButton(
            text = stringResource(R.string.ph_btn_scan),
            icon = AppIcons.QrScan,
            onClick = { onOpenRoute(AppRoutes.ADD_SCAN) },
            modifier = Modifier.testTag("add_scan_button"),
        )

        TransparencyDisclosureCard(
            title = stringResource(R.string.ph_badge_legend),
            tone = ConnectionTone.BLUE,
            note = stringResource(R.string.trans_pair_safety_banner),
            badges = {
                PermissionStatusPill(
                    label = stringResource(R.string.ph_family_running),
                    icon = AppIcons.FamilyGroup,
                    tone = ConnectionTone.BLUE,
                )
                PermissionStatusPill(
                    label = stringResource(R.string.ph_guest_running),
                    icon = Icons.Filled.Person,
                    tone = ConnectionTone.AMBER,
                )
            },
        )
    }
}

@Composable
private fun PairingChoiceCard(
    icon: ImageVector,
    iconBg: Color,
    iconFg: Color,
    title: String,
    body: String,
    tag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    WhiteCard(
        shape = RoundedCornerShape(20.dp),
        borderColor = iconFg.copy(alpha = 0.28f),
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .clickable(role = Role.Button, onClick = onClick),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 84.dp)
                .padding(16.dp),
        ) {
            PastelCircleIcon(
                icon = icon,
                bgColor = iconBg,
                iconTint = iconFg,
                size = 48.dp,
                iconSize = 24.dp,
            )
            Column(
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.weight(1f),
            ) {
                Surface(
                    shape = CircleShape,
                    color = iconBg,
                ) {
                    Text(
                        text = tag,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = iconFg,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                    )
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = body,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
