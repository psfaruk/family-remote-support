package com.family.remote.support.ui.family

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.family.remote.support.Nicknames
import com.family.remote.support.PresenceView
import com.family.remote.support.R
import com.family.remote.support.REL_KIND_GUEST
import com.family.remote.support.RelationshipView
import com.family.remote.support.ServerClock
import com.family.remote.support.describeFirestoreError
import com.family.remote.support.ui.LocalBrandColors
import com.family.remote.support.ui.components.AppIcons
import com.family.remote.support.ui.components.EmptyState
import com.family.remote.support.ui.components.ErrorPanel
import com.family.remote.support.ui.components.KindChip
import com.family.remote.support.ui.components.LoadingSkeleton
import com.family.remote.support.ui.components.PastelCircleIcon
import com.family.remote.support.ui.components.PresenceKind
import com.family.remote.support.ui.components.PrimaryPillButton
import com.family.remote.support.ui.components.SecondaryPillButton
import com.family.remote.support.ui.components.WhiteCard
import com.family.remote.support.ui.components.presenceMeta
import com.family.remote.support.ui.components.tickingNow
import com.family.remote.support.ui.home.HomeViewModel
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
    val brand = LocalBrandColors.current
    var codeChoiceOpen by rememberSaveable { mutableStateOf(false) }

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
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // ── 1. Connect New Device illustration card ──
            WhiteCard(
                modifier = Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .clickable(role = Role.Button) { onOpenRoute(AppRoutes.ADD) },
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                ) {
                    Image(
                        painter = painterResource(R.drawable.img_family_connect),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(width = 112.dp, height = 86.dp)
                            .clip(RoundedCornerShape(14.dp)),
                    )
                    Column(
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(
                            text = stringResource(R.string.fam_connect_new),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = stringResource(R.string.fam_family_or_guest),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            // ── 2. Dual Pill CTAs (Scan QR Code + Enter Pairing Code) ──
            PrimaryPillButton(
                text = stringResource(R.string.fam_scan_qr),
                icon = AppIcons.QrScan,
                onClick = { onOpenRoute(AppRoutes.ADD_SCAN) },
                modifier = Modifier.testTag("family_scan_button"),
            )
            SecondaryPillButton(
                text = stringResource(R.string.fam_enter_code),
                icon = AppIcons.Keyboard,
                onClick = { codeChoiceOpen = true },
                modifier = Modifier.testTag("family_add_button"),
            )

            // ── 3. My Family Devices ──
            Text(
                text = stringResource(R.string.fam_my_devices),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(top = 4.dp),
            )

            if (active.isEmpty()) {
                WhiteCard {
                    EmptyState(
                        icon = AppIcons.Smartphone,
                        title = stringResource(R.string.fam_empty_t),
                        body = stringResource(R.string.fam_empty_h),
                    )
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    active.forEach { rel ->
                        FamilyDeviceRowCard(
                            myUid = user.uid,
                            rel = rel,
                            presence = ui.presence[rel.id],
                            onOpenRoute = onOpenRoute,
                        )
                    }
                }
            }

            // ── 4. Bottom 2-column Family / Guest role cards ──
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = brand.blueBg,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 108.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .clickable(role = Role.Button) { onOpenRoute(AppRoutes.ADD_FAMILY) }
                        .testTag("family_create_family_card"),
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier.padding(14.dp),
                    ) {
                        Icon(
                            imageVector = AppIcons.FamilyGroup,
                            contentDescription = null,
                            tint = brand.blueFg,
                            modifier = Modifier.size(30.dp),
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = stringResource(R.string.sess_family),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = stringResource(R.string.fam_trusted),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = brand.amberBg,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 108.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .clickable(role = Role.Button) { onOpenRoute(AppRoutes.ADD_GUEST) }
                        .testTag("family_create_guest_card"),
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier.padding(14.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Person,
                            contentDescription = null,
                            tint = brand.amberFg,
                            modifier = Modifier.size(30.dp),
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = stringResource(R.string.sess_guest),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = stringResource(R.string.fam_limited_access),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }

            if (past.isNotEmpty()) {
                Text(
                    text = stringResource(R.string.fam_past_title),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    past.forEach { rel ->
                        PastRelCard(user.uid, rel, onOpenRoute)
                    }
                }
            }
        }
    }

    if (codeChoiceOpen) {
        AlertDialog(
            onDismissRequest = { codeChoiceOpen = false },
            title = { Text(stringResource(R.string.fam_code_choice_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(
                        onClick = {
                            codeChoiceOpen = false
                            onOpenRoute(AppRoutes.ADD_SCAN)
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = stringResource(R.string.fam_code_choice_enter),
                            style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    TextButton(
                        onClick = {
                            codeChoiceOpen = false
                            onOpenRoute(AppRoutes.ADD)
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = stringResource(R.string.fam_code_choice_create),
                            style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { codeChoiceOpen = false }) {
                    Text(stringResource(R.string.set_cancel))
                }
            },
        )
    }
}

@Composable
private fun FamilyDeviceRowCard(
    myUid: String,
    rel: RelationshipView,
    presence: PresenceView?,
    onOpenRoute: (String) -> Unit,
) {
    val context = LocalContext.current
    val brand = LocalBrandColors.current
    val now = if (rel.kind == REL_KIND_GUEST) {
        tickingNow(30_000L)
    } else {
        remember { ServerClock.now() }
    }
    val counterpart = if (rel.helperUid == myUid) rel.recipientEmail else rel.helperEmail
    val name = Nicknames.displayName(
        context,
        rel.id,
        counterpart,
        stringResource(R.string.shell_member),
        rel.recipientDeviceModel,
    )
    val (tone, presenceLabel) = presenceMeta(presence, now)
    val dotColor = if (tone == PresenceKind.ONLINE) brand.onlineDot else brand.offlineDot

    WhiteCard(
        modifier = Modifier
            .clip(RoundedCornerShape(20.dp))
            .clickable(role = Role.Button) { onOpenRoute(AppRoutes.familyDetail(rel.id)) }
            .testTag("rel_row_${rel.id}"),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(48.dp)
                    .background(brand.blueBg, CircleShape),
            ) {
                Text(
                    text = name.take(1).uppercase(),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = brand.blueFg,
                )
            }
            Column(
                verticalArrangement = Arrangement.spacedBy(3.dp),
                modifier = Modifier.weight(1f),
            ) {
                Text(
                    text = name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .background(dotColor, CircleShape),
                    )
                    Text(
                        text = presenceLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (tone == PresenceKind.ONLINE) brand.greenFg else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (rel.kind == REL_KIND_GUEST) {
                KindChip(
                    kind = rel.kind,
                    guestExpiresAtMillis = rel.guestExpiresAtMillis,
                    now = now,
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

@Composable
private fun PastRelCard(
    myUid: String,
    rel: RelationshipView,
    onOpenRoute: (String) -> Unit,
) {
    val context = LocalContext.current
    val brand = LocalBrandColors.current
    val counterpart = if (rel.helperUid == myUid) rel.recipientEmail else rel.helperEmail
    val name = Nicknames.displayName(
        context,
        rel.id,
        counterpart,
        stringResource(R.string.shell_member),
        rel.recipientDeviceModel,
    )
    WhiteCard(
        modifier = Modifier
            .clip(RoundedCornerShape(18.dp))
            .clickable(role = Role.Button) { onOpenRoute(AppRoutes.familyDetail(rel.id)) }
            .testTag("family_past_row_${rel.id}"),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
            PastelCircleIcon(
                icon = AppIcons.Smartphone,
                bgColor = brand.slateBg,
                iconTint = brand.slateFg,
                size = 40.dp,
                iconSize = 20.dp,
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = name,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = stringResource(
                        if (rel.status == "REVOKED") R.string.md_revoked else R.string.md_expired
                    ),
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
