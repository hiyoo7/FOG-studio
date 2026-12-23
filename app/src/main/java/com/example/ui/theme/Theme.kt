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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

@Immutable
data class FogPalette(
    val isDark: Boolean,
    val canvas: Color,
    val glassFill: Color,
    val glassStrong: Color,
    val glassBorder: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val orbPurple: Color,
    val orbBlue: Color,
    val orbTeal: Color,
    val orbCoral: Color,
    val spectrumBrush: Brush,
    val ctaBrush: Brush,
    val surfaceGlowBrush: Brush
)

val LocalFogPalette = staticCompositionLocalOf {
    buildFogPalette(isDark = true)
}

private fun buildFogPalette(isDark: Boolean): FogPalette {
    return if (isDark) {
        FogPalette(
            isDark = true,
            canvas = ObsidianCanvas,
            glassFill = ObsidianGlassFill,
            glassStrong = ObsidianGlassStrong,
            glassBorder = ObsidianBorder,
            textPrimary = ObsidianTextPrimary,
            textSecondary = ObsidianTextSecondary,
            textMuted = ObsidianTextMuted,
            orbPurple = FogPurple.copy(alpha = 0.28f),
            orbBlue = FogBlue.copy(alpha = 0.24f),
            orbTeal = FogTeal.copy(alpha = 0.22f),
            orbCoral = FogCoral.copy(alpha = 0.22f),
            spectrumBrush = Brush.linearGradient(
                colors = listOf(FogPurple, FogBlue, FogTeal, FogCoral)
            ),
            ctaBrush = Brush.horizontalGradient(
                colors = listOf(FogPurple, FogBlue, FogTeal)
            ),
            surfaceGlowBrush = Brush.linearGradient(
                colors = listOf(
                    FogPurple.copy(alpha = 0.16f),
                    FogBlue.copy(alpha = 0.10f),
                    FogTeal.copy(alpha = 0.12f),
                    FogCoral.copy(alpha = 0.12f)
                )
            )
        )
    } else {
        FogPalette(
            isDark = false,
            canvas = MistCanvas,
            glassFill = MistGlassFill,
            glassStrong = MistGlassStrong,
            glassBorder = MistBorder,
            textPrimary = MistTextPrimary,
            textSecondary = MistTextSecondary,
            textMuted = MistTextMuted,
            orbPurple = FogPurple.copy(alpha = 0.18f),
            orbBlue = FogBlue.copy(alpha = 0.16f),
            orbTeal = FogTeal.copy(alpha = 0.16f),
            orbCoral = FogCoral.copy(alpha = 0.16f),
            spectrumBrush = Brush.linearGradient(
                colors = listOf(FogPurpleDeep, FogBlue, FogTealDeep, FogCoral)
            ),
            ctaBrush = Brush.horizontalGradient(
                colors = listOf(FogPurpleDeep, FogBlue, FogTealDeep)
            ),
            surfaceGlowBrush = Brush.linearGradient(
                colors = listOf(
                    FogPurple.copy(alpha = 0.10f),
                    FogBlue.copy(alpha = 0.08f),
                    FogTeal.copy(alpha = 0.08f),
                    FogCoral.copy(alpha = 0.08f)
                )
            )
        )
    }
}

private val FogDarkColorScheme = darkColorScheme(
    primary = FogPurpleSoft,
    onPrimary = Color(0xFF1A103D),
    primaryContainer = FogPurpleDeep.copy(alpha = 0.35f),
    onPrimaryContainer = Color(0xFFEDE9FE),
    secondary = FogTealSoft,
    onSecondary = Color(0xFF062E2A),
    secondaryContainer = FogTealDeep.copy(alpha = 0.32f),
    onSecondaryContainer = Color(0xFFCCFBF1),
    tertiary = FogCoralSoft,
    onTertiary = Color(0xFF3E0916),
    tertiaryContainer = FogCoralDeep.copy(alpha = 0.28f),
    onTertiaryContainer = Color(0xFFFFE4E6),
    background = ObsidianCanvas,
    onBackground = ObsidianTextPrimary,
    surface = ObsidianSurface,
    onSurface = ObsidianTextPrimary,
    surfaceVariant = ObsidianSurfaceHigh,
    onSurfaceVariant = ObsidianTextSecondary,
    outline = ObsidianBorder,
    outlineVariant = Color(0x22FFFFFF),
    error = StatusErrorDark,
    onError = Color(0xFF3B0612)
)

private val FogLightColorScheme = lightColorScheme(
    primary = FogPurpleDeep,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFEDE9FE),
    onPrimaryContainer = Color(0xFF2E1065),
    secondary = FogTealDeep,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFCCFBF1),
    onSecondaryContainer = Color(0xFF042F2E),
    tertiary = FogCoralDeep,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFE4E6),
    onTertiaryContainer = Color(0xFF4C0519),
    background = MistCanvas,
    onBackground = MistTextPrimary,
    surface = MistSurface,
    onSurface = MistTextPrimary,
    surfaceVariant = MistSurfaceHigh,
    onSurfaceVariant = MistTextSecondary,
    outline = MistBorder,
    outlineVariant = Color(0x185B46C8),
    error = StatusErrorLight,
    onError = Color.White
)

private val FogShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(30.dp)
)

object FogTheme {
    val palette: FogPalette
        @Composable get() = LocalFogPalette.current
}

@Composable
fun FogStudioTheme(
    darkTheme: Boolean,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) FogDarkColorScheme else FogLightColorScheme
    val palette = buildFogPalette(isDark = darkTheme)
    val view = LocalView.current

    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            @Suppress("DEPRECATION")
            window.statusBarColor = Color.Transparent.toArgb()
            @Suppress("DEPRECATION")
            window.navigationBarColor = Color.Transparent.toArgb()
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !darkTheme
            controller.isAppearanceLightNavigationBars = !darkTheme
        }
    }

    CompositionLocalProvider(LocalFogPalette provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = FogTypography,
            shapes = FogShapes,
            content = content
        )
    }
}
