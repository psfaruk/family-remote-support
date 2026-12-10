package com.family.remote.support.ui.family

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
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
import com.family.remote.support.ui.components.PremiumPageHeader
import com.family.remote.support.ui.components.SectionCard
import com.family.remote.support.ui.home.HomeViewModel
import com.family.remote.support.ui.home.RelRow
import com.family.remote.support.ui.nav.AppRoutes
import com.google.firebase.auth.FirebaseUser

@Composable
fun FamilyTab(
    user: FirebaseUser,
    vm: HomeViewModel,
    onOpenRoute: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val ui by vm.ui.collectAsState()
    val context = LocalContext.current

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
            PremiumPageHeader(
                title = stringResource(R.string.fam_title),
                subtitle = stringResource(R.string.devices_info),
                icon = Icons.Filled.Person,
            )

            BigButton(
                text = stringResource(R.string.ph_add_new_title),
                onClick = { onOpenRoute(AppRoutes.ADD) },
                leading = {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = null,
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("family_add_button"),
            )

            SectionCard(
                title = stringResource(R.string.devices_title),
                icon = Icons.Filled.Person,
                infoText = stringResource(R.string.devices_info),
            ) {
                if (active.isEmpty()) {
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

            if (past.isNotEmpty()) {
                SectionCard(title = stringResource(R.string.fam_past_title)) {
                    Column {
                        past.forEach { rel ->
                            PastRelRow(user.uid, rel, onOpenRoute)
                        }
                    }
                }
            }
        }
    }
}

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
        modifier = Modifier.testTag("family_past_row_${rel.id}"),
    )
}
