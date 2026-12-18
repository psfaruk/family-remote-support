package com.family.remote.support.ui.onboarding

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.family.remote.support.R
import com.family.remote.support.ui.LangPrefBus
import com.family.remote.support.ui.LocalBrandColors
import com.family.remote.support.ui.components.AppIcons
import com.family.remote.support.ui.components.PastelCircleIcon
import com.family.remote.support.ui.components.PrimaryPillButton
import com.family.remote.support.ui.components.SecondaryPillButton
import com.family.remote.support.ui.components.WhiteCard

/**
 * First-run onboarding screens matching the Royal-Blue & Ice-White reference
 * visual language (Image 5 hero banner + curved white sheet).
 */
@Composable
fun OnboardingWelcomeScreen(
    onNext: () -> Unit,
    onSkip: () -> Unit,
) {
    val brand = LocalBrandColors.current
    var page by rememberSaveable { mutableIntStateOf(0) }
    var langOpen by remember { mutableStateOf(false) }
    val slide = when (page) {
        0 -> R.string.ob_s1_title to R.string.ob_s1_body
        1 -> R.string.ob_s2_title to R.string.ob_s2_body
        else -> R.string.ob_s3_title to R.string.ob_s3_body
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(brand.headerStart, brand.headerEnd),
                )
            ),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(horizontal = 24.dp, vertical = 16.dp),
        ) {
            Surface(
                shape = CircleShape,
                color = Color.White,
                shadowElevation = 4.dp,
                modifier = Modifier.size(56.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = AppIcons.FamilyHouseEmblem,
                        contentDescription = null,
                        tint = Color(0xFF0047B8),
                        modifier = Modifier.size(32.dp),
                    )
                }
            }
            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.ExtraBold,
                color = brand.onHeader,
                textAlign = TextAlign.Center,
            )
            Text(
                text = stringResource(R.string.splash_tagline),
                style = MaterialTheme.typography.labelLarge,
                color = brand.onHeader.copy(alpha = 0.90f),
                textAlign = TextAlign.Center,
            )
        }

        Surface(
            color = MaterialTheme.colorScheme.background,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .widthIn(max = 520.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 20.dp),
            ) {
                Image(
                    painter = painterResource(R.drawable.img_splash_family),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(190.dp)
                        .clip(RoundedCornerShape(22.dp)),
                )

                WhiteCard {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(18.dp),
                    ) {
                        Text(
                            text = stringResource(slide.first),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                        )
                        Text(
                            text = stringResource(slide.second),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    repeat(3) { i ->
                        Box(
                            modifier = Modifier
                                .size(if (i == page) 12.dp else 9.dp)
                                .background(
                                    color = if (i <= page) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.outlineVariant,
                                    shape = CircleShape,
                                )
                        )
                    }
                }

                LanguageRow(onOpen = { langOpen = true })

                PrimaryPillButton(
                    text = stringResource(if (page < 2) R.string.ob_next else R.string.ob_start),
                    onClick = { if (page < 2) page += 1 else onNext() },
                )
                SecondaryPillButton(
                    text = stringResource(R.string.ob_skip),
                    onClick = onSkip,
                )
            }
        }
    }

    if (langOpen) {
        OnboardingLanguageDialog(onDismiss = { langOpen = false })
    }
}

@Composable
private fun LanguageRow(onOpen: () -> Unit) {
    val brand = LocalBrandColors.current
    val tag by LangPrefBus.tag.collectAsState()
    WhiteCard(
        modifier = Modifier
            .clip(RoundedCornerShape(20.dp))
            .clickable(role = Role.Button, onClick = onOpen),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            PastelCircleIcon(
                icon = AppIcons.Globe,
                bgColor = brand.purpleBg,
                iconTint = brand.purpleFg,
                size = 38.dp,
                iconSize = 20.dp,
            )
            Text(
                text = stringResource(R.string.ob_lang_row, LangPrefBus.languageNames[tag] ?: tag),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun OnboardingLanguageDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val currentTag by LangPrefBus.tag.collectAsState()
    Dialog(onDismissRequest = onDismiss) {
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
                            .heightIn(min = 48.dp)
                            .clickable(
                                role = Role.RadioButton,
                                onClick = {
                                    LangPrefBus.persist(context, tag)
                                    onDismiss()
                                },
                            )
                            .padding(vertical = 8.dp),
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
    val brand = LocalBrandColors.current
    var chosen by rememberSaveable { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(brand.headerStart, brand.headerEnd),
                )
            ),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(horizontal = 24.dp, vertical = 22.dp),
        ) {
            Text(
                text = stringResource(R.string.ob_role_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = brand.onHeader,
                textAlign = TextAlign.Center,
            )
            Text(
                text = stringResource(R.string.ob_role_both),
                style = MaterialTheme.typography.bodyMedium,
                color = brand.onHeader.copy(alpha = 0.9f),
                textAlign = TextAlign.Center,
            )
        }

        Surface(
            color = MaterialTheme.colorScheme.background,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .widthIn(max = 520.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                RoleCard(
                    selected = chosen == Onboarding.ROLE_SUPPORTED,
                    icon = {
                        PastelCircleIcon(
                            icon = Icons.Filled.Person,
                            bgColor = brand.blueBg,
                            iconTint = brand.blueFg,
                            size = 44.dp,
                            iconSize = 22.dp,
                        )
                    },
                    title = stringResource(R.string.ob_role_supported_t),
                    body = stringResource(R.string.ob_role_supported_d),
                    onClick = { chosen = Onboarding.ROLE_SUPPORTED },
                )

                RoleCard(
                    selected = chosen == Onboarding.ROLE_SUPPORTING,
                    icon = {
                        PastelCircleIcon(
                            icon = Icons.Filled.Favorite,
                            bgColor = brand.greenBg,
                            iconTint = brand.greenFg,
                            size = 44.dp,
                            iconSize = 22.dp,
                        )
                    },
                    title = stringResource(R.string.ob_role_supporting_t),
                    body = stringResource(R.string.ob_role_supporting_d),
                    onClick = { chosen = Onboarding.ROLE_SUPPORTING },
                )

                Text(
                    text = stringResource(R.string.ob_done_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )

                Spacer(Modifier.height(8.dp))
                PrimaryPillButton(
                    text = stringResource(R.string.ob_role_continue),
                    enabled = chosen != null,
                    onClick = { chosen?.let(onChoose) },
                )
            }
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
    val brand = LocalBrandColors.current
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = if (selected) brand.blueBg else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (selected) 2.dp else 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else brand.cardBorder,
        ),
        shadowElevation = if (selected) 3.dp else 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .clickable(role = Role.Button, onClick = onClick),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.padding(18.dp),
        ) {
            icon()
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = body,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
