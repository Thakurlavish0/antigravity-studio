package com.antigravity.studio.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

// Semantic brand tokens aligned with UI/UX Pro Max:
// Modern Dark (Cinema Mobile) + Glassmorphism + AI-Native UI.
val PocketOrange = Color(0xFF7C8CFF) // Primary Electric Indigo accent (kept name for compatibility)
val PocketBlue = Color(0xFF38BDF8)   // Luminous Cyan secondary accent
val PocketGreen = Color(0xFF34D399)  // Emerald success/active accent
val PocketBackground = Color(0xFF060913)
val PocketSurface = Color(0xFF101728)
val PocketSurfaceVariant = Color(0xFF182238)
val PocketOutline = Color(0xFF2B3854)

@Immutable
data class GlassTokens(
    val isDark: Boolean,
    val backdropBase: Color,
    val orbPrimary: Color,
    val orbSecondary: Color,
    val orbTertiary: Color,
    val panelFill: Color,
    val panelElevatedFill: Color,
    val barFill: Color,
    val borderTop: Color,
    val borderBottom: Color,
    val innerSheen: Color,
    val pillActiveFill: Color,
)

private val DarkGlassTokens = GlassTokens(
    isDark = true,
    backdropBase = Color(0xFF050814),
    orbPrimary = Color(0x526366F1),
    orbSecondary = Color(0x3D38BDF8),
    orbTertiary = Color(0x38A855F7),
    panelFill = Color(0x8F111A30),
    panelElevatedFill = Color(0xA8182440),
    barFill = Color(0xB80A1020),
    borderTop = Color(0x4DFFFFFF),
    borderBottom = Color(0x14FFFFFF),
    innerSheen = Color(0x1CFFFFFF),
    pillActiveFill = Color(0x387C8CFF),
)

private val LightGlassTokens = GlassTokens(
    isDark = false,
    backdropBase = Color(0xFFEAF0FA),
    orbPrimary = Color(0x386366F1),
    orbSecondary = Color(0x3038BDF8),
    orbTertiary = Color(0x28A855F7),
    panelFill = Color(0xADFFFFFF),
    panelElevatedFill = Color(0xCCFFFFFF),
    barFill = Color(0xC8FFFFFF),
    borderTop = Color(0xF2FFFFFF),
    borderBottom = Color(0x4794A3B8),
    innerSheen = Color(0x73FFFFFF),
    pillActiveFill = Color(0x2E4F46E5),
)

val LocalGlassTokens = staticCompositionLocalOf { DarkGlassTokens }

private val DarkColors = darkColorScheme(
    primary = PocketOrange,
    onPrimary = Color(0xFF080E24),
    primaryContainer = Color(0xFF212B52),
    onPrimaryContainer = Color(0xFFE0E7FF),
    secondary = PocketBlue,
    onSecondary = Color(0xFF032030),
    secondaryContainer = Color(0xFF102E44),
    onSecondaryContainer = Color(0xFFE0F2FE),
    tertiary = PocketGreen,
    onTertiary = Color(0xFF022C1D),
    background = PocketBackground,
    onBackground = Color(0xFFF1F5F9),
    surface = PocketSurface,
    onSurface = Color(0xFFF1F5F9),
    surfaceVariant = PocketSurfaceVariant,
    onSurfaceVariant = Color(0xFF94A3B8),
    outline = PocketOutline,
    outlineVariant = Color(0xFF222E47),
    error = Color(0xFFF87171),
    onError = Color(0xFF2D0A0A),
    errorContainer = Color(0xFF3B1519),
    onErrorContainer = Color(0xFFFEE2E2),
)

private val LightColors = lightColorScheme(
    primary = Color(0xFF4F46E5),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFE0E7FF),
    onPrimaryContainer = Color(0xFF1E1B4B),
    secondary = Color(0xFF0284C7),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE0F2FE),
    onSecondaryContainer = Color(0xFF0C4A6E),
    tertiary = Color(0xFF059669),
    onTertiary = Color(0xFFFFFFFF),
    background = Color(0xFFEEF3FB),
    onBackground = Color(0xFF0F172A),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF0F172A),
    surfaceVariant = Color(0xFFE4ECF7),
    onSurfaceVariant = Color(0xFF475569),
    outline = Color(0xFFCBD5E1),
    outlineVariant = Color(0xFFDCE5F2),
    error = Color(0xFFDC2626),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFEE2E2),
    onErrorContainer = Color(0xFF7F1D1D),
)

enum class AppThemeMode { SYSTEM, DARK, LIGHT }

@Composable
fun PocketTheme(themeMode: AppThemeMode = AppThemeMode.SYSTEM, content: @Composable () -> Unit) {
    val isDark = when (themeMode) {
        AppThemeMode.DARK -> true
        AppThemeMode.LIGHT -> false
        AppThemeMode.SYSTEM -> isSystemInDarkTheme()
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val insetsController = WindowCompat.getInsetsController(window, view)
            insetsController.isAppearanceLightStatusBars = !isDark
            insetsController.isAppearanceLightNavigationBars = !isDark
        }
    }

    val glassTokens = if (isDark) DarkGlassTokens else LightGlassTokens

    CompositionLocalProvider(LocalGlassTokens provides glassTokens) {
        MaterialTheme(
            colorScheme = if (isDark) DarkColors else LightColors,
            content = content,
        )
    }
}
