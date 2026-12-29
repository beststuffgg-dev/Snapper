package com.snapper.app

import android.net.Uri
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w800dp-h360dp-land")
class WideLayoutTest {
    @get:Rule val rule = createComposeRule()

    @Test fun scoreIsOnScreenInLandscape() {
        val entry = PhotoEntry(
            Uri.parse("content://p/1"), "Find a cup", 40, "2026-12-29",
            parts = listOf(ScorePart("Found it", 40, 70, "Reason.")), tip = "Tip."
        )
        rule.setContent { ResultScreen(entry, onBack = {}) }
        rule.onNodeWithText("40/100").assertIsDisplayed()
        rule.onNodeWithText("Found it", substring = true).assertIsDisplayed()
    }

    @Test fun cameraShutterStandsBesideTheZoomInLandscape() {
        val stops = zoomStops(listOf(LensCamera("0", 24f, 0.6f, 8f)))
        rule.setContent { CameraControls(stops, 1f, false, {}, {}, {}, Modifier.fillMaxSize()) }
        val shutter = rule.onNodeWithContentDescription("Take photo").getBoundsInRoot()
        val zoom = rule.onNodeWithContentDescription("Zoom 2×").getBoundsInRoot()
        assertTrue("shutter $shutter should be right of zoom $zoom", shutter.left > zoom.right)
        assertTrue("zoom should sit low", zoom.top > shutter.bottom)
    }
}
