package com.snapper.app

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.Density
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE) // real text measurement, or font scale changes nothing
@Config(sdk = [35])
class HomeLayoutTest {
    @get:Rule val rule = createComposeRule()

    private fun assertStartButtonVisible(fontScale: Float) {
        rule.setContent {
            val density = LocalDensity.current.density
            CompositionLocalProvider(LocalDensity provides Density(density, fontScale)) {
                HomeScreen(taskForToday(1), emptyList()) {}
            }
        }
        rule.onNodeWithText("Take today's photo").assertIsDisplayed()
    }

    @Test @Config(qualifiers = "w851dp-h393dp-land")
    fun startButtonStaysVisibleInLandscape() = assertStartButtonVisible(1f)

    @Test @Config(qualifiers = "w360dp-h640dp")
    fun startButtonStaysVisibleWithLargeTextOnASmallPhone() = assertStartButtonVisible(2f)
}
