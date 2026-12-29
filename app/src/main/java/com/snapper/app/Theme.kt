package com.snapper.app

import android.app.Activity
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

internal enum class SnapperTheme(
    val title: String,
    val description: String,
    val primary: Color,
    val secondary: Color,
    val surface: Color,
    val background: Color = surface,
    val tertiary: Color = secondary,
    val preview: Color = primary,
    val dark: Boolean = false
) {
    GOOGLE("Google", "Clean, bright and Material-inspired", Color(0xFF1A73E8), Color(0xFF7C4DFF), Color(0xFFF8F9FA)),
    APPLE("Apple", "Soft, minimal and airy", Color(0xFF007AFF), Color(0xFF5856D6), Color(0xFFF2F2F7)),
    FRUTIGER_AERO(
        "Frutiger Aero", "Glossy sky, water and fresh-tech feeling",
        Color(0xFF0087C8), Color(0xFF4CC9F0), Color(0xFFEAF8FF), tertiary = Color(0xFF67D35B), preview = Color(0xFF4CC9F0)
    ),
    CYBERPUNK(
        "Cyberpunk", "Dark neon interface", Color(0xFFFF2BD6), Color(0xFF00E5FF), Color(0xFF10121C),
        background = Color(0xFF08090F), tertiary = Color(0xFFB8FF00), dark = true
    ),
    BRUTALIST(
        "Brutalist", "Bold blocks and high contrast", Color.Black, Color(0xFFFFE500), Color.White,
        background = Color(0xFFF4F4F0)
    ),
    PAINTING(
        "Painting", "Warm artistic palette", Color(0xFF8E4B3A), Color(0xFF5B6E5D), Color(0xFFF2E8D8),
        tertiary = Color(0xFFC59B62)
    ),
    PAPER(
        "Paper", "Tactile paper notebook aesthetic", Color(0xFF4B4B45), Color(0xFF7D6B52), Color(0xFFF7F1E3),
        preview = Color(0xFFF7F1E3)
    ),
    BLUEPRINT(
        "Blueprint", "Technical blue drafting style", Color(0xFF7DD3FC), Color(0xFF38BDF8), Color(0xFF084A78),
        background = Color(0xFF073B63), preview = Color(0xFF073B63), dark = true
    );

    /** Containers are derived from the theme's own colors, so none fall back to baseline purple. */
    fun colorScheme(): ColorScheme {
        val ink = if (dark) Color.White else Color(0xFF1B1B1F)
        fun shade(amount: Float) = lerp(surface, ink, amount)
        return (if (dark) darkColorScheme() else lightColorScheme()).copy(
            primary = primary,
            onPrimary = if (dark) background else Color.White,
            primaryContainer = lerp(surface, primary, 0.18f),
            onPrimaryContainer = ink,
            secondary = secondary,
            secondaryContainer = lerp(surface, secondary, 0.22f),
            onSecondaryContainer = ink,
            tertiary = tertiary,
            background = background,
            onBackground = ink,
            surface = surface,
            onSurface = ink,
            surfaceVariant = shade(0.08f),
            onSurfaceVariant = shade(0.75f),
            surfaceTint = primary,
            surfaceContainerLowest = surface,
            surfaceContainerLow = shade(0.03f),
            surfaceContainer = shade(0.05f),
            surfaceContainerHigh = shade(0.07f),
            surfaceContainerHighest = shade(0.09f),
            outline = shade(0.5f),
            outlineVariant = shade(0.2f)
        )
    }
}

@Composable
internal fun SnapperMaterialTheme(theme: SnapperTheme, content: @Composable () -> Unit) {
    val view = LocalView.current
    SideEffect {
        val window = (view.context as? Activity)?.window ?: return@SideEffect
        WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = !theme.dark
            isAppearanceLightNavigationBars = !theme.dark
        }
    }
    MaterialTheme(colorScheme = theme.colorScheme(), content = content)
}
