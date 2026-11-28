package com.family.remote.support.ui

import android.content.Context
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * ui/Theme.kt — the v2 master palette ("Morning Light", Concept B+ —
 * NEW_UI_DESIGN_SYSTEM.md §2/§4/§5, ADR-05, Owner-approved).
 *
 * The identity swap the Owner directed ("do not blindly reuse the previous
 * Clear Skies appearance"): a WARM paper-and-ink family surface with a calm
 * teal primary — senior-first, night-shift-safe (no blue-rich dark surfaces),
 * and distinct from the retired blue identity. Component APIs are UNCHANGED
 * (the redesign is a reskin + density layer on the proven component library,
 * not a rewrite): every screen still draws through
 * `MaterialTheme.colorScheme.*` ONLY — hardcoded colors on screens stay
 * forbidden (the ONE sanctioned exception: SecureQrPlate's black-on-white).
 *
 * The DENSITY TIER (B+'s two-tier system) is the second axis:
 *   • SENIOR (default): body 18/26, label 15/20, 64 dp primary targets —
 *     the elder-facing default (the product's binding constraint);
 *   • STANDARD: body 16/24, label 13/18, 56 dp primary targets — the
 *     supporter-dense variant of the SAME palette and components.
 * Tier = type/target scale + one-primary-per-screen only; both tiers share
 * tokens so nothing forks visually (enforced by this file + the component
 * review rule). The tier is chosen by the onboarding role emphasis and a
 * Settings toggle ("Larger, simpler layout") via [DensityPrefBus].
 *
 * Shape: chip 8 · button 12 · card 16 · featureCard 20 · dialog 22.
 * Warning (attention/countdowns) and the guest clay tone ship as
 * CompositionLocals — neither is a Material3 role.
 */

// ── Palette — "Morning Light" (Concept B) ─────────────────────────────────

private val LightColors = lightColorScheme(
    // primary: the calm teal (non-clinical, professional-warm)
    primary = Color(0xFF0E6E5C),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFC7EBDF),
    onPrimaryContainer = Color(0xFF07271F),
    // secondary: the muted sage companion (presence / secondary chips)
    secondary = Color(0xFF4E7A6B),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFD9EDE5),
    onSecondaryContainer = Color(0xFF1B362E),
    // tertiary: the amber attention accent (countdowns, unread, warm accents)
    tertiary = Color(0xFFC97B12),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFF5E1C0),
    onTertiaryContainer = Color(0xFF3A2603),
    // alert (spec token `alert`)
    error = Color(0xFFB3424E),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFF6DBDE),
    onErrorContainer = Color(0xFF4A0F14),
    // warm paper surfaces
    background = Color(0xFFFAF6EF),
    onBackground = Color(0xFF23211C),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF23211C),
    surfaceVariant = Color(0xFFEFE9DE),
    onSurfaceVariant = Color(0xFF6B6455),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF8F3EA),
    surfaceContainer = Color(0xFFF2EDE2),
    surfaceContainerHigh = Color(0xFFECE6DA),
    surfaceContainerHighest = Color(0xFFE6E0D2),
    outline = Color(0xFF8A8272),
    outlineVariant = Color(0xFFE5DFD3),
    inverseSurface = Color(0xFF2A2620),
    inverseOnSurface = Color(0xFFEDE7DC),
    inversePrimary = Color(0xFF34D6BC),
    scrim = Color(0xFF000000),
)

private val DarkColors = darkColorScheme(
    // warm charcoal dark (night-shift-safe: no blue-rich surfaces)
    primary = Color(0xFF34D6BC), // text-safe lift of the teal
    onPrimary = Color(0xFF0B241F),
    primaryContainer = Color(0xFF0F4A3E),
    onPrimaryContainer = Color(0xFFB7EBDD),
    secondary = Color(0xFFA3C4B6),
    onSecondary = Color(0xFF12281F),
    secondaryContainer = Color(0xFF27473D),
    onSecondaryContainer = Color(0xFFCFE7DC),
    tertiary = Color(0xFFE0A94E),
    onTertiary = Color(0xFF2A1B04),
    tertiaryContainer = Color(0xFF6B4E14),
    onTertiaryContainer = Color(0xFFF5DFB8),
    error = Color(0xFFE58A93),
    onError = Color(0xFF3B0A10),
    errorContainer = Color(0xFF6E2228),
    onErrorContainer = Color(0xFFF8D8DC),
    background = Color(0xFF1E1B17), // warm charcoal
    onBackground = Color(0xFFEDE7DC), // paper text lifted
    surface = Color(0xFF2A2620), // dark paper
    onSurface = Color(0xFFEDE7DC),
    surfaceVariant = Color(0xFF33302A),
    onSurfaceVariant = Color(0xFFB0A897),
    surfaceContainerLowest = Color(0xFF191713),
    surfaceContainerLow = Color(0xFF23201B),
    surfaceContainer = Color(0xFF2A2620),
    surfaceContainerHigh = Color(0xFF33302A),
    surfaceContainerHighest = Color(0xFF3B372F),
    outline = Color(0xFF8A8272),
    outlineVariant = Color(0xFF4A443A),
    inverseSurface = Color(0xFFEDE7DC),
    inverseOnSurface = Color(0xFF2A2620),
    inversePrimary = Color(0xFF0E6E5C),
    scrim = Color(0xFF000000),
)

/** Amber attention color (permission panels, countdowns) — light variant. */
private val LightWarning = Color(0xFFC97B12)

/** Amber attention color — dark variant. */
private val DarkWarning = Color(0xFFE0A94E)

/**
 * The warning tone, provided by [AppTheme]. Screens read it as
 * `LocalWarningColor.current` — never a hex literal.
 */
val LocalWarningColor = staticCompositionLocalOf { LightWarning }

/** Guest clay tone (kind chips) — light variant. */
private val LightGuestTone = Color(0xFF7A6A58)

/** Guest clay tone — dark variant (lifted). */
private val DarkGuestTone = Color(0xFFB7A48D)

/** The guest-clay kind tone, provided by [AppTheme] (not a Material3 role). */
val LocalGuestTone = staticCompositionLocalOf { LightGuestTone }

// ── Type (the two density tiers) ───────────────────────────────────────────

/** SENIOR tier (default): body 18/26 · label 15/20 (NEW_UI_DESIGN_SYSTEM §5). */
val SeniorTypography = Typography(
    titleLarge = TextStyle(fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.Bold),
    titleMedium = TextStyle(fontSize = 18.sp, lineHeight = 26.sp, fontWeight = FontWeight.SemiBold),
    titleSmall = TextStyle(fontSize = 16.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontSize = 18.sp, lineHeight = 26.sp, fontWeight = FontWeight.Normal),
    bodyMedium = TextStyle(fontSize = 16.sp, lineHeight = 24.sp, fontWeight = FontWeight.Normal),
    bodySmall = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Normal),
    labelLarge = TextStyle(fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold),
    labelMedium = TextStyle(fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium),
    labelSmall = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium),
)

/** STANDARD tier: body 16/24 · label 13/18 — the same roles, a step calmer. */
val StandardTypography = Typography(
    titleLarge = TextStyle(fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.Bold),
    titleMedium = TextStyle(fontSize = 17.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold),
    titleSmall = TextStyle(fontSize = 15.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 24.sp, fontWeight = FontWeight.Normal),
    bodyMedium = TextStyle(fontSize = 15.sp, lineHeight = 22.sp, fontWeight = FontWeight.Normal),
    bodySmall = TextStyle(fontSize = 13.sp, lineHeight = 19.sp, fontWeight = FontWeight.Normal),
    labelLarge = TextStyle(fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold),
    labelMedium = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium),
    labelSmall = TextStyle(fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.Medium),
)

// ── Shape ─────────────────────────────────────────────────────────────────

/** chip 8 · button 12 · card 16 · featureCard 20 · dialog 22. */
val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(22.dp),
)

// ── Theme preference ──────────────────────────────────────────────────────

/**
 * Remembered day/night choice (set_theme_info's contract). The Settings rows
 * write this; the shell honors the stored value on every launch and applies a
 * change IMMEDIATELY (W6: the mode is collected from the live flow).
 */
object ThemePrefBus {
    enum class Mode { SYSTEM, LIGHT, DARK }

    private const val PREFS = "theme_pref"
    private const val KEY_MODE = "mode"

    private val _mode = MutableStateFlow(Mode.SYSTEM)

    /** The live choice. */
    val mode: StateFlow<Mode> = _mode.asStateFlow()

    /** The persisted choice (defensive: an unknown stored value → SYSTEM). */
    fun current(context: Context): Mode {
        val stored = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_MODE, null) ?: Mode.SYSTEM.name
        val parsed = Mode.entries.firstOrNull { it.name == stored } ?: Mode.SYSTEM
        _mode.value = parsed
        return parsed
    }

    /** Remember the choice (Settings → Preferences → Theme rows). */
    fun persist(context: Context, mode: Mode) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_MODE, mode.name).apply()
        _mode.value = mode
    }
}

// ── Density preference (v2 B+ — the two-tier system) ─────────────────────

/**
 * The v2 density tier: SENIOR (default — the elder persona is the binding
 * constraint) vs STANDARD (supporter-dense screens). Onboarding's role
 * emphasis seeds it; Settings' "Larger, simpler layout" toggle flips it; the
 * change applies live (the flow is collected in [AppTheme]).
 */
object DensityPrefBus {
    /** The tier's primary minimum touch target: 64 dp senior · 56 dp standard. */
    enum class Tier(val minPrimaryTargetDp: Int) { SENIOR(64), STANDARD(56) }

    private const val PREFS = "density_pref"
    private const val KEY_TIER = "tier"

    private val _tier = MutableStateFlow(Tier.SENIOR)

    /** The live choice. */
    val tier: StateFlow<Tier> = _tier.asStateFlow()

    /** The persisted choice (defensive: an unknown stored value → SENIOR). */
    fun current(context: Context): Tier {
        val stored = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_TIER, null) ?: Tier.SENIOR.name
        val parsed = Tier.entries.firstOrNull { it.name == stored } ?: Tier.SENIOR
        _tier.value = parsed
        return parsed
    }

    /** Remember the choice (onboarding role emphasis / Settings toggle). */
    fun persist(context: Context, tier: Tier) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_TIER, tier.name).apply()
        _tier.value = tier
    }
}

/** The tier in composition — components read target sizes from it. */
val LocalDensityTier = staticCompositionLocalOf { DensityPrefBus.Tier.SENIOR }

// ── The theme ─────────────────────────────────────────────────────────────

/**
 * The one theme every screen composes inside. Resolves the persisted theme
 * mode and density tier against live flows (a Settings change applies
 * immediately — no restart), then installs the Morning Light palette, the
 * tier's type scale, the shape ladder, and the warning/clay tones. Explicit
 * [mode]/[tier] callers (previews) still win.
 */
@Composable
fun AppTheme(
    mode: ThemePrefBus.Mode? = null,
    tier: DensityPrefBus.Tier? = null,
    content: @Composable () -> Unit,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val resolvedMode = mode ?: run {
        remember(context) { ThemePrefBus.current(context) } // seed the flow from prefs
        ThemePrefBus.mode.collectAsState().value
    }
    val resolvedTier = tier ?: run {
        remember(context) { DensityPrefBus.current(context) } // seed the flow from prefs
        DensityPrefBus.tier.collectAsState().value
    }
    val dark = when (resolvedMode) {
        ThemePrefBus.Mode.SYSTEM -> isSystemInDarkTheme()
        ThemePrefBus.Mode.LIGHT -> false
        ThemePrefBus.Mode.DARK -> true
    }
    CompositionLocalProvider(
        LocalWarningColor provides if (dark) DarkWarning else LightWarning,
        LocalGuestTone provides if (dark) DarkGuestTone else LightGuestTone,
        LocalDensityTier provides resolvedTier,
    ) {
        MaterialTheme(
            colorScheme = if (dark) DarkColors else LightColors,
            typography = if (resolvedTier == DensityPrefBus.Tier.SENIOR) SeniorTypography else StandardTypography,
            shapes = AppShapes,
            content = content
        )
    }
}
