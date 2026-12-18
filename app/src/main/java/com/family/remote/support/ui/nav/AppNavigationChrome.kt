package com.family.remote.support.ui.nav

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.family.remote.support.R
import com.family.remote.support.ui.LocalBrandColors
import com.family.remote.support.ui.components.AppIcons

/**
 * Crisp bottom navigation bar matching the reference design:
 * pure white surface, soft ice-blue active pill around the selected icon,
 * bold royal-blue active label, and edge-to-edge navigationBarsPadding.
 */
@Composable
internal fun AppBottomNav(selected: AppTab, onSelect: (AppTab) -> Unit) {
    val brand = LocalBrandColors.current
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 6.dp,
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            HorizontalDivider(color = brand.cardBorder, thickness = 1.dp)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BottomNavItem(
                    selected = selected == AppTab.HOME,
                    icon = Icons.Filled.Home,
                    label = stringResource(R.string.nav_home),
                    onClick = { onSelect(AppTab.HOME) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("nav_tab_home"),
                )
                BottomNavItem(
                    selected = selected == AppTab.FAMILY,
                    icon = AppIcons.FamilyGroup,
                    label = stringResource(R.string.nav_family),
                    onClick = { onSelect(AppTab.FAMILY) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("nav_tab_family"),
                )
                BottomNavItem(
                    selected = selected == AppTab.TRACKING,
                    icon = Icons.Filled.LocationOn,
                    label = stringResource(R.string.nav_tracking),
                    onClick = { onSelect(AppTab.TRACKING) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("nav_tab_tracking"),
                )
                BottomNavItem(
                    selected = selected == AppTab.SETTINGS,
                    icon = Icons.Filled.Settings,
                    label = stringResource(R.string.nav_settings),
                    onClick = { onSelect(AppTab.SETTINGS) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("nav_tab_settings"),
                )
            }
        }
    }
}

@Composable
private fun BottomNavItem(
    selected: Boolean,
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val brand = LocalBrandColors.current
    val fg = if (selected) brand.navActive else brand.navInactive
    val interactionSource = remember { MutableInteractionSource() }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(bounded = true),
                role = Role.Tab,
                onClick = onClick,
            )
            .padding(vertical = 4.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(width = 56.dp, height = 34.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(if (selected) brand.navIndicator else Color.Transparent),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(23.dp),
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = fg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 2.dp),
        )
    }
}
