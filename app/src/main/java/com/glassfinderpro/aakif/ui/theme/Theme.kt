package com.glassfinderpro.aakif.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Persisted design preferences kept compatible with existing ViewModels/Screens.
 */
data class AppDesignConfig(
    val cardStyle: String = "neo",
    val cornerRadiusDp: Int = 24,
    val fontSize: String = "medium",
    val isCompact: Boolean = false,
    val reduceAnimations: Boolean = false,
    val smoothAnimations: Boolean = true
)

val LocalDesignConfig = staticCompositionLocalOf { AppDesignConfig() }

/**
 * All 10 user-selectable Neo-Brutalism accent options. Default is Coral (first entry).
 */
enum class NeoAccent(
    val key: String,
    val displayName: String,
    val color: Color
) {
    CORAL("coral", "Coral", AccentCoral),
    GREEN("green", "Green", AccentGreen),
    AMBER("amber", "Amber", AccentAmber),
    PURPLE("purple", "Purple", AccentPurple),
    BLUE("blue", "Blue", AccentBlue),
    ORANGE("orange", "Orange", AccentOrange),
    PINK("pink", "Pink", AccentPink),
    CYAN("cyan", "Cyan", AccentCyan),
    LIME("lime", "Lime", AccentLime),
    TEAL("teal", "Teal", AccentTeal);

    companion object {
        fun fromKey(key: String?): NeoAccent {
            return when (key?.lowercase()?.trim()) {
                "coral" -> CORAL
                "green", "emerald" -> GREEN
                "amber" -> AMBER
                "purple" -> PURPLE
                "blue" -> BLUE
                "orange" -> ORANGE
                "pink" -> PINK
                "cyan" -> CYAN
                "lime" -> LIME
                "teal" -> TEAL
                else -> CORAL
            }
        }
    }
}

/**
 * Central Neo-Brutalist geometry & spacing constants.
 */
object NeoDimens {
    val BorderWidth: Dp = 2.5.dp
    val ThinDividerWidth: Dp = 1.5.dp
    val ShadowOffsetX: Dp = 3.dp
    val ShadowOffsetY: Dp = 4.dp

    val CardRadius: Dp = 24.dp
    val SecondaryCardRadius: Dp = 20.dp
    val ButtonRadius: Dp = 16.dp
    val ChipRadius: Dp = 14.dp
    val IconBoxRadius: Dp = 14.dp
    val LeadingIconRadius: Dp = 12.dp
    val StickerRadius: Dp = 12.dp

    val ScreenPadding: Dp = 20.dp
    val CardSpacing: Dp = 16.dp
    val CardInnerPadding: Dp = 18.dp
}

/**
 * Complete Neo-Brutalism theme color token set for Light and Dark modes.
 */
@Immutable
data class NeoColors(
    val isDark: Boolean,
    val background: Color,
    val card: Color,
    val secondaryCard: Color,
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
    val error: Color
)

fun neoLightColors(accent: Color): NeoColors = NeoColors(
    isDark = false,
    background = NeoLightBackground,
    card = NeoLightCard,
    secondaryCard = NeoLightSecondaryCard,
    border = NeoLightBorder,
    shadow = NeoLightShadow,
    textPrimary = NeoLightTextPrimary,
    textSecondary = NeoLightTextSecondary,
    selectedChipBg = NeoLightSelectedChipBg,
    selectedChipText = NeoLightSelectedChipText,
    switchOffTrack = NeoLightSwitchOffTrack,
    switchKnob = NeoLightCard,
    divider = NeoLightDivider,
    accent = accent,
    onAccent = NeoInkDark,
    error = NeoError
)

fun neoDarkColors(accent: Color): NeoColors = NeoColors(
    isDark = true,
    background = NeoDarkBackground,
    card = NeoDarkCard,
    secondaryCard = NeoDarkSecondaryCard,
    border = NeoDarkBorder,
    shadow = NeoDarkShadow,
    textPrimary = NeoDarkTextPrimary,
    textSecondary = NeoDarkTextSecondary,
    selectedChipBg = NeoDarkSelectedChipBg,
    selectedChipText = NeoDarkSelectedChipText,
    switchOffTrack = NeoDarkSwitchOffTrack,
    switchKnob = NeoDarkTextPrimary,
    divider = NeoDarkDivider,
    accent = accent,
    onAccent = NeoInkDark,
    error = NeoError
)

val LocalNeoColors = staticCompositionLocalOf { neoLightColors(AccentCoral) }

object NeoTheme {
    val colors: NeoColors
        @Composable
        @ReadOnlyComposable
        get() = LocalNeoColors.current

    val dimens: NeoDimens = NeoDimens
    val textStyles: NeoTextStyles = NeoTextStyles
}

@Composable
fun MyApplicationTheme(
    themeMode: String = "system",
    accentColor: String = "coral",
    designConfig: AppDesignConfig = AppDesignConfig(),
    content: @Composable () -> Unit,
) {
    val systemIsDark = isSystemInDarkTheme()
    val isDark = when (themeMode.lowercase()) {
        "light" -> false
        "dark", "amoled" -> true
        else -> systemIsDark
    }

    val selectedAccent = NeoAccent.fromKey(accentColor)
    val neoColors = if (isDark) {
        neoDarkColors(selectedAccent.color)
    } else {
        neoLightColors(selectedAccent.color)
    }

    val materialColorScheme = if (isDark) {
        darkColorScheme(
            primary = neoColors.accent,
            onPrimary = neoColors.onAccent,
            primaryContainer = neoColors.selectedChipBg,
            onPrimaryContainer = neoColors.selectedChipText,
            background = neoColors.background,
            onBackground = neoColors.textPrimary,
            surface = neoColors.card,
            onSurface = neoColors.textPrimary,
            surfaceVariant = neoColors.secondaryCard,
            onSurfaceVariant = neoColors.textSecondary,
            outline = neoColors.border,
            outlineVariant = neoColors.divider,
            error = neoColors.error,
            onError = NeoInkDark
        )
    } else {
        lightColorScheme(
            primary = neoColors.accent,
            onPrimary = neoColors.onAccent,
            primaryContainer = neoColors.selectedChipBg,
            onPrimaryContainer = neoColors.selectedChipText,
            background = neoColors.background,
            onBackground = neoColors.textPrimary,
            surface = neoColors.card,
            onSurface = neoColors.textPrimary,
            surfaceVariant = neoColors.secondaryCard,
            onSurfaceVariant = neoColors.textSecondary,
            outline = neoColors.border,
            outlineVariant = neoColors.divider,
            error = neoColors.error,
            onError = Color.White
        )
    }

    val fontScaleMultiplier = when (designConfig.fontSize) {
        "small" -> 0.90f
        "large" -> 1.12f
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
        LocalDensity provides customDensity
    ) {
        MaterialTheme(
            colorScheme = materialColorScheme,
            typography = Typography,
            content = content
        )
    }
}
