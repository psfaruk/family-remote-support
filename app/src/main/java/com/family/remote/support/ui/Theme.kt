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
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

// ── Palette — Royal Cobalt Blue & Ice Surface ─────────────────────────────

private val LightColors = lightColorScheme(
    primary = Color(0xFF0057D9),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFE6F0FF),
    onPrimaryContainer = Color(0xFF082B6B),
    secondary = Color(0xFF159947),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE4F6EC),
    onSecondaryContainer = Color(0xFF0B4622),
    tertiary = Color(0xFFE67E00),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFFF3DF),
    onTertiaryContainer = Color(0xFF663600),
    error = Color(0xFFDC2626),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFEE2E2),
    onErrorContainer = Color(0xFF7F1D1D),
    background = Color(0xFFF4F8FF),
    onBackground = Color(0xFF0F1E36),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF0F1E36),
    surfaceVariant = Color(0xFFEBF1FA),
    onSurfaceVariant = Color(0xFF516075),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF7FAFF),
    surfaceContainer = Color(0xFFEEF4FC),
    surfaceContainerHigh = Color(0xFFE5EDF8),
    surfaceContainerHighest = Color(0xFFDCE6F4),
    outline = Color(0xFF6E7F96),
    outlineVariant = Color(0xFFE2EAF5),
    inverseSurface = Color(0xFF1A2538),
    inverseOnSurface = Color(0xFFF1F5FB),
    inversePrimary = Color(0xFF9ECAFF),
    scrim = Color(0xFF000000),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF68A8FF),
    onPrimary = Color(0xFF04265D),
    primaryContainer = Color(0xFF103E8A),
    onPrimaryContainer = Color(0xFFDCEBFF),
    secondary = Color(0xFF4ADE80),
    onSecondary = Color(0xFF05381A),
    secondaryContainer = Color(0xFF114626),
    onSecondaryContainer = Color(0xFFC8F7DA),
    tertiary = Color(0xFFFBBF24),
    onTertiary = Color(0xFF422700),
    tertiaryContainer = Color(0xFF5C3800),
    onTertiaryContainer = Color(0xFFFFECC2),
    error = Color(0xFFF87171),
    onError = Color(0xFF4C0D0D),
    errorContainer = Color(0xFF6E1616),
    onErrorContainer = Color(0xFFFEE2E2),
    background = Color(0xFF0B1320),
    onBackground = Color(0xFFEEF3FB),
    surface = Color(0xFF131D2E),
    onSurface = Color(0xFFEEF3FB),
    surfaceVariant = Color(0xFF1E2B40),
    onSurfaceVariant = Color(0xFFA2B2C8),
    surfaceContainerLowest = Color(0xFF0D1624),
    surfaceContainerLow = Color(0xFF111B2B),
    surfaceContainer = Color(0xFF162235),
    surfaceContainerHigh = Color(0xFF1D2C43),
    surfaceContainerHighest = Color(0xFF253752),
    outline = Color(0xFF6C7D96),
    outlineVariant = Color(0xFF25344A),
    inverseSurface = Color(0xFFEEF3FB),
    inverseOnSurface = Color(0xFF131D2E),
    inversePrimary = Color(0xFF0057D9),
    scrim = Color(0xFF000000),
)

@Immutable
data class BrandPalette(
    val headerStart: Color,
    val headerEnd: Color,
    val onHeader: Color,
    val blueBg: Color,
    val blueFg: Color,
    val greenBg: Color,
    val greenFg: Color,
    val amberBg: Color,
    val amberFg: Color,
    val purpleBg: Color,
    val purpleFg: Color,
    val tealBg: Color,
    val tealFg: Color,
    val slateBg: Color,
    val slateFg: Color,
    val indigoBg: Color,
    val indigoFg: Color,
    val onlineDot: Color,
    val offlineDot: Color,
    val unreadDot: Color,
    val cardBorder: Color,
    val navIndicator: Color,
    val navActive: Color,
    val navInactive: Color,
)

private val LightBrandPalette = BrandPalette(
    headerStart = Color(0xFF0047B8),
    headerEnd = Color(0xFF0B66EB),
    onHeader = Color(0xFFFFFFFF),
    blueBg = Color(0xFFE9F2FF),
    blueFg = Color(0xFF0057D9),
    greenBg = Color(0xFFE4F6EC),
    greenFg = Color(0xFF159947),
    amberBg = Color(0xFFFFF3DF),
    amberFg = Color(0xFFE67E00),
    purpleBg = Color(0xFFF2EBFE),
    purpleFg = Color(0xFF7C3AED),
    tealBg = Color(0xFFE3F5F8),
    tealFg = Color(0xFF0891B2),
    slateBg = Color(0xFFEEF2F8),
    slateFg = Color(0xFF475569),
    indigoBg = Color(0xFFEBEFFE),
    indigoFg = Color(0xFF4F46E5),
    onlineDot = Color(0xFF16A34A),
    offlineDot = Color(0xFF64748B),
    unreadDot = Color(0xFFEF4444),
    cardBorder = Color(0xFFE3ECF7),
    navIndicator = Color(0xFFE7F0FF),
    navActive = Color(0xFF0057D9),
    navInactive = Color(0xFF536275),
)

private val DarkBrandPalette = BrandPalette(
    headerStart = Color(0xFF082252),
    headerEnd = Color(0xFF0F3B82),
    onHeader = Color(0xFFFFFFFF),
    blueBg = Color(0xFF152D54),
    blueFg = Color(0xFF74B3FF),
    greenBg = Color(0xFF123622),
    greenFg = Color(0xFF4ADE80),
    amberBg = Color(0xFF3E290D),
    amberFg = Color(0xFFFBBF24),
    purpleBg = Color(0xFF2B1C49),
    purpleFg = Color(0xFFC084FC),
    tealBg = Color(0xFF10363F),
    tealFg = Color(0xFF22D3EE),
    slateBg = Color(0xFF1E293B),
    slateFg = Color(0xFF94A3B8),
    indigoBg = Color(0xFF1F244D),
    indigoFg = Color(0xFF818CF8),
    onlineDot = Color(0xFF4ADE80),
    offlineDot = Color(0xFF94A3B8),
    unreadDot = Color(0xFFF87171),
    cardBorder = Color(0xFF233247),
    navIndicator = Color(0xFF153160),
    navActive = Color(0xFF74B3FF),
    navInactive = Color(0xFF94A3B8),
)

val LocalBrandColors = staticCompositionLocalOf { LightBrandPalette }

/** Gold attention color (permission panels, countdowns) — light variant. */
private val LightWarning = Color(0xFFD97706)

/** Gold attention color — dark variant. */
private val DarkWarning = Color(0xFFFBBF24)

val LocalWarningColor = staticCompositionLocalOf { LightWarning }

/** Guest clay tone (kind chips) — light variant. */
private val LightGuestTone = Color(0xFF7A6A58)

/** Guest clay tone — dark variant (lifted). */
private val DarkGuestTone = Color(0xFFB7A48D)

val LocalGuestTone = staticCompositionLocalOf { LightGuestTone }

// ── Type (the two density tiers) ───────────────────────────────────────────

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

val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

// ── Theme preference ──────────────────────────────────────────────────────

object ThemePrefBus {
    enum class Mode { SYSTEM, LIGHT, DARK }

    private const val PREFS = "theme_pref"
    private const val KEY_MODE = "mode"

    private val _mode = MutableStateFlow(Mode.SYSTEM)
    val mode: StateFlow<Mode> = _mode.asStateFlow()

    fun current(context: Context): Mode {
        val stored = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_MODE, null) ?: Mode.SYSTEM.name
        val parsed = Mode.entries.firstOrNull { it.name == stored } ?: Mode.SYSTEM
        _mode.value = parsed
        return parsed
    }

    fun persist(context: Context, mode: Mode) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_MODE, mode.name).apply()
        _mode.value = mode
    }
}

// ── Density preference ────────────────────────────────────────────────────

object DensityPrefBus {
    enum class Tier(val minPrimaryTargetDp: Int) { SENIOR(56), STANDARD(52) }

    private const val PREFS = "density_pref"
    private const val KEY_TIER = "tier"

    private val _tier = MutableStateFlow(Tier.SENIOR)
    val tier: StateFlow<Tier> = _tier.asStateFlow()

    fun current(context: Context): Tier {
        val stored = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_TIER, null) ?: Tier.SENIOR.name
        val parsed = Tier.entries.firstOrNull { it.name == stored } ?: Tier.SENIOR
        _tier.value = parsed
        return parsed
    }

    fun persist(context: Context, tier: Tier) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_TIER, tier.name).apply()
        _tier.value = tier
    }
}

val LocalDensityTier = staticCompositionLocalOf { DensityPrefBus.Tier.SENIOR }

// ── The theme ─────────────────────────────────────────────────────────────

@Composable
fun AppTheme(
    mode: ThemePrefBus.Mode? = null,
    tier: DensityPrefBus.Tier? = null,
    content: @Composable () -> Unit,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val resolvedMode = mode ?: run {
        remember(context) { ThemePrefBus.current(context) }
        ThemePrefBus.mode.collectAsState().value
    }
    val resolvedTier = tier ?: run {
        remember(context) { DensityPrefBus.current(context) }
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
        LocalBrandColors provides if (dark) DarkBrandPalette else LightBrandPalette,
        LocalDensityTier provides resolvedTier,
    ) {
        MaterialTheme(
            colorScheme = if (dark) DarkColors else LightColors,
            typography = if (resolvedTier == DensityPrefBus.Tier.SENIOR) SeniorTypography else StandardTypography,
            shapes = AppShapes,
            content = content,
        )
    }
}
