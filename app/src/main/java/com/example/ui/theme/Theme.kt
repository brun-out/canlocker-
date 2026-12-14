package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

enum class ThemeMode(val storageKey: String) {
    LIGHT("light"),
    DARK("dark"),
    OLED_BLACK("oled_black");

    companion object {
        fun fromKey(key: String?): ThemeMode =
            entries.firstOrNull { it.storageKey == key } ?: LIGHT
    }
}

@Immutable
data class CanLockerExtendedColors(
    val cardBorder: Color,
    val badgeAccent: Color,
    val badgeOnAccent: Color,
    val statusActive: Color,
    val statusActiveContainer: Color,
    val statusWarning: Color,
    val isDark: Boolean,
    val isOledBlack: Boolean
)

val LocalCanLockerColors = staticCompositionLocalOf {
    CanLockerExtendedColors(
        cardBorder = LightOutline,
        badgeAccent = LemonGold,
        badgeOnAccent = InkBlack,
        statusActive = StatusProtected,
        statusActiveContainer = StatusProtectedLight,
        statusWarning = StatusWarning,
        isDark = false,
        isOledBlack = false
    )
}

private val CanLightColorScheme = lightColorScheme(
    primary = LemonGold,
    onPrimary = InkBlack,
    primaryContainer = LemonContainerLight,
    onPrimaryContainer = InkBlack,
    secondary = SlateTeal,
    onSecondary = Color.White,
    secondaryContainer = SlateTealLight,
    onSecondaryContainer = InkBlack,
    tertiary = InkBlack,
    onTertiary = LemonElectric,
    background = MintMist,
    onBackground = InkBlack,
    surface = Color.White,
    onSurface = InkBlack,
    surfaceVariant = MintSurface,
    onSurfaceVariant = MutedSlate,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = MintMist,
    surfaceContainer = MintSurface,
    surfaceContainerHigh = Color(0xFFDCE8E6),
    outline = LightOutline,
    outlineVariant = Color(0xFFE4ECEA),
    error = StatusDanger,
    onError = Color.White
)

private val CanDarkColorScheme = darkColorScheme(
    primary = LemonElectric,
    onPrimary = InkBlack,
    primaryContainer = LemonContainerDark,
    onPrimaryContainer = LemonElectric,
    secondary = MintSage,
    onSecondary = InkBlack,
    secondaryContainer = Color(0xFF223433),
    onSecondaryContainer = MintSage,
    tertiary = LemonGold,
    onTertiary = InkBlack,
    background = InkCharcoal,
    onBackground = Color(0xFFF4F6F8),
    surface = CarbonSurface,
    onSurface = Color(0xFFF4F6F8),
    surfaceVariant = CarbonSurfaceHigh,
    onSurfaceVariant = MutedSilver,
    surfaceContainerLowest = InkBlack,
    surfaceContainerLow = InkCharcoal,
    surfaceContainer = CarbonSurface,
    surfaceContainerHigh = CarbonSurfaceHigh,
    outline = CarbonBorder,
    outlineVariant = Color(0xFF252A31),
    error = StatusDangerDark,
    onError = InkBlack
)

private val CanOledBlackColorScheme = darkColorScheme(
    primary = LemonElectric,
    onPrimary = PureBlack,
    primaryContainer = Color(0xFF2A2100),
    onPrimaryContainer = LemonElectric,
    secondary = MintSage,
    onSecondary = PureBlack,
    secondaryContainer = Color(0xFF121D1C),
    onSecondaryContainer = MintSage,
    tertiary = LemonGold,
    onTertiary = PureBlack,
    background = PureBlack,
    onBackground = Color.White,
    surface = OledSurface,
    onSurface = Color.White,
    surfaceVariant = OledSurfaceHigh,
    onSurfaceVariant = MutedSilver,
    surfaceContainerLowest = PureBlack,
    surfaceContainerLow = PureBlack,
    surfaceContainer = OledSurface,
    surfaceContainerHigh = OledSurfaceHigh,
    outline = OledBorder,
    outlineVariant = Color(0xFF1A1D24),
    error = StatusDangerDark,
    onError = PureBlack
)

val CanLockerShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun CanLockerTheme(
    themeMode: ThemeMode = ThemeMode.LIGHT,
    updateSystemBars: Boolean = true,
    content: @Composable () -> Unit
) {
    val isDark = themeMode == ThemeMode.DARK || themeMode == ThemeMode.OLED_BLACK
    val colorScheme = when (themeMode) {
        ThemeMode.LIGHT -> CanLightColorScheme
        ThemeMode.DARK -> CanDarkColorScheme
        ThemeMode.OLED_BLACK -> CanOledBlackColorScheme
    }

    val extendedColors = when (themeMode) {
        ThemeMode.LIGHT -> CanLockerExtendedColors(
            cardBorder = LightOutline,
            badgeAccent = LemonGold,
            badgeOnAccent = InkBlack,
            statusActive = StatusProtected,
            statusActiveContainer = StatusProtectedLight,
            statusWarning = StatusWarning,
            isDark = false,
            isOledBlack = false
        )
        ThemeMode.DARK -> CanLockerExtendedColors(
            cardBorder = CarbonBorder,
            badgeAccent = LemonElectric,
            badgeOnAccent = InkBlack,
            statusActive = StatusProtectedDark,
            statusActiveContainer = Color(0xFF102A1A),
            statusWarning = LemonGold,
            isDark = true,
            isOledBlack = false
        )
        ThemeMode.OLED_BLACK -> CanLockerExtendedColors(
            cardBorder = OledBorder,
            badgeAccent = LemonElectric,
            badgeOnAccent = PureBlack,
            statusActive = StatusProtectedDark,
            statusActiveContainer = Color(0xFF0A1F12),
            statusWarning = LemonGold,
            isDark = true,
            isOledBlack = true
        )
    }

    if (updateSystemBars) {
        val view = LocalView.current
        if (!view.isInEditMode) {
            SideEffect {
                val window = (view.context as? Activity)?.window
                if (window != null) {
                    WindowCompat.getInsetsController(window, view).apply {
                        isAppearanceLightStatusBars = !isDark
                        isAppearanceLightNavigationBars = !isDark
                    }
                }
            }
        }
    }

    CompositionLocalProvider(LocalCanLockerColors provides extendedColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = CanLockerTypography,
            shapes = CanLockerShapes,
            content = content
        )
    }
}
