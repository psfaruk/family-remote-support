package com.family.remote.support.ui.add

import android.content.Intent
import android.os.Build
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.family.remote.support.PermissionWizard
import com.family.remote.support.R
import com.family.remote.support.REL_KIND_GUEST
import com.family.remote.support.QrBadge
import com.family.remote.support.ServerClock
import com.family.remote.support.buildQrShareIntent
import com.family.remote.support.copyToClipboard
import com.family.remote.support.describeFirestoreError
import com.family.remote.support.qrBitmap
import com.family.remote.support.stableDeviceId
import com.family.remote.support.ui.LocalWarningColor
import com.family.remote.support.ui.components.BigButton
import com.family.remote.support.ui.components.CountdownChip
import com.family.remote.support.ui.components.Fmt
import com.family.remote.support.ui.components.SecureQrPlate
import com.family.remote.support.ui.components.ErrorPanel
import com.family.remote.support.ui.components.SectionCard
import com.family.remote.support.ui.components.TextActionButton
import com.family.remote.support.ui.components.WideOutlinedButton
import com.family.remote.support.ui.components.appLocale
import com.family.remote.support.ui.components.tickingNow
import com.google.firebase.auth.FirebaseUser

/**
 * ui/add/PairScreen.kt — the INVITER side of pairing (W3; FRONTEND_UI_PLAN_BN
 * §2.3's PairSheet): white QR plate (200 dp, ECC-H badge in the middle),
 * the 5-minute countdown chip (≤30 s → warning tone), the mono code with
 * copy + share(PNG+text), and the honest FSM ending states — PAIRED with a
 * 200 ms ✓-pop, CANCELLED, and EXPIRED (derived against ServerClock — audit
 * P7: a phone with a wrong clock must never fake-kill a live code).
 *
 * One screen serves both routes: add/family (permanent) and add/guest
 * (2-hour window) — [kind] is frozen into the invitation at creation.
 */
@Composable
fun PairScreen(
    user: FirebaseUser,
    vm: AddViewModel,
    kind: String,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val state by vm.pairing.collectAsState()
    val locale = appLocale()
    val warning = LocalWarningColor.current

    val titleRes = if (kind == REL_KIND_GUEST) R.string.ph_guest_code_title else R.string.ph_family_code_title
    val hintRes = if (kind == REL_KIND_GUEST) R.string.ph_kind_guest_short else R.string.ph_kind_family_short

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        when (state.phase) {
            AddViewModel.PairPhase.IDLE, AddViewModel.PairPhase.CREATING -> {
                // ── before the code exists: the honest explanation ──
                SectionCard(title = stringResource(R.string.ph_give_code_hint)) {
                    Text(
                        text = stringResource(R.string.ph_two_ways_info),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = stringResource(hintRes),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (kind == REL_KIND_GUEST) {
                        Text(
                            text = stringResource(R.string.rs_guest_note),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        Text(
                            text = stringResource(R.string.ph_family_only_note),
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
                        )
                    },
                    loading = state.phase == AddViewModel.PairPhase.CREATING,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("pair_create_button"),
                )
                state.error?.let {
                    ErrorPanel(message = describeFirestoreError(context, it))
                }
            }

            AddViewModel.PairPhase.PENDING -> {
                val invite = state.invite
                if (invite == null) {
                    // Impossible in the FSM (PENDING always carries the invite);
                    // the honest recovery is the IDLE screen, not a crash.
                    LaunchedEffect(Unit) { vm.reset() }
                } else {
                    val now = tickingNow() // 1 s — the 5-min TTL (plan §5)
                    val left = invite.expiresAtMillis - now
                    val expired = left <= 0L

                    if (expired) {
                        // ── EXPIRED (derived): highlight "create again" ──
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = warning.copy(alpha = 0.12f),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Text(
                                    text = stringResource(R.string.pair_expired_new),
                                    style = MaterialTheme.typography.titleSmall,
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

                    state.error?.let {
                        ErrorPanel(message = describeFirestoreError(context, it))
                    }
                    state.watchError?.let {
                        // Non-fatal: the code stays on screen, the row is honest.
                        ErrorPanel(message = describeFirestoreError(context, it))
                    }
                }
            }

            AddViewModel.PairPhase.PAIRED -> PairedDoneCard(vm, state.claimedEmail, onBack)
            AddViewModel.PairPhase.CANCELLED -> {
                SectionCard(title = stringResource(R.string.pair_cancelled_new)) {
                    BigButton(
                        text = stringResource(R.string.pair_create_btn),
                        onClick = {
                            vm.startPairing(
                                user = user,
                                deviceId = stableDeviceId(context),
                                deviceModel = deviceModelName(),
                                kind = kind,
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

/**
 * The live pending invitation: white QR plate + countdown + mono code +
 * copy/share/cancel. Countdown turns warning ≤30 s (plan §5 QR-TTL row) —
 * color alone never carries the state (glyph + text always present).
 */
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
    val warning = LocalWarningColor.current
    val badge = QrBadge.ofKind(state.kind)
    // ECC-H + the center role badge (Phase 12) — generated once per payload.
    val bitmap = remember(invite.qrPayload, badge) {
        qrBitmap(invite.qrPayload, badge = badge)
    }

    SectionCard(
        title = stringResource(R.string.ph_status_waiting),
        icon = null,
    ) {
        // v0.58 — the ONE sanctioned QR plate (SecureQrPlate: always
        // white-on-black for scanners, theme-bordered, width-fill sized —
        // never a fixed 200 dp square) + the ONE CountdownChip (the
        // hand-rolled "⏳ " glyph chip is retired).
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
                        color = androidx.compose.ui.graphics.Color.Black,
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

        // ── the manual code: mono, selectable, wraps (1.3× font rule) ──
        Text(
            text = invite.code,
            fontFamily = FontFamily.Monospace,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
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

        WideOutlinedButton(
            text = stringResource(R.string.btn_cancel_code),
            onClick = { vm.cancelPending() },
            modifier = Modifier
                .fillMaxWidth()
                .testTag("pair_cancel_button"),
        )
    }
}

/**
 * PAIRED ✓ — the 200 ms icon-pop (plan §1.3: "PAIRED ✓(icon-pop 200ms)"),
 * who joined, the standing rule (linked ≠ permission), and — v0.52.0,
 * the Owner's per-tab sequence directive — the PERMISSION STEP ITSELF:
 * the wizard opens right here in the Add flow (once per PAIRED arrival,
 * modal per NAVIGATION_MAP §3: Back/“Later” dismisses without leaving
 * the flow). The inviter is the phone being helped — notifications +
 * assist + battery matter MOST on this side, so the sequence must not
 * end at a bare ✓ and push the setup to other tabs' cards.
 */
@Composable
private fun PairedDoneCard(vm: AddViewModel, claimedEmail: String?, onBack: () -> Unit) {
    val shown = animateFloatAsState(
        targetValue = 1f,
        animationSpec = tween(durationMillis = 200),
        label = "paired-pop",
    )
    // Auto-open once per PAIRED arrival (saveable: rotation never re-fires).
    var wizardOpen by rememberSaveable { mutableStateOf(true) }
    SectionCard(
        title = stringResource(R.string.ph_status_paired),
        modifier = Modifier.graphicsLayer {
            scaleX = shown.value
            scaleY = shown.value
            alpha = shown.value
        },
    ) {
        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .background(MaterialTheme.colorScheme.primary, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.CheckCircle,
                    contentDescription = stringResource(R.string.ph_status_paired),
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(40.dp),
                )
            }
        }
        Text(
            text = stringResource(R.string.pair_paired_with, claimedEmail ?: ""),
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        Text(
            text = stringResource(R.string.rel_always_permission),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        BigButton(
            text = stringResource(R.string.scan_wizard_btn),
            onClick = { wizardOpen = true },
            modifier = Modifier
                .fillMaxWidth()
                .testTag("pair_done_wizard_button"),
        )
        WideOutlinedButton(
            text = stringResource(R.string.cmn_ok),
            onClick = {
                vm.reset()
                onBack()
            },
            modifier = Modifier
                .fillMaxWidth()
                .testTag("pair_done_ok_button"),
        )
    }

    if (wizardOpen) {
        PermissionWizard(
            visible = true,
            onDismiss = { wizardOpen = false },
        )
    }
}

/** "Manufacturer Model" — the label stored with the invitation (AppNav's recipe). */
private fun deviceModelName(): String =
    ((Build.MANUFACTURER?.trim())?.plus(" ") ?: "") + (Build.MODEL ?: "")
