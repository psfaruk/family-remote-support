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
import com.family.remote.support.ui.components.SectionCard
import com.family.remote.support.ui.components.PremiumPageHeader
import com.family.remote.support.ui.components.WideOutlinedButton
import com.family.remote.support.ui.components.FeatureCard
import com.family.remote.support.ui.components.FeatureTone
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
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        PremiumPageHeader(
            title = stringResource(R.string.ph_two_ways_title),
            subtitle = stringResource(R.string.ph_role_hint),
            icon = Icons.Filled.Call,
        )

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

        // v0.58 — the shared FeatureCard (teal-toned family card; the
        // guest card carries the warm attention tone so temporary access
        // never looks like permanent family pairing — spec §5.4).
        FeatureCard(
            icon = Icons.Filled.Call,
            title = stringResource(R.string.ph_add_new_title),
            body = stringResource(R.string.ph_add_new_desc),
            onClick = { onOpenRoute(AppRoutes.ADD_FAMILY) },
            tone = FeatureTone.PRIMARY,
            tag = stringResource(R.string.ph_family_code_title),
        )

        FeatureCard(
            icon = Icons.Filled.Person,
            title = stringResource(R.string.ph_guest_code_title),
            body = stringResource(R.string.ph_guest_code_desc),
            onClick = { onOpenRoute(AppRoutes.ADD_GUEST) },
            tone = FeatureTone.ATTENTION,
            tag = stringResource(R.string.ph_kind_guest_short),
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


