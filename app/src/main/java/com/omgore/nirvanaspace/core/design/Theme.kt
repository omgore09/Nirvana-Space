package com.omgore.nirvanaspace.core.design

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.omgore.nirvanaspace.core.database.AccentPalette
import com.omgore.nirvanaspace.core.database.AnimationIntensity
import com.omgore.nirvanaspace.core.database.ThemeMode

@Immutable
data class NirvanaExtras(
    val border: Color = HairlineDark,
    val surfaceLow: Color = CharcoalSurface,
    val surfaceElevated: Color = CharcoalElevated,
    val surfaceHigh: Color = CharcoalCardHigh,
    val accentSoft: Color = AccentMint.copy(alpha = 0.14f),
    val accent: Color = AccentMint,
    val statusConnected: Color = StatusConnectedDark,
    val statusWarning: Color = StatusWarningDark,
    val statusError: Color = StatusErrorDark,
    val statusInactive: Color = StatusInactiveDark,
    val textSecondary: Color = SteelSecondary,
    val textTertiary: Color = MutedTertiary,
    val isDark: Boolean = true,
    val animationIntensity: AnimationIntensity = AnimationIntensity.STANDARD,
    val hapticsEnabled: Boolean = true
) {
    fun animDuration(standardMs: Int): Int = when (animationIntensity) {
        AnimationIntensity.STANDARD -> standardMs
        AnimationIntensity.REDUCED -> (standardMs * 0.45f).toInt().coerceAtLeast(1)
        AnimationIntensity.OFF -> 0
    }
}

val LocalNirvanaExtras = staticCompositionLocalOf { NirvanaExtras() }

@Composable
fun NirvanaSpaceTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    accentPalette: AccentPalette = AccentPalette.MINT,
    animationIntensity: AnimationIntensity = AnimationIntensity.STANDARD,
    hapticsEnabled: Boolean = true,
    content: @Composable () -> Unit
) {
    val useDark = when (themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }

    val accent = if (useDark) {
        when (accentPalette) {
            AccentPalette.MINT -> AccentMint
            AccentPalette.CORAL -> AccentCoral
            AccentPalette.ICE_BLUE -> AccentIceBlue
            AccentPalette.MONOCHROME -> AccentMonochrome
        }
    } else {
        when (accentPalette) {
            AccentPalette.MINT -> AccentMintLight
            AccentPalette.CORAL -> AccentCoralLight
            AccentPalette.ICE_BLUE -> AccentIceBlueLight
            AccentPalette.MONOCHROME -> AccentMonochromeLight
        }
    }

    val onAccent = if (useDark) ObsidianBg else Color.White

    val colorScheme = if (useDark) {
        darkColorScheme(
            primary = accent,
            onPrimary = onAccent,
            primaryContainer = accent.copy(alpha = 0.16f),
            onPrimaryContainer = accent,
            secondary = SteelSecondary,
            onSecondary = ObsidianBg,
            secondaryContainer = CharcoalElevated,
            onSecondaryContainer = AlabasterText,
            background = ObsidianBg,
            onBackground = AlabasterText,
            surface = CharcoalSurface,
            onSurface = AlabasterText,
            surfaceVariant = CharcoalElevated,
            onSurfaceVariant = SteelSecondary,
            outline = HairlineDark,
            outlineVariant = HairlineDark.copy(alpha = 0.6f),
            error = StatusErrorDark,
            onError = ObsidianBg,
            errorContainer = StatusErrorDark.copy(alpha = 0.15f),
            onErrorContainer = StatusErrorDark
        )
    } else {
        lightColorScheme(
            primary = accent,
            onPrimary = onAccent,
            primaryContainer = accent.copy(alpha = 0.12f),
            onPrimaryContainer = accent,
            secondary = SlateSecondary,
            onSecondary = Color.White,
            secondaryContainer = LightElevated,
            onSecondaryContainer = InkText,
            background = LightBg,
            onBackground = InkText,
            surface = LightSurface,
            onSurface = InkText,
            surfaceVariant = LightElevated,
            onSurfaceVariant = SlateSecondary,
            outline = HairlineLight,
            outlineVariant = HairlineLight.copy(alpha = 0.7f),
            error = StatusErrorLight,
            onError = Color.White,
            errorContainer = StatusErrorLight.copy(alpha = 0.10f),
            onErrorContainer = StatusErrorLight
        )
    }

    val extras = if (useDark) {
        NirvanaExtras(
            border = HairlineDark,
            surfaceLow = CharcoalSurface,
            surfaceElevated = CharcoalElevated,
            surfaceHigh = CharcoalCardHigh,
            accentSoft = accent.copy(alpha = 0.14f),
            accent = accent,
            statusConnected = StatusConnectedDark,
            statusWarning = StatusWarningDark,
            statusError = StatusErrorDark,
            statusInactive = StatusInactiveDark,
            textSecondary = SteelSecondary,
            textTertiary = MutedTertiary,
            isDark = true,
            animationIntensity = animationIntensity,
            hapticsEnabled = hapticsEnabled
        )
    } else {
        NirvanaExtras(
            border = HairlineLight,
            surfaceLow = LightSurface,
            surfaceElevated = LightElevated,
            surfaceHigh = LightCardHigh,
            accentSoft = accent.copy(alpha = 0.10f),
            accent = accent,
            statusConnected = StatusConnectedLight,
            statusWarning = StatusWarningLight,
            statusError = StatusErrorLight,
            statusInactive = StatusInactiveLight,
            textSecondary = SlateSecondary,
            textTertiary = LightTertiary,
            isDark = false,
            animationIntensity = animationIntensity,
            hapticsEnabled = hapticsEnabled
        )
    }

    CompositionLocalProvider(LocalNirvanaExtras provides extras) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = NirvanaTypography,
            content = content
        )
    }
}

object NirvanaTheme {
    val extras: NirvanaExtras
        @Composable get() = LocalNirvanaExtras.current
}
