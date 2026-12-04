package com.example.ui.theme

import android.app.Activity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

// =======================================================================
// NEXUS — CLEAN WHITE THEME + iOS 26 LIQUID GLASS
// =======================================================================

private val LightGlassColorScheme = lightColorScheme(
    primary = NexusCobalt,
    onPrimary = Color.White,
    primaryContainer = GlassSurfaceElevated,
    onPrimaryContainer = NexusCobalt,
    secondary = NexusCyan,
    onSecondary = Color.White,
    background = GlassCanvasTop,
    surface = GlassSurfacePrimary,
    surfaceVariant = GlassSurfaceSubtle,
    onBackground = GlassTextPrimary,
    onSurface = GlassTextPrimary,
    onSurfaceVariant = GlassTextSecondary,
    outline = GlassBorderHairline,
    outlineVariant = GlassBorderSubtle,
    error = NexusError,
    onError = Color.White
)

@Composable
fun NexusTheme(
    content: @Composable () -> Unit
) {
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = true
                WindowCompat.getInsetsController(window, view).isAppearanceLightNavigationBars = true
            }
        }
    }

    CompositionLocalProvider(
        LocalLiquidGlassColors provides LightLiquidGlassColors
    ) {
        MaterialTheme(
            colorScheme = LightGlassColorScheme,
            typography = Typography,
            content = content
        )
    }
}
