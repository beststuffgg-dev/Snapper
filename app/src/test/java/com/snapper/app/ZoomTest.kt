package com.snapper.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class ZoomTest {
    @get:Rule val rule = createComposeRule()

    private fun labels(vararg cameras: LensCamera) = zoomStops(cameras.toList()).map { zoomLabel(it.factor) }

    @Test fun everyListedLensGetsAButtonAndA2x() {
        // Ultrawide, main and 5x telephoto behind one logical camera.
        val phone = LensCamera("0", 24f, 0.5f, 20f, listOf(13f, 24f, 120f))
        assertEquals(listOf("0.5×", "1×", "2×", "5×", "10×"), labels(phone))
        assertEquals(listOf("0.6×", "1×", "1.2×", "2×", "3×", "6×"), labels(LensCamera("0", 24f, 0.6f, 10f, listOf(72f))))
    }

    @Test fun phonesThatHideTheirLensesStillOfferTheWidest() {
        assertEquals(listOf("0.6×", "1×", "1.2×", "2×"), labels(LensCamera("0", 24f, 0.6f, 8f)))
        assertEquals(listOf("1×", "2×"), labels(LensCamera("0", 0f, 1f, 8f)))
        assertEquals(listOf("1×", "1.5×"), labels(LensCamera("0", 24f, 1f, 1.5f)))
        assertEquals(emptyList<String>(), labels())
    }

    @Test fun separateCamerasAreOpenedByTheirOwnId() {
        val stops = zoomStops(
            listOf(
                LensCamera("0", 24f, 1f, 8f),
                LensCamera("2", 14.4f, 1f, 4f),
                LensCamera("3", 72f, 1f, 4f)
            )
        )
        assertEquals(listOf("0.6×", "1×", "1.2×", "2×", "3×", "6×"), stops.map { zoomLabel(it.factor) })
        assertEquals(listOf("2", "0", "2", "0", "3", "3"), stops.map { it.cameraId })
        assertEquals(listOf(1f, 1f, 2f, 2f, 1f, 2f), stops.map { it.zoom })
    }

    @Test fun zoomBarShowsTheLiveValueAndSelects() {
        val stops = zoomStops(listOf(LensCamera("0", 24f, 0.6f, 8f)))
        var current by mutableStateOf(1f)
        rule.setContent { ZoomBar(stops, current) { current = it.factor } }
        rule.onNodeWithContentDescription("Zoom 1×").assertIsSelected()
        rule.onNodeWithContentDescription("Zoom 2×").performClick()
        rule.onNodeWithContentDescription("Zoom 2×").assertIsSelected()
        current = 1.7f // part way through a pinch
        rule.onNodeWithContentDescription("Zoom 1.7×").assertIsSelected()
    }
}
