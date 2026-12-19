package com.family.remote.support.ui.add

import android.content.Intent
import android.os.Build
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.family.remote.support.PermissionWizard
import com.family.remote.support.QrBadge
import com.family.remote.support.R
import com.family.remote.support.REL_KIND_GUEST
import com.family.remote.support.UserIdentity
import com.family.remote.support.buildQrShareIntent
import com.family.remote.support.copyToClipboard
import com.family.remote.support.describeFirestoreError
import com.family.remote.support.qrBitmap
import com.family.remote.support.stableDeviceId
import com.family.remote.support.ui.LocalBrandColors
import com.family.remote.support.ui.LocalWarningColor
import com.family.remote.support.ui.components.AppIcons
import com.family.remote.support.ui.components.BigButton
import com.family.remote.support.ui.components.ConnectionTone
import com.family.remote.support.ui.components.CountdownChip
import com.family.remote.support.ui.components.ErrorPanel
import com.family.remote.support.ui.components.Fmt
import com.family.remote.support.ui.components.PastelCircleIcon
import com.family.remote.support.ui.components.PermissionStatusPill
import com.family.remote.support.ui.components.PipelineNode
import com.family.remote.support.ui.components.SecondaryPillButton
import com.family.remote.support.ui.components.SecureQrPlate
import com.family.remote.support.ui.components.TextActionButton
import com.family.remote.support.ui.components.TransparencyDisclosureCard
import com.family.remote.support.ui.components.TwoPhoneConnectionCard
import com.family.remote.support.ui.components.WhiteCard
import com.family.remote.support.ui.components.appLocale
import com.family.remote.support.ui.components.tickingNow
import com.google.firebase.auth.FirebaseUser

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PairScreen(
    user: FirebaseUser,
    vm: AddViewModel,
    kind: String,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val brand = LocalBrandColors.current
    val state by vm.pairing.collectAsState()
    val locale = appLocale()
    val warning = LocalWarningColor.current

    val hintRes = if (kind == REL_KIND_GUEST) R.string.ph_kind_guest_short else R.string.ph_kind_family_short
    val kindBadgeTone = if (kind == REL_KIND_GUEST) ConnectionTone.AMBER else ConnectionTone.BLUE

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        when (state.phase) {
            AddViewModel.PairPhase.IDLE, AddViewModel.PairPhase.CREATING -> {
                TwoPhoneConnectionCard(
                    leftTitle = stringResource(R.string.conn_this_phone),
                    leftRole = stringResource(R.string.conn_role_creator),
                    rightTitle = stringResource(R.string.conn_partner_phone),
                    rightRole = stringResource(R.string.conn_role_scanner),
                    bridgeLabel = stringResource(R.string.conn_bridge_waiting),
                    bridgeTone = kindBadgeTone,
                    directionRight = true,
                    pipelineSteps = listOf(
                        PipelineNode(stringResource(R.string.pipe_pair_create), active = true),
                        PipelineNode(stringResource(R.string.pipe_pair_scan)),
                        PipelineNode(stringResource(R.string.pipe_pair_done)),
                    ),
                )

                WhiteCard {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(16.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.ph_give_code_hint),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = stringResource(R.string.ph_two_ways_info),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        PermissionStatusPill(
                            label = stringResource(hintRes),
                            icon = if (kind == REL_KIND_GUEST) Icons.Filled.Notifications else AppIcons.FamilyGroup,
                            tone = kindBadgeTone,
                        )
                        Text(
                            text = stringResource(
                                if (kind == REL_KIND_GUEST) R.string.rs_guest_note else R.string.ph_family_only_note,
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                BigButton(
                    text = stringResource(R.string.pair_create_btn),
                    onClick = {
                        vm.startPairing(
                            user = user,
                            deviceId = stableDeviceId(context),
                            deviceModel = deviceModelName(),
                            kind = kind,
                            publicName = UserIdentity.myPublicName(context, user),
                        )
                    },
                    loading = state.phase == AddViewModel.PairPhase.CREATING,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("pair_create_button"),
                )

                TransparencyDisclosureCard(
                    title = stringResource(R.string.trans_title_live),
                    tone = ConnectionTone.BLUE,
                    note = stringResource(R.string.trans_pair_safety_banner),
                    badges = {
                        PermissionStatusPill(
                            label = stringResource(R.string.trans_screen_capture_note),
                            icon = AppIcons.ShieldCheck,
                            tone = ConnectionTone.BLUE,
                        )
                    },
                )

                state.error?.let {
                    ErrorPanel(message = describeFirestoreError(context, it))
                }
            }

            AddViewModel.PairPhase.PENDING -> {
                val invite = state.invite
                if (invite == null) {
                    LaunchedEffect(Unit) { vm.reset() }
                } else {
                    val now = tickingNow()
                    val left = invite.expiresAtMillis - now
                    val expired = left <= 0L

                    TwoPhoneConnectionCard(
                        leftTitle = stringResource(R.string.conn_this_phone),
                        leftRole = stringResource(R.string.conn_role_creator),
                        rightTitle = stringResource(R.string.conn_partner_phone),
                        rightRole = stringResource(R.string.conn_role_scanner),
                        bridgeLabel = stringResource(
                            if (expired) R.string.md_expired else R.string.conn_bridge_waiting,
                        ),
                        bridgeTone = if (expired) ConnectionTone.AMBER else kindBadgeTone,
                        directionRight = true,
                        pipelineSteps = listOf(
                            PipelineNode(stringResource(R.string.pipe_pair_create), done = true),
                            PipelineNode(stringResource(R.string.pipe_pair_scan), active = !expired),
                            PipelineNode(stringResource(R.string.pipe_pair_done)),
                        ),
                    )

                    if (expired) {
                        WhiteCard(borderColor = warning.copy(alpha = 0.45f)) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Text(
                                    text = stringResource(R.string.pair_expired_new),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = warning,
                                )
                                BigButton(
                                    text = stringResource(R.string.pair_create_btn),
                                    onClick = {
                                        vm.startPairing(
                                            user = user,
                                            deviceId = stableDeviceId(context),
                                            deviceModel = deviceModelName(),
                                            kind = kind,
                                            publicName = UserIdentity.myPublicName(context, user),
                                        )
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("pair_retry_create_button"),
                                )
                            }
                        }
                    } else {
                        PairingPendingCard(
                            vm = vm,
                            state = state,
                            invite = invite,
                            leftMillis = left,
                            locale = locale,
                            onCopy = {
                                val ok = copyToClipboard(
                                    context,
                                    context.getString(R.string.ph_code_label),
                                    invite.code,
                                )
                                if (ok) {
                                    android.widget.Toast.makeText(
                                        context,
                                        R.string.pair_copied,
                                        android.widget.Toast.LENGTH_SHORT,
                                    ).show()
                                }
                            },
                        )
                    }

                    TransparencyDisclosureCard(
                        title = stringResource(R.string.trans_title_live),
                        tone = ConnectionTone.BLUE,
                        note = stringResource(R.string.trans_pair_safety_banner),
                        badges = {
                            PermissionStatusPill(
                                label = stringResource(hintRes),
                                icon = AppIcons.ShieldCheck,
                                tone = kindBadgeTone,
                            )
                        },
                    )

                    state.error?.let {
                        ErrorPanel(message = describeFirestoreError(context, it))
                    }
                    state.watchError?.let {
                        ErrorPanel(message = describeFirestoreError(context, it))
                    }
                }
            }

            AddViewModel.PairPhase.PAIRED -> PairedDoneCard(vm, state.claimedEmail, onBack)

            AddViewModel.PairPhase.CANCELLED -> {
                WhiteCard(borderColor = brand.amberFg.copy(alpha = 0.35f)) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.padding(16.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.pair_cancelled_new),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                        )
                        BigButton(
                            text = stringResource(R.string.pair_create_btn),
                            onClick = {
                                vm.startPairing(
                                    user = user,
                                    deviceId = stableDeviceId(context),
                                    deviceModel = deviceModelName(),
                                    kind = kind,
                                    publicName = UserIdentity.myPublicName(context, user),
                                )
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("pair_retry_create_button"),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PairingPendingCard(
    vm: AddViewModel,
    state: AddViewModel.PairingState,
    invite: com.family.remote.support.InviteCode,
    leftMillis: Long,
    locale: java.util.Locale,
    onCopy: () -> Unit,
) {
    val context = LocalContext.current
    val badge = QrBadge.ofKind(state.kind)
    val bitmap = remember(invite.qrPayload, badge) {
        qrBitmap(invite.qrPayload, badge = badge)
    }

    WhiteCard {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(16.dp),
        ) {
            Text(
                text = stringResource(R.string.ph_status_waiting),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
            )

            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                SecureQrPlate(
                    modifier = Modifier.padding(4.dp),
                    captionRes = R.string.cd_pairing_qr,
                ) {
                    if (bitmap != null) {
                        Image(
                            bitmap = bitmap.asImageBitmap(),
                            contentDescription = stringResource(R.string.cd_pairing_qr),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    } else {
                        Text(
                            text = invite.code,
                            fontFamily = FontFamily.Monospace,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.Black,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }

            CountdownChip(
                timeText = Fmt.mmss(leftMillis, locale),
                label = stringResource(R.string.cd_expires),
                remainingMillis = leftMillis,
                urgentBelowMs = 30_000L,
                modifier = Modifier.align(Alignment.CenterHorizontally),
            )

            Text(
                text = stringResource(R.string.pair_waiting_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = invite.code,
                    fontFamily = FontFamily.Monospace,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextActionButton(
                    text = stringResource(R.string.btn_copy),
                    onClick = onCopy,
                    modifier = Modifier.testTag("pair_copy_button"),
                )
                TextActionButton(
                    text = stringResource(R.string.btn_share),
                    onClick = {
                        val bmp = bitmap ?: return@TextActionButton
                        val intent: Intent? = buildQrShareIntent(context, bmp, invite.code)
                        if (intent != null) {
                            context.startActivity(intent)
                        }
                    },
                    modifier = Modifier.testTag("pair_share_button"),
                )
            }

            SecondaryPillButton(
                text = stringResource(R.string.btn_cancel_code),
                onClick = { vm.cancelPending() },
                modifier = Modifier.testTag("pair_cancel_button"),
            )
        }
    }
}

@Composable
private fun PairedDoneCard(vm: AddViewModel, claimedEmail: String?, onBack: () -> Unit) {
    val brand = LocalBrandColors.current
    val safePartner = UserIdentity.sanitizeCounterpart(
        claimedEmail,
        fallback = stringResource(R.string.conn_partner_phone),
    )
    val shown = animateFloatAsState(
        targetValue = 1f,
        animationSpec = tween(durationMillis = 200),
        label = "paired-pop",
    )
    var wizardOpen by rememberSaveable { mutableStateOf(true) }

    TwoPhoneConnectionCard(
        leftTitle = stringResource(R.string.conn_this_phone),
        leftRole = stringResource(R.string.conn_role_creator),
        rightTitle = safePartner,
        rightRole = stringResource(R.string.conn_role_scanner),
        bridgeLabel = stringResource(R.string.conn_bridge_linked),
        bridgeTone = ConnectionTone.GREEN,
        bidirectional = true,
        pipelineSteps = listOf(
            PipelineNode(stringResource(R.string.pipe_pair_create), done = true),
            PipelineNode(stringResource(R.string.pipe_pair_scan), done = true),
            PipelineNode(stringResource(R.string.pipe_pair_done), done = true),
        ),
    )

    WhiteCard(
        borderColor = brand.greenFg.copy(alpha = 0.35f),
        modifier = Modifier.graphicsLayer {
            scaleX = shown.value
            scaleY = shown.value
            alpha = shown.value
        },
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(18.dp),
        ) {
            PastelCircleIcon(
                icon = Icons.Filled.CheckCircle,
                bgColor = brand.greenBg,
                iconTint = brand.greenFg,
                size = 72.dp,
                iconSize = 40.dp,
            )
            Text(
                text = stringResource(R.string.ph_status_paired),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = brand.greenFg,
            )
            Text(
                text = stringResource(R.string.pair_paired_with, safePartner),
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                text = stringResource(R.string.rel_always_permission),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            BigButton(
                text = stringResource(R.string.scan_wizard_btn),
                onClick = { wizardOpen = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("pair_done_wizard_button"),
            )
            SecondaryPillButton(
                text = stringResource(R.string.cmn_ok),
                onClick = {
                    vm.reset()
                    onBack()
                },
                modifier = Modifier.testTag("pair_done_ok_button"),
            )
        }
    }

    if (wizardOpen) {
        PermissionWizard(
            visible = true,
            onDismiss = { wizardOpen = false },
        )
    }
}

private fun deviceModelName(): String =
    ((Build.MANUFACTURER?.trim())?.plus(" ") ?: "") + (Build.MODEL ?: "")
