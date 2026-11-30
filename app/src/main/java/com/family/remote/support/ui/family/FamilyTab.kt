package com.family.remote.support.ui.family

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.family.remote.support.Nicknames
import com.family.remote.support.R
import com.family.remote.support.REL_KIND_GUEST
import com.family.remote.support.RelationshipView
import com.family.remote.support.describeFirestoreError
import com.family.remote.support.ui.components.AppListTile
import com.family.remote.support.ui.components.BigButton
import com.family.remote.support.ui.components.EmptyState
import com.family.remote.support.ui.components.ErrorPanel
import com.family.remote.support.ui.components.LoadingSkeleton
import com.family.remote.support.ui.components.SectionCard
import com.family.remote.support.ui.components.PremiumPageHeader
import com.family.remote.support.ui.home.HomeViewModel
import com.family.remote.support.ui.home.RelRow
import com.family.remote.support.ui.nav.AppRoutes
import com.google.firebase.auth.FirebaseUser

/**
 * ui/family/FamilyTab.kt — the FAMILY tab root (v0.57.0, worklog §104 —
 * the Owner's "সুন্দর গোছানো সহজ অ্যাপ" directive).
 *
 * The connected-family list IS the tab: it renders first, always, from
 * the ONE shared [HomeViewModel] listener set (§75 quota discipline — this
 * tab opens no listener of its own; it is a reader, exactly like Tracking
 * was since v0.52.0). Pairing is NOT a tab any more — it is one button at
 * the bottom of the list, opening the chooser screen (AppRoutes.ADD).
 *
 * Order (top → bottom): tab title → the linked-phones list → no-longer-
 * usable links (history, dimmed) → "Add a new phone". Every row opens the
 * member detail (family/{relId}) — the both-ways support session entry
 * (v0.54.0 §101) — so Get-help/Give-help needed no separate tiles here:
 * the rows themselves are both entries. One thing, one place.
 */
@Composable
fun FamilyTab(
    user: FirebaseUser,
    vm: HomeViewModel,
    onOpenRoute: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val ui by vm.ui.collectAsState()
    val context = LocalContext.current

    // Family first, guests after — the ordering contract the old family
    // list screen and the pre-v0.57 Add tab both used.
    val active = ui.rels
        .filter { it.status == "ACTIVE" && it.guestLive }
        .sortedByDescending { it.kind != REL_KIND_GUEST }
    val past = ui.rels.filter { !(it.status == "ACTIVE" && it.guestLive) }

    when {
        ui.loading && ui.rels.isEmpty() ->
            LoadingSkeleton(rows = 3, modifier = modifier.fillMaxSize())
        ui.error != null && ui.rels.isEmpty() ->
            Column(
                modifier = modifier
                    .fillMaxSize()
                    .padding(16.dp),
            ) {
                ErrorPanel(
                    message = describeFirestoreError(context, ui.error!!),
                    onRetry = vm::retry,
                )
            }
        else -> Column(
            modifier = modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // A tab root has no back row (NAVIGATION_MAP §3).
            PremiumPageHeader(
                title = stringResource(R.string.fam_title),
                subtitle = stringResource(R.string.devices_info),
                icon = Icons.Filled.Person,
            )

            // ── the family list: this tab's primary content ──
            SectionCard(
                title = stringResource(R.string.devices_title),
                icon = Icons.Filled.Person,
                infoText = stringResource(R.string.devices_info),
            ) {
                if (active.isEmpty()) {
                    // v0.58 (audit 5.12): ONE CTA for pairing — the bottom
                    // BigButton. The empty state no longer duplicates it.
                    EmptyState(
                        icon = Icons.Filled.Phone,
                        title = stringResource(R.string.fam_empty_t),
                        body = stringResource(R.string.fam_empty_h),
                    )
                } else {
                    Column {
                        active.forEach { rel ->
                            RelRow(user.uid, rel, ui.presence[rel.id], onOpenRoute)
                        }
                    }
                }
            }

            // ── links that are no longer usable (honest history, dimmed) ──
            if (past.isNotEmpty()) {
                SectionCard(title = stringResource(R.string.fam_past_title)) {
                    Column {
                        past.forEach { rel ->
                            PastRelRow(user.uid, rel, onOpenRoute)
                        }
                    }
                }
            }

            // ── one button, one purpose: pair a new phone ──
            BigButton(
                text = stringResource(R.string.ph_add_new_title),
                onClick = { onOpenRoute(AppRoutes.ADD) },
            )
        }
    }
}

/** A link that is no longer usable — kept visible (history, dimmed). */
@Composable
private fun PastRelRow(
    myUid: String,
    rel: RelationshipView,
    onOpenRoute: (String) -> Unit,
) {
    val counterpart = if (rel.helperUid == myUid) rel.recipientEmail else rel.helperEmail
    val name = Nicknames.displayName(
        LocalContext.current, rel.id, counterpart, counterpart,
    )
    AppListTile(
        avatarText = name,
        title = name,
        subtitle = stringResource(
            if (rel.status == "REVOKED") R.string.md_revoked else R.string.md_expired
        ),
        onClick = { onOpenRoute(AppRoutes.familyDetail(rel.id)) },
    )
}
