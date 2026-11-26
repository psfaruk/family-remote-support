package com.family.remote.support.ui.add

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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.family.remote.support.R
import com.family.remote.support.ui.components.BackTitleRow
import com.family.remote.support.ui.components.SectionCard
import com.family.remote.support.ui.components.WideOutlinedButton
import com.family.remote.support.ui.nav.AppRoutes

/**
 * ui/add/PairingChooserScreen.kt — the pairing chooser (v0.57.0, worklog
 * §104; the successor of the v0.54.0 "Add Device" tab root).
 *
 * The Owner's reports ("অপশন গুলা সঠিক সিরিয়ালে/জায়গায় দেখায় না", the
 * Owner's "গোছানো সহজ অ্যাপ" directive): pairing is a FLOW, not a
 * destination. What was a whole tab in v0.54–v0.56 — quick actions + the
 * connected list + explainer + two feature cards + scan + legend, seven
 * sections — is now ONE nested screen behind the Family tab's "Add a new
 * phone" button, carrying ONLY the setup choices:
 *
 *   1. the two-ways explainer (ⓘ carries the full text)
 *   2. family-code card  (this phone needs help, permanent link)
 *   3. guest-code card   (temporary 2-hour link)
 *   4. scan/code entry   (the helper side)
 *   5. the kind-badge legend
 *
 * The connected-family list and the Get-help/Give-help tiles that used to
 * render above these are NOT here any more: the list IS the Family tab
 * root, and its rows are the both-ways session entries. This screen needs
 * no user/vm — it only routes into the flow (add/family, add/guest,
 * add/scan).
 */
@Composable
fun PairingChooserScreen(
    onBack: () -> Unit,
    onOpenRoute: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        BackTitleRow(title = stringResource(R.string.nav_add_device), onBack = onBack)

        // ── the two-ways explainer (ⓘ carries the full text) ──
        SectionCard(
            title = stringResource(R.string.ph_two_ways_title),
            infoText = stringResource(R.string.ph_two_ways_info),
        ) {
            Text(
                text = stringResource(R.string.ph_role_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        // ── feature card 1: THIS phone needs help (family code) ──
        AddFeatureCard(
            icon = Icons.Filled.Call,
            title = stringResource(R.string.ph_add_new_title),
            desc = stringResource(R.string.ph_add_new_desc),
            tag = stringResource(R.string.ph_family_code_title),
            onClick = { onOpenRoute(AppRoutes.ADD_FAMILY) },
        )

        // ── feature card 2: temporary guest (2-hour) ──
        AddFeatureCard(
            icon = Icons.Filled.Person,
            title = stringResource(R.string.ph_guest_code_title),
            desc = stringResource(R.string.ph_guest_code_desc),
            tag = stringResource(R.string.ph_kind_guest_short),
            onClick = { onOpenRoute(AppRoutes.ADD_GUEST) },
        )

        // ── the helper side: scan / type the other phone's code ──
        WideOutlinedButton(
            text = stringResource(R.string.ph_btn_scan),
            onClick = { onOpenRoute(AppRoutes.ADD_SCAN) },
        )

        SectionCard(title = stringResource(R.string.ph_badge_legend)) {
            Text(
                text = stringResource(R.string.ph_family_running),
                style = MaterialTheme.typography.bodySmall,
            )
            Text(
                text = stringResource(R.string.ph_guest_running),
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

/**
 * The pairing feature card (plan §2.3: featureCard 20 dp corners, ≥140 dp,
 * icon chip + title + description + the small kind tag). File-private —
 * unchanged from the v0.54 Add tab (moved verbatim with its screen).
 */
@Composable
private fun AddFeatureCard(
    icon: ImageVector,
    title: String,
    desc: String,
    tag: String,
    onClick: () -> Unit,
) {
    Surface(
        shape = MaterialTheme.shapes.large, // featureCard 20
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .clickable(onClick = onClick),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier
                .padding(16.dp)
                .heightIn(min = 140.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .background(MaterialTheme.colorScheme.primary, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null, // the title carries meaning
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(26.dp),
                )
            }
            Column(
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.weight(1f),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    text = desc,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.secondaryContainer,
                ) {
                    Text(
                        text = tag,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }
        }
    }
}
