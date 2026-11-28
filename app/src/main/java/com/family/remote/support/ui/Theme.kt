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
 * ui/Theme.kt — Premium Blue visual identity.
 *
 * The approved redesign uses a restrained navy-blue primary, cool neutral
 * surfaces, muted green secondary states, and a warm gold attention accent.
 * Component APIs, navigation, persistence, and feature logic remain unchanged:
 * every screen continues to consume MaterialTheme.colorScheme roles, so this
 * single token update consistently reskins the complete app without touching
 * Firebase, pairing, location, notification, or WebRTC behavior.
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

// ── Palette — Premium Blue ────────────────────────────────────────────────

private val LightColors = lightColorScheme(
    primary = Color(0xFF2F4A6E),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFE5ECF5),
    onPrimaryContainer = Color(0xFF182B45),
    secondary = Color(0xFF5E8B7E),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFDDEBE5),
    onSecondaryContainer = Color(0xFF203A33),
    tertiary = Color(0xFFB98A2F),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFF3E8CE),
    onTertiaryContainer = Color(0xFF3D2B0C),
    error = Color(0xFFC04444),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFF8DEDE),
    onErrorContainer = Color(0xFF541919),
    background = Color(0xFFF7F8FA),
    onBackground = Color(0xFF182230),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF182230),
    surfaceVariant = Color(0xFFF0F3F7),
    onSurfaceVariant = Color(0xFF667085),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFAFBFC),
    surfaceContainer = Color(0xFFF3F5F8),
    surfaceContainerHigh = Color(0xFFEBEFF4),
    surfaceContainerHighest = Color(0xFFE3E8EF),
    outline = Color(0xFF8B96A6),
    outlineVariant = Color(0xFFDCE2EA),
    inverseSurface = Color(0xFF263548),
    inverseOnSurface = Color(0xFFF1F4F8),
    inversePrimary = Color(0xFFB8CBE3),
    scrim = Color(0xFF000000),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFB8CBE3),
    onPrimary = Color(0xFF1B304A),
    primaryContainer = Color(0xFF304967),
    onPrimaryContainer = Color(0xFFE5ECF5),
    secondary = Color(0xFFA8C9BC),
    onSecondary = Color(0xFF18372E),
    secondaryContainer = Color(0xFF31594D),
    onSecondaryContainer = Color(0xFFDDEBE5),
    tertiary = Color(0xFFE2BE72),
    onTertiary = Color(0xFF3A2A0D),
    tertiaryContainer = Color(0xFF5A451D),
    onTertiaryContainer = Color(0xFFF3E8CE),
    error = Color(0xFFF09A9A),
    onError = Color(0xFF4A1717),
    errorContainer = Color(0xFF6B2B2B),
    onErrorContainer = Color(0xFFFFDEDE),
    background = Color(0xFF101923),
    onBackground = Color(0xFFE7EDF5),
    surface = Color(0xFF172330),
    onSurface = Color(0xFFE7EDF5),
    surfaceVariant = Color(0xFF263545),
    onSurfaceVariant = Color(0xFFB1BECE),
    surfaceContainerLowest = Color(0xFF0C141D),
    surfaceContainerLow = Color(0xFF131F2B),
    surfaceContainer = Color(0xFF172330),
    surfaceContainerHigh = Color(0xFF202F3F),
    surfaceContainerHighest = Color(0xFF2A3A4B),
    outline = Color(0xFF8493A5),
    outlineVariant = Color(0xFF3B4B5D),
    inverseSurface = Color(0xFFE7EDF5),
    inverseOnSurface = Color(0xFF172330),
    inversePrimary = Color(0xFF2F4A6E),
    scrim = Color(0xFF000000),
)

/** Gold attention color (permission panels, countdowns) — light variant. */
private val LightWarning = Color(0xFFB98A2F)

/** Gold attention color — dark variant. */
private val DarkWarning = Color(0xFFE2BE72)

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
 * immediately — no restart), then installs the Premium Blue palette, the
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
