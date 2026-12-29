package com.snapper.app

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily

/** Shrikhand, a 1970s display face (SIL OFL, see assets/licenses). Only for the app's name. */
internal val WordmarkFont = FontFamily(Font(R.font.shrikhand))

/** The brand color. Every other color here is a shade of its hue. */
internal val Brand = Color(0xFFCBAEFE)

/** The brand is too pale for text on white, so light mode fills cards with it and writes in a deeper shade. */
private val Deep = Color(0xFF694EA8)

internal val LightColors = lightColorScheme(
    primary = Deep,
    onPrimary = Color.White,
    primaryContainer = Brand,
    onPrimaryContainer = Color(0xFF2D1C59),
    secondary = Deep,
    secondaryContainer = Color(0xFFE8D9FE),
    onSecondaryContainer = Color(0xFF291C46),
    tertiary = Deep,
    tertiaryContainer = Color(0xFFE8D9FE),
    onTertiaryContainer = Color(0xFF291C46),
    background = Color(0xFFFCFAFF),
    onBackground = Color(0xFF201C25),
    surface = Color(0xFFFCFAFF),
    onSurface = Color(0xFF201C25),
    surfaceVariant = Color(0xFFE9E2F3),
    onSurfaceVariant = Color(0xFF4F4958),
    surfaceTint = Deep,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF7F4FB),
    surfaceContainer = Color(0xFFF3EFF8),
    surfaceContainerHigh = Color(0xFFEEE9F4),
    surfaceContainerHighest = Color(0xFFE8E3F0),
    outline = Color(0xFF7A7483),
    outlineVariant = Color(0xFFCDC6D7)
)

internal val DarkColors = darkColorScheme(
    primary = Brand,
    onPrimary = Color(0xFF36226A),
    primaryContainer = Color(0xFF4F3984),
    onPrimaryContainer = Color(0xFFECE0FF),
    secondary = Brand,
    secondaryContainer = Color(0xFF504367),
    onSecondaryContainer = Color(0xFFEBE1FB),
    tertiary = Brand,
    tertiaryContainer = Color(0xFF504367),
    onTertiaryContainer = Color(0xFFEBE1FB),
    background = Color(0xFF17141C),
    onBackground = Color(0xFFE7E4ED),
    surface = Color(0xFF17141C),
    onSurface = Color(0xFFE7E4ED),
    surfaceVariant = Color(0xFF4A4453),
    onSurfaceVariant = Color(0xFFCAC4D4),
    surfaceTint = Brand,
    surfaceContainerLowest = Color(0xFF130F18),
    surfaceContainerLow = Color(0xFF1D1A23),
    surfaceContainer = Color(0xFF231F28),
    surfaceContainerHigh = Color(0xFF2C2833),
    surfaceContainerHighest = Color(0xFF38333F),
    outline = Color(0xFF948E9D),
    outlineVariant = Color(0xFF4F4958)
)

/** Follows the phone's light or dark setting. */
@Composable
internal fun SnapperMaterialTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) =
    MaterialTheme(colorScheme = if (dark) DarkColors else LightColors, content = content)
