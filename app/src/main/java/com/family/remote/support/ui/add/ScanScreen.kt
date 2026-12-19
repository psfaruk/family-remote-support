package com.family.remote.support.ui.add

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.family.remote.support.QrScanDialog
import com.family.remote.support.R
import com.family.remote.support.REL_KIND_FAMILY
import com.family.remote.support.REL_KIND_GUEST
import com.family.remote.support.RedemptionException
import com.family.remote.support.RelationshipView
import com.family.remote.support.describeFirestoreError
import com.family.remote.support.ui.LocalBrandColors
import com.family.remote.support.ui.components.AppIcons
import com.family.remote.support.ui.components.BigButton
import com.family.remote.support.ui.components.ConnectionTone
import com.family.remote.support.ui.components.ErrorPanel
import com.family.remote.support.ui.components.PastelCircleIcon
import com.family.remote.support.ui.components.PermissionStatusPill
import com.family.remote.support.ui.components.PipelineNode
import com.family.remote.support.ui.components.PrimaryPillButton
import com.family.remote.support.ui.components.SecondaryPillButton
import com.family.remote.support.ui.components.TransparencyDisclosureCard
import com.family.remote.support.ui.components.TwoPhoneConnectionCard
import com.family.remote.support.ui.components.WhiteCard
import com.family.remote.support.ui.nav.AppRoutes
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ScanScreen(
    user: FirebaseUser,
    vm: AddViewModel,
    onBack: () -> Unit,
    onOpenRoute: (String) -> Unit,
) {
    val context = LocalContext.current
    val brand = LocalBrandColors.current
    val scope = rememberCoroutineScope()

    var scanOpen by rememberSaveable { mutableStateOf(false) }
    var manualCode by rememberSaveable { mutableStateOf("") }
    var pendingCode by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingHint by rememberSaveable { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var redeemed by remember { mutableStateOf<RelationshipView?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .imePadding()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (redeemed == null) {
            TwoPhoneConnectionCard(
                leftTitle = stringResource(R.string.conn_partner_phone),
                leftRole = stringResource(R.string.conn_role_creator),
                rightTitle = stringResource(R.string.conn_this_phone),
                rightRole = stringResource(R.string.conn_role_scanner),
                bridgeLabel = stringResource(R.string.conn_bridge_waiting),
                bridgeTone = ConnectionTone.BLUE,
                leftHighlight = false,
                directionRight = true,
                pipelineSteps = listOf(
                    PipelineNode(stringResource(R.string.pipe_pair_create), done = true),
                    PipelineNode(stringResource(R.string.pipe_pair_scan), active = true),
                    PipelineNode(stringResource(R.string.pipe_pair_done)),
                ),
                footerNote = stringResource(R.string.ph_role_hint),
            )

            PrimaryPillButton(
                text = stringResource(R.string.btn_scan_short),
                icon = AppIcons.QrScan,
                onClick = { scanOpen = true },
                modifier = Modifier.testTag("scan_camera_button"),
            )

            WhiteCard {
                Column(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.padding(16.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        PastelCircleIcon(
                            icon = AppIcons.Keyboard,
                            bgColor = brand.blueBg,
                            iconTint = brand.blueFg,
                            size = 38.dp,
                            iconSize = 20.dp,
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.btn_import_code),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = stringResource(R.string.scan_manual_hint),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    OutlinedTextField(
                        value = manualCode,
                        onValueChange = { manualCode = it },
                        label = { Text(stringResource(R.string.ph_code_label)) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("scan_manual_input"),
                    )

                    SecondaryPillButton(
                        text = stringResource(R.string.btn_import_code),
                        icon = AppIcons.Keyboard,
                        onClick = {
                            val raw = manualCode.trim()
                            if (raw.isNotBlank()) {
                                pendingCode = raw
                                pendingHint = null
                                error = null
                            }
                        },
                        enabled = manualCode.isNotBlank(),
                        modifier = Modifier.testTag("scan_manual_submit_button"),
                    )
                }
            }

            TransparencyDisclosureCard(
                title = stringResource(R.string.trans_title_live),
                tone = ConnectionTone.BLUE,
                note = stringResource(R.string.rs_cancel_note),
                badges = {
                    PermissionStatusPill(
                        label = stringResource(R.string.trans_screen_capture_note),
                        icon = AppIcons.ShieldCheck,
                        tone = ConnectionTone.BLUE,
                    )
                },
            )

            error?.let {
                ErrorPanel(message = it)
            }
        } else {
            RedeemedCard(
                rel = redeemed!!,
                onWizard = { onOpenRoute(AppRoutes.ADD_PERMISSIONS) },
                onDone = onBack,
            )
        }
    }

    if (scanOpen) {
        QrScanDialog(
            onCode = { code, kindHint ->
                scanOpen = false
                pendingCode = code
                pendingHint = kindHint
                error = null
            },
            onDismiss = { scanOpen = false },
        )
    }

    pendingCode?.let { code ->
        AlertDialog(
            onDismissRequest = { if (!busy) pendingCode = null },
            title = { Text(stringResource(R.string.rs_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = when (pendingHint) {
                            REL_KIND_GUEST -> stringResource(R.string.rs_you_guest)
                            REL_KIND_FAMILY -> stringResource(R.string.rs_you_family)
                            else -> stringResource(R.string.rs_legacy_note)
                        },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = when (pendingHint) {
                            REL_KIND_GUEST -> stringResource(R.string.rs_guest_desc)
                            REL_KIND_FAMILY -> stringResource(R.string.rs_family_desc)
                            else -> stringResource(R.string.rs_verifying)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        PermissionStatusPill(
                            label = stringResource(R.string.rs_feat_request),
                            icon = Icons.Filled.Notifications,
                            tone = ConnectionTone.BLUE,
                        )
                        PermissionStatusPill(
                            label = stringResource(R.string.rs_feat_perm),
                            icon = AppIcons.ShieldCheck,
                            tone = ConnectionTone.GREEN,
                        )
                        PermissionStatusPill(
                            label = stringResource(R.string.rs_feat_autoend),
                            icon = Icons.Filled.CheckCircle,
                            tone = ConnectionTone.SLATE,
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        SelectionContainer {
                            Text(
                                text = code,
                                fontFamily = FontFamily.Monospace,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(10.dp),
                            )
                        }
                    }
                    Text(
                        text = stringResource(R.string.rs_check_code),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    error?.let {
                        Text(
                            text = stringResource(R.string.ph_pairing_failed, it),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !busy,
                    modifier = Modifier.testTag("scan_redeem_confirm_button"),
                    onClick = {
                        scope.launch {
                            busy = true
                            error = null
                            try {
                                val rel = vm.redeem(context, user, code)
                                pendingCode = null
                                manualCode = ""
                                redeemed = rel
                            } catch (e: RedemptionException) {
                                error = e.message
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                error = describeFirestoreError(context, e)
                            } finally {
                                busy = false
                            }
                        }
                    },
                ) {
                    Text(stringResource(R.string.btn_connect))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { if (!busy) pendingCode = null },
                ) {
                    Text(stringResource(R.string.btn_cancel_plain))
                }
            },
        )
    }
}

@Composable
private fun RedeemedCard(
    rel: RelationshipView,
    onWizard: () -> Unit,
    onDone: () -> Unit,
) {
    val brand = LocalBrandColors.current
    val shown = animateFloatAsState(
        targetValue = 1f,
        animationSpec = tween(durationMillis = 200),
        label = "redeemed-pop",
    )

    val safePartner = com.family.remote.support.UserIdentity.sanitizeCounterpart(
        rel.recipientEmail,
        rel.recipientDeviceModel,
        stringResource(R.string.shell_member),
    )

    TwoPhoneConnectionCard(
        leftTitle = safePartner,
        leftRole = stringResource(R.string.conn_role_creator),
        rightTitle = stringResource(R.string.conn_this_phone),
        rightRole = stringResource(R.string.conn_role_scanner),
        bridgeLabel = stringResource(R.string.conn_bridge_linked),
        bridgeTone = ConnectionTone.GREEN,
        leftHighlight = false,
        bidirectional = rel.kind != REL_KIND_GUEST,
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
                text = stringResource(
                    R.string.ph_paired_ok,
                    safePartner,
                    rel.recipientDeviceModel,
                ),
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            if (rel.kind == REL_KIND_GUEST) {
                Text(
                    text = stringResource(R.string.rs_guest_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
            Text(
                text = stringResource(R.string.rs_perm_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            BigButton(
                text = stringResource(R.string.scan_wizard_btn),
                onClick = onWizard,
                modifier = Modifier.fillMaxWidth(),
            )
            SecondaryPillButton(
                text = stringResource(R.string.cmn_ok),
                onClick = onDone,
            )
        }
    }
}
