package com.glassfinderpro.aakif.ui.theme

import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

enum class AppThemeMode(
    val key: String,
    val label: String,
    val subtitle: String,
    val isDark: Boolean
) {
    SYSTEM("system", "System Auto", "Follows device theme", false),
    PURE_LIGHT("pure_light", "Pure Light", "Crisp daylight slate", false),
    WARM_PAPER("warm_paper", "Warm Paper", "Soft studio paper", false),
    PRO_DARK("pro_dark", "Pro Dark", "Cool slate dark", true),
    AMOLED("amoled", "AMOLED", "True #000000 OLED", true),
    MIDNIGHT_NAVY("midnight_navy", "Midnight Navy", "Deep executive navy", true),
    FOREST_SLATE("forest_slate", "Forest Slate", "Calm emerald slate", true);

    companion object {
        fun normalizeKey(raw: String?): String = when (raw?.lowercase()?.trim()) {
            "pure_light", "light" -> PURE_LIGHT.key
            "warm_paper", "cream" -> WARM_PAPER.key
            "pro_dark", "dark" -> PRO_DARK.key
            "amoled" -> AMOLED.key
            "midnight_navy", "navy" -> MIDNIGHT_NAVY.key
            "forest_slate", "forest" -> FOREST_SLATE.key
            else -> SYSTEM.key
        }

        fun fromKey(raw: String?): AppThemeMode = when (normalizeKey(raw)) {
            PURE_LIGHT.key -> PURE_LIGHT
            WARM_PAPER.key -> WARM_PAPER
            PRO_DARK.key -> PRO_DARK
            AMOLED.key -> AMOLED
            MIDNIGHT_NAVY.key -> MIDNIGHT_NAVY
            FOREST_SLATE.key -> FOREST_SLATE
            else -> SYSTEM
        }
    }
}

enum class MotionProfile(val key: String, val label: String, val description: String) {
    ULTRA_SMOOTH("ultra_smooth", "Smooth", "Fluid Material motion & transitions"),
    SNAPPY_FAST("snappy_fast", "Snappy Fast", "Crisp 110ms shop-floor speed"),
    ZERO_MOTION("zero_motion", "Reduced / Off", "Instant swaps for max battery");

    companion object {
        fun fromKey(key: String?): MotionProfile = when (key?.lowercase()?.trim()) {
            "snappy_fast", "snappy" -> SNAPPY_FAST
            "zero_motion", "zero", "off", "reduced" -> ZERO_MOTION
            else -> ULTRA_SMOOTH
        }
    }
}

enum class NeoStylePreset(
    val key: String,
    val label: String,
    val borderWidth: Dp,
    val shadowOffsetX: Dp,
    val shadowOffsetY: Dp,
    val elevationDp: Dp
) {
    BOLD_BRUTAL("bold_brutal", "Elevated Soft", 0.5.dp, 0.dp, 0.dp, 2.dp),
    SLEEK_MODERN("sleek_modern", "Clean Outlined", 1.dp, 0.dp, 0.dp, 0.dp),
    CLEAN_FLAT("clean_flat", "Tonal Flat", 0.dp, 0.dp, 0.dp, 0.dp);

    companion object {
        fun fromKey(key: String?): NeoStylePreset = when (key?.lowercase()?.trim()) {
            "bold_brutal", "elevated", "elevated_soft" -> BOLD_BRUTAL
            "clean_flat", "flat", "tonal", "tonal_flat" -> CLEAN_FLAT
            "sleek_modern", "sleek", "outlined", "clean_outlined" -> SLEEK_MODERN
            else -> SLEEK_MODERN
        }
    }
}

enum class GrainTextureMode(val key: String, val label: String) {
    FULL("full", "Tonal"),
    SUBTLE("subtle", "Soft"),
    OFF("off", "Off");

    companion object {
        fun fromKey(key: String?): GrainTextureMode = when (key?.lowercase()?.trim()) {
            "full" -> FULL
            "subtle" -> SUBTLE
            else -> OFF
        }
    }
}

enum class HapticStrength(val key: String, val label: String) {
    OFF("off", "Off"),
    LIGHT("light", "Light"),
    STRONG("strong", "Standard");

    companion object {
        fun fromKey(key: String?): HapticStrength = when (key?.lowercase()?.trim()) {
            "off" -> OFF
            "light" -> LIGHT
            else -> STRONG
        }
    }
}

enum class ImageLoadMode(val key: String, val label: String, val description: String) {
    AUTO_HD("auto_hd", "Ultra HD", "Hardware ARGB_8888 razor-sharp photos"),
    FAST_LIGHT("fast_light", "Data Saver", "Compact thumbnails for rapid scroll"),
    TEXT_ONLY_TURBO("text_only_turbo", "Text Turbo", "Skips images for instant loading");

    companion object {
        fun fromKey(key: String?): ImageLoadMode = when (key?.lowercase()?.trim()) {
            "fast_light", "fast", "data_saver" -> FAST_LIGHT
            "text_only_turbo", "text_only", "turbo" -> TEXT_ONLY_TURBO
            else -> AUTO_HD
        }
    }
}

enum class CatalogLayoutMode(val key: String, val label: String) {
    LIST("list", "List"),
    COMPACT("compact", "Compact"),
    GRID_2_COL("grid_2_col", "2-Col Grid");

    companion object {
        fun fromKey(key: String?): CatalogLayoutMode = when (key?.lowercase()?.trim()) {
            "compact" -> COMPACT
            "grid_2_col", "grid" -> GRID_2_COL
            else -> LIST
        }
    }
}

fun performConfiguredHaptic(view: View?, strength: HapticStrength, isPrimaryAction: Boolean = false) {
    if (view == null || strength == HapticStrength.OFF) return
    try {
        val code = when (strength) {
            HapticStrength.OFF -> return
            HapticStrength.LIGHT -> HapticFeedbackConstants.CLOCK_TICK
            HapticStrength.STRONG -> {
                if (isPrimaryAction) {
                    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M) {
                        HapticFeedbackConstants.CONTEXT_CLICK
                    } else {
                        HapticFeedbackConstants.KEYBOARD_TAP
                    }
                } else {
                    HapticFeedbackConstants.KEYBOARD_TAP
                }
            }
        }
        view.performHapticFeedback(code)
    } catch (_: Throwable) {}
}

@Immutable
data class AppDesignConfig(
    val cardStyle: String = "sleek",
    val cornerRadiusDp: Int = 14,
    val fontSize: String = "medium",
    val isCompact: Boolean = false,
    val reduceAnimations: Boolean = false,
    val smoothAnimations: Boolean = true
)

@Immutable
data class AppUiConfig(
    val themeMode: String = AppThemeMode.SYSTEM.key,
    val accentColor: String = "cobalt",
    val cardStyle: String = "sleek",
    val cornerRadiusDp: Int = 14,
    val fontSize: String = "medium",
    val isCompact: Boolean = false,
    val reduceAnimations: Boolean = false,
    val smoothAnimations: Boolean = true,
    val motionProfile: MotionProfile = MotionProfile.ULTRA_SMOOTH,
    val highRefreshRate: Boolean = true,
    val neoStylePreset: NeoStylePreset = NeoStylePreset.SLEEK_MODERN,
    val grainTextureMode: GrainTextureMode = GrainTextureMode.OFF,
    val hapticStrength: HapticStrength = HapticStrength.STRONG,
    val imageLoadMode: ImageLoadMode = ImageLoadMode.AUTO_HD,
    val catalogLayoutMode: CatalogLayoutMode = CatalogLayoutMode.LIST
) {
    val borderWidth: Dp get() = neoStylePreset.borderWidth
    val shadowOffsetX: Dp get() = neoStylePreset.shadowOffsetX
    val shadowOffsetY: Dp get() = neoStylePreset.shadowOffsetY
    val cardElevation: Dp get() = neoStylePreset.elevationDp
    val hasShadow: Boolean get() = false
    val animationsDisabled: Boolean get() = reduceAnimations || motionProfile == MotionProfile.ZERO_MOTION
}

val LocalDesignConfig = staticCompositionLocalOf { AppDesignConfig() }
val LocalAppUiConfig = staticCompositionLocalOf { AppUiConfig() }

/**
 * 10 curated Material 3 executive accents. Default is Cobalt Blue.
 */
enum class NeoAccent(
    val key: String,
    val displayName: String,
    val color: Color
) {
    COBALT("cobalt", "Cobalt", AccentCobalt),
    EMERALD("emerald", "Emerald", AccentEmerald),
    INDIGO("indigo", "Indigo", AccentIndigo),
    CORAL("coral", "Coral", AccentCoral),
    TEAL("teal", "Teal", AccentTeal),
    AMBER("amber", "Amber", AccentAmber),
    ROSE("rose", "Rose", AccentRose),
    VIOLET("violet", "Violet", AccentViolet),
    CYAN("cyan", "Cyan", AccentCyan),
    GRAPHITE("graphite", "Graphite", AccentGraphite);

    companion object {
        fun normalizeKey(key: String?): String = when (key?.lowercase()?.trim()) {
            "cobalt", "blue" -> COBALT.key
            "emerald", "green", "lime" -> EMERALD.key
            "indigo" -> INDIGO.key
            "coral" -> CORAL.key
            "teal" -> TEAL.key
            "amber", "orange" -> AMBER.key
            "rose", "pink" -> ROSE.key
            "violet", "purple" -> VIOLET.key
            "cyan" -> CYAN.key
            "graphite", "slate" -> GRAPHITE.key
            else -> COBALT.key
        }

        fun fromKey(key: String?): NeoAccent = when (normalizeKey(key)) {
            COBALT.key -> COBALT
            EMERALD.key -> EMERALD
            INDIGO.key -> INDIGO
            CORAL.key -> CORAL
            TEAL.key -> TEAL
            AMBER.key -> AMBER
            ROSE.key -> ROSE
            VIOLET.key -> VIOLET
            CYAN.key -> CYAN
            GRAPHITE.key -> GRAPHITE
            else -> COBALT
        }
    }
}

fun contrastOnAccent(accent: Color): Color {
    val lum = accent.luminance()
    val whiteContrast = (1.05f) / (lum + 0.05f)
    val darkContrast = (lum + 0.05f) / (NeoInkDark.luminance() + 0.05f)
    return if (darkContrast >= whiteContrast) NeoInkDark else NeoInkLight
}

object NeoDimens {
    val BorderWidth: Dp = 1.dp
    val ThinDividerWidth: Dp = 1.dp
    val ShadowOffsetX: Dp = 0.dp
    val ShadowOffsetY: Dp = 0.dp

    val CardRadius: Dp = 14.dp
    val SecondaryCardRadius: Dp = 12.dp
    val ButtonRadius: Dp = 12.dp
    val ChipRadius: Dp = 10.dp
    val IconBoxRadius: Dp = 12.dp
    val LeadingIconRadius: Dp = 10.dp
    val StickerRadius: Dp = 8.dp

    val ScreenPadding: Dp = 16.dp
    val CardSpacing: Dp = 12.dp
    val CardInnerPadding: Dp = 16.dp
}

@Immutable
data class NeoColors(
    val isDark: Boolean,
    val isAmoled: Boolean = false,
    val background: Color,
    val card: Color,
    val secondaryCard: Color,
    val surfaceContainerHigh: Color = secondaryCard,
    val border: Color,
    val shadow: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val selectedChipBg: Color,
    val selectedChipText: Color,
    val switchOffTrack: Color,
    val switchKnob: Color,
    val divider: Color,
    val accent: Color,
    val onAccent: Color,
    val accentContainer: Color = accent.copy(alpha = if (isDark) 0.22f else 0.12f),
    val onAccentContainer: Color = if (isDark) textPrimary else accent,
    val error: Color
)

private fun buildColors(
    isDark: Boolean,
    isAmoled: Boolean,
    background: Color,
    card: Color,
    secondaryCard: Color,
    surfaceContainerHigh: Color,
    border: Color,
    shadow: Color,
    textPrimary: Color,
    textSecondary: Color,
    selectedChipBg: Color,
    selectedChipText: Color,
    switchOffTrack: Color,
    switchKnob: Color,
    divider: Color,
    accent: Color
): NeoColors {
    val container = accent.copy(alpha = if (isDark) 0.20f else 0.12f)
    val onContainer = if (isDark) Color(0xFFF8FAFC) else accent
    return NeoColors(
        isDark = isDark,
        isAmoled = isAmoled,
        background = background,
        card = card,
        secondaryCard = secondaryCard,
        surfaceContainerHigh = surfaceContainerHigh,
        border = border,
        shadow = shadow,
        textPrimary = textPrimary,
        textSecondary = textSecondary,
        selectedChipBg = selectedChipBg,
        selectedChipText = selectedChipText,
        switchOffTrack = switchOffTrack,
        switchKnob = switchKnob,
        divider = divider,
        accent = accent,
        onAccent = contrastOnAccent(accent),
        accentContainer = container,
        onAccentContainer = onContainer,
        error = NeoError
    )
}

fun pureLightColors(accent: Color): NeoColors = buildColors(
    isDark = false,
    isAmoled = false,
    background = PureLightBackground,
    card = PureLightCard,
    secondaryCard = PureLightSecondaryCard,
    surfaceContainerHigh = PureLightContainerHigh,
    border = PureLightBorder,
    shadow = PureLightShadow,
    textPrimary = PureLightTextPrimary,
    textSecondary = PureLightTextSecondary,
    selectedChipBg = accent,
    selectedChipText = contrastOnAccent(accent),
    switchOffTrack = PureLightSwitchOffTrack,
    switchKnob = PureLightCard,
    divider = PureLightDivider,
    accent = accent
)

fun warmPaperColors(accent: Color): NeoColors = buildColors(
    isDark = false,
    isAmoled = false,
    background = WarmPaperBackground,
    card = WarmPaperCard,
    secondaryCard = WarmPaperSecondaryCard,
    surfaceContainerHigh = WarmPaperContainerHigh,
    border = WarmPaperBorder,
    shadow = WarmPaperShadow,
    textPrimary = WarmPaperTextPrimary,
    textSecondary = WarmPaperTextSecondary,
    selectedChipBg = accent,
    selectedChipText = contrastOnAccent(accent),
    switchOffTrack = WarmPaperSwitchOffTrack,
    switchKnob = WarmPaperCard,
    divider = WarmPaperDivider,
    accent = accent
)

fun proDarkColors(accent: Color): NeoColors = buildColors(
    isDark = true,
    isAmoled = false,
    background = ProDarkBackground,
    card = ProDarkCard,
    secondaryCard = ProDarkSecondaryCard,
    surfaceContainerHigh = ProDarkContainerHigh,
    border = ProDarkBorder,
    shadow = ProDarkShadow,
    textPrimary = ProDarkTextPrimary,
    textSecondary = ProDarkTextSecondary,
    selectedChipBg = accent,
    selectedChipText = contrastOnAccent(accent),
    switchOffTrack = ProDarkSwitchOffTrack,
    switchKnob = ProDarkTextPrimary,
    divider = ProDarkDivider,
    accent = accent
)

fun amoledColors(accent: Color): NeoColors = buildColors(
    isDark = true,
    isAmoled = true,
    background = AmoledBackground,
    card = AmoledCard,
    secondaryCard = AmoledSecondaryCard,
    surfaceContainerHigh = AmoledContainerHigh,
    border = AmoledBorder,
    shadow = AmoledShadow,
    textPrimary = AmoledTextPrimary,
    textSecondary = AmoledTextSecondary,
    selectedChipBg = accent,
    selectedChipText = contrastOnAccent(accent),
    switchOffTrack = AmoledSwitchOffTrack,
    switchKnob = AmoledTextPrimary,
    divider = AmoledDivider,
    accent = accent
)

fun midnightNavyColors(accent: Color): NeoColors = buildColors(
    isDark = true,
    isAmoled = false,
    background = MidnightNavyBackground,
    card = MidnightNavyCard,
    secondaryCard = MidnightNavySecondaryCard,
    surfaceContainerHigh = MidnightNavyContainerHigh,
    border = MidnightNavyBorder,
    shadow = MidnightNavyShadow,
    textPrimary = MidnightNavyTextPrimary,
    textSecondary = MidnightNavyTextSecondary,
    selectedChipBg = accent,
    selectedChipText = contrastOnAccent(accent),
    switchOffTrack = MidnightNavySwitchOffTrack,
    switchKnob = MidnightNavyTextPrimary,
    divider = MidnightNavyDivider,
    accent = accent
)

fun forestSlateColors(accent: Color): NeoColors = buildColors(
    isDark = true,
    isAmoled = false,
    background = ForestSlateBackground,
    card = ForestSlateCard,
    secondaryCard = ForestSlateSecondaryCard,
    surfaceContainerHigh = ForestSlateContainerHigh,
    border = ForestSlateBorder,
    shadow = ForestSlateShadow,
    textPrimary = ForestSlateTextPrimary,
    textSecondary = ForestSlateTextSecondary,
    selectedChipBg = accent,
    selectedChipText = contrastOnAccent(accent),
    switchOffTrack = ForestSlateSwitchOffTrack,
    switchKnob = ForestSlateTextPrimary,
    divider = ForestSlateDivider,
    accent = accent
)

// Backward-compatible builder aliases
fun neoLightColors(accent: Color): NeoColors = pureLightColors(accent)
fun neoCreamColors(accent: Color): NeoColors = warmPaperColors(accent)
fun neoDarkColors(accent: Color): NeoColors = proDarkColors(accent)
fun neoAmoledColors(accent: Color): NeoColors = amoledColors(accent)

fun resolveColorsForTheme(
    themeMode: String,
    accentKey: String,
    systemIsDark: Boolean
): NeoColors {
    val accent = NeoAccent.fromKey(accentKey).color
    return when (AppThemeMode.fromKey(themeMode)) {
        AppThemeMode.PURE_LIGHT -> pureLightColors(accent)
        AppThemeMode.WARM_PAPER -> warmPaperColors(accent)
        AppThemeMode.PRO_DARK -> proDarkColors(accent)
        AppThemeMode.AMOLED -> amoledColors(accent)
        AppThemeMode.MIDNIGHT_NAVY -> midnightNavyColors(accent)
        AppThemeMode.FOREST_SLATE -> forestSlateColors(accent)
        AppThemeMode.SYSTEM -> if (systemIsDark) proDarkColors(accent) else pureLightColors(accent)
    }
}

val LocalNeoColors = staticCompositionLocalOf { pureLightColors(AccentCobalt) }

object NeoTheme {
    val colors: NeoColors
        @Composable
        @ReadOnlyComposable
        get() = LocalNeoColors.current

    val uiConfig: AppUiConfig
        @Composable
        @ReadOnlyComposable
        get() = LocalAppUiConfig.current

    val dimens: NeoDimens = NeoDimens
    val textStyles: NeoTextStyles = NeoTextStyles
}

@Composable
fun MyApplicationTheme(
    themeMode: String = AppThemeMode.SYSTEM.key,
    accentColor: String = NeoAccent.COBALT.key,
    designConfig: AppDesignConfig = AppDesignConfig(),
    uiConfig: AppUiConfig = AppUiConfig(
        themeMode = themeMode,
        accentColor = accentColor,
        cardStyle = designConfig.cardStyle,
        cornerRadiusDp = designConfig.cornerRadiusDp,
        fontSize = designConfig.fontSize,
        isCompact = designConfig.isCompact,
        reduceAnimations = designConfig.reduceAnimations,
        smoothAnimations = designConfig.smoothAnimations
    ),
    content: @Composable () -> Unit,
) {
    val systemIsDark = isSystemInDarkTheme()
    val neoColors = resolveColorsForTheme(
        themeMode = themeMode,
        accentKey = accentColor,
        systemIsDark = systemIsDark
    )
    val isDark = neoColors.isDark

    val materialColorScheme = if (isDark) {
        darkColorScheme(
            primary = neoColors.accent,
            onPrimary = neoColors.onAccent,
            primaryContainer = neoColors.accentContainer,
            onPrimaryContainer = neoColors.onAccentContainer,
            secondary = neoColors.accent,
            onSecondary = neoColors.onAccent,
            secondaryContainer = neoColors.secondaryCard,
            onSecondaryContainer = neoColors.textPrimary,
            background = neoColors.background,
            onBackground = neoColors.textPrimary,
            surface = neoColors.card,
            onSurface = neoColors.textPrimary,
            surfaceVariant = neoColors.secondaryCard,
            onSurfaceVariant = neoColors.textSecondary,
            surfaceContainerLowest = neoColors.background,
            surfaceContainerLow = neoColors.card,
            surfaceContainer = neoColors.secondaryCard,
            surfaceContainerHigh = neoColors.surfaceContainerHigh,
            outline = neoColors.border,
            outlineVariant = neoColors.divider,
            error = neoColors.error,
            onError = Color.White
        )
    } else {
        lightColorScheme(
            primary = neoColors.accent,
            onPrimary = neoColors.onAccent,
            primaryContainer = neoColors.accentContainer,
            onPrimaryContainer = neoColors.onAccentContainer,
            secondary = neoColors.accent,
            onSecondary = neoColors.onAccent,
            secondaryContainer = neoColors.secondaryCard,
            onSecondaryContainer = neoColors.textPrimary,
            background = neoColors.background,
            onBackground = neoColors.textPrimary,
            surface = neoColors.card,
            onSurface = neoColors.textPrimary,
            surfaceVariant = neoColors.secondaryCard,
            onSurfaceVariant = neoColors.textSecondary,
            surfaceContainerLowest = neoColors.card,
            surfaceContainerLow = neoColors.background,
            surfaceContainer = neoColors.secondaryCard,
            surfaceContainerHigh = neoColors.surfaceContainerHigh,
            outline = neoColors.border,
            outlineVariant = neoColors.divider,
            error = neoColors.error,
            onError = Color.White
        )
    }

    val radius = uiConfig.cornerRadiusDp.coerceIn(8, 24)
    val shapes = Shapes(
        extraSmall = RoundedCornerShape((radius - 6).coerceAtLeast(4).dp),
        small = RoundedCornerShape((radius - 4).coerceAtLeast(6).dp),
        medium = RoundedCornerShape(radius.dp),
        large = RoundedCornerShape((radius + 4).coerceAtMost(28).dp),
        extraLarge = RoundedCornerShape((radius + 8).coerceAtMost(32).dp)
    )

    val fontScaleMultiplier = when (uiConfig.fontSize) {
        "small" -> 0.92f
        "large" -> 1.10f
        else -> 1.0f
    }

    val currentDensity = LocalDensity.current
    val customDensity = Density(
        density = currentDensity.density,
        fontScale = currentDensity.fontScale * fontScaleMultiplier
    )

    CompositionLocalProvider(
        LocalNeoColors provides neoColors,
        LocalDesignConfig provides designConfig,
        LocalAppUiConfig provides uiConfig,
        LocalDensity provides customDensity
    ) {
        MaterialTheme(
            colorScheme = materialColorScheme,
            typography = Typography,
            shapes = shapes,
            content = content
        )
    }
}
