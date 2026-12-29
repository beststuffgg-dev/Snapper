package com.snapper.app

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertTrue
import org.junit.Test

/** WCAG AA for every role pair the screens actually draw, in every theme. */
class ThemeContrastTest {
    private fun ratio(a: Color, b: Color): Float {
        val x = a.luminance()
        val y = b.luminance()
        return (maxOf(x, y) + 0.05f) / (minOf(x, y) + 0.05f)
    }

    @Test fun textAndControlsAreReadableInEveryTheme() {
        val failures = SnapperTheme.entries.flatMap { theme ->
            val c = theme.colorScheme()
            val card = c.surfaceContainerHighest
            listOf(
                Triple("button label", ratio(c.onPrimary, c.primary), 4.5f),
                Triple("accent text on page", ratio(c.primary, c.background), 4.5f),
                Triple("accent text on card", ratio(c.primary, card), 4.5f),
                Triple("secondary text on card", ratio(c.onSurfaceVariant, card), 4.5f),
                Triple("challenge card text", ratio(c.onPrimaryContainer, c.primaryContainer), 4.5f),
                Triple("selected chip text", ratio(c.onSecondaryContainer, c.secondaryContainer), 4.5f),
                Triple("control outline", ratio(c.outline, c.background), 3f)
            ).filter { (_, actual, needed) -> actual < needed }
                .map { (pair, actual, needed) -> "$theme $pair: %.2f < $needed".format(actual) }
        }
        assertTrue(failures.joinToString("\n"), failures.isEmpty())
    }
}
