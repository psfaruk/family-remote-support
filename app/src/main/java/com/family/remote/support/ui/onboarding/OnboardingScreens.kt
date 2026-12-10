package com.family.remote.support.ui.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.family.remote.support.R
import com.family.remote.support.ui.LangPrefBus
import com.family.remote.support.ui.components.BigButton
import com.family.remote.support.ui.components.PremiumPageHeader
import com.family.remote.support.ui.components.WideOutlinedButton

/**
 * v2 (Phase 5) — the two onboarding screens (journey §1, ADR-04).
 *
 * WELCOME: three value slides + the language selector (Bangla default —
 * a first-run elder reads বাংলা from the very first frame; the switch is
 * LIVE via MainActivity's LocalContext override, F9). ZERO Android
 * permissions are requested here — the permission matrix doctrine ("ask at
 * the step that needs it") is untouched.
 *
 * ROLE: "Who will you mostly be?" — the answer sets the density tier and
 * Home emphasis ONLY (Onboarding.roleToDefaultTier); it never changes what
 * is allowed. Skip (on welcome) word-of-mouth users straight to Home with
 * the senior-tier default; the flag makes every later launch go straight
 * Home.
 */
@Composable
fun OnboardingWelcomeScreen(
    onNext: () -> Unit,
    onSkip: () -> Unit,
) {
    var page by rememberSaveable { mutableStateOf(0) }
    var langOpen by remember { mutableStateOf(false) }
    val slide = when (page) {
        0 -> R.string.ob_s1_title to R.string.ob_s1_body
        1 -> R.string.ob_s2_title to R.string.ob_s2_body
        else -> R.string.ob_s3_title to R.string.ob_s3_body
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 520.dp)
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            verticalArrangement = Arrangement.Center,
        ) {
        PremiumPageHeader(
            title = stringResource(slide.first),
            subtitle = stringResource(slide.second),
            icon = Icons.Filled.Favorite,
        )
        Spacer(Modifier.height(24.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            modifier = Modifier.fillMaxWidth(),
        ) {
            repeat(3) { i ->
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .background(
                            color = if (i <= page) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.outlineVariant,
                            shape = CircleShape,
                        )
                )
            }
        }
        Spacer(Modifier.height(32.dp))

        // The language selector — the FIRST thing a non-Bangla reader needs.
        LanguageRow(onOpen = { langOpen = true })

        Spacer(Modifier.height(24.dp))
        BigButton(
            text = stringResource(if (page < 2) R.string.ob_next else R.string.ob_start),
            onClick = { if (page < 2) page += 1 else onNext() },
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(8.dp))
            WideOutlinedButton(
                text = stringResource(R.string.ob_skip),
                onClick = onSkip,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }

    if (langOpen) {
        OnboardingLanguageDialog(onDismiss = { langOpen = false })
    }
}

@Composable
private fun LanguageRow(onOpen: () -> Unit) {
    val tag by LangPrefBus.tag.collectAsState()
    Surface(
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button, onClick = onOpen)
                .padding(16.dp),
        ) {
            Text(
                text = stringResource(R.string.ob_lang_row, LangPrefBus.languageNames[tag] ?: tag),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

/** The same 15-language list Settings shows — persist is LIVE (F9). */
@Composable
private fun OnboardingLanguageDialog(onDismiss: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val currentTag by LangPrefBus.tag.collectAsState()
    androidx.compose.ui.window.Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surface,
        ) {
            Column(
                modifier = Modifier
                    .heightIn(max = 520.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
            ) {
                Text(
                    text = stringResource(R.string.set_lang_info),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
                LangPrefBus.availableTags.forEach { tag ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(
                                role = Role.RadioButton,
                                onClick = {
                                    LangPrefBus.persist(context, tag)
                                },
                            )
                            .padding(vertical = 10.dp),
                    ) {
                        RadioButton(selected = tag == currentTag, onClick = null)
                        Text(
                            text = LangPrefBus.languageNames[tag] ?: tag,
                            style = MaterialTheme.typography.bodyLarge,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun OnboardingRoleScreen(
    onChoose: (role: String) -> Unit,
) {
    var chosen by rememberSaveable { mutableStateOf<String?>(null) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 520.dp)
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            verticalArrangement = Arrangement.Center,
        ) {
        PremiumPageHeader(
            title = stringResource(R.string.ob_role_title),
            subtitle = stringResource(R.string.ob_role_both),
            icon = Icons.Filled.Person,
        )
        Spacer(Modifier.height(16.dp))

        RoleCard(
            selected = chosen == Onboarding.ROLE_SUPPORTED,
            icon = { Icon(Icons.Filled.Person, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
            title = stringResource(R.string.ob_role_supported_t),
            body = stringResource(R.string.ob_role_supported_d),
            onClick = { chosen = Onboarding.ROLE_SUPPORTED },
        )
        Spacer(Modifier.height(12.dp))
        RoleCard(
            selected = chosen == Onboarding.ROLE_SUPPORTING,
            icon = { Icon(Icons.Filled.Favorite, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
            title = stringResource(R.string.ob_role_supporting_t),
            body = stringResource(R.string.ob_role_supporting_d),
            onClick = { chosen = Onboarding.ROLE_SUPPORTING },
        )

        Spacer(Modifier.height(16.dp))
        Text(
            text = stringResource(R.string.ob_role_both),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(24.dp))
            BigButton(
                text = stringResource(R.string.ob_role_continue),
                enabled = chosen != null,
                onClick = { chosen?.let(onChoose) },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun RoleCard(
    selected: Boolean,
    icon: @Composable () -> Unit,
    title: String,
    body: String,
    onClick: () -> Unit,
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = if (selected) MaterialTheme.colorScheme.primaryContainer
        else MaterialTheme.colorScheme.surface,
        border = androidx.compose.foundation.BorderStroke(
            width = if (selected) 2.dp else 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.outlineVariant,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.padding(20.dp),
        ) {
            icon()
            Column {
                Text(text = title, style = MaterialTheme.typography.titleSmall)
                Text(
                    text = body,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
