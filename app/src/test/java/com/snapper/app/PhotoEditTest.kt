package com.snapper.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.compose.ui.geometry.Offset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class PhotoEditTest {
    /** Red top left, green top right, blue bottom left, white bottom right. */
    private fun quadrants(width: Int = 200, height: Int = 100) =
        Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also {
            val canvas = Canvas(it)
            listOf(Color.RED, Color.GREEN, Color.BLUE, Color.WHITE).forEachIndexed { i, color ->
                val x = i % 2 * width / 2f
                val y = i / 2 * height / 2f
                canvas.drawRect(x, y, x + width / 2f, y + height / 2f, Paint().apply { this.color = color })
            }
        }

    private fun gray(value: Int) =
        Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.rgb(value, value, value)) }

    private fun Bitmap.corners() = listOf(
        getPixel(2, 2), getPixel(width - 3, 2), getPixel(2, height - 3), getPixel(width - 3, height - 3)
    )

    private fun Bitmap.size() = width to height

    @Test fun noEditsKeepThePhoto() {
        val source = quadrants()
        assertTrue(source.sameAs(renderEdit(source, EditState())))
    }

    @Test fun cropAndZoomFrameTheRequestedPart() {
        val square = EditState(crop = CropShape.SQUARE)
        assertEquals(100 to 100, renderEdit(quadrants(), square).size())
        assertEquals(80 to 100, renderEdit(quadrants(), EditState(crop = CropShape.PORTRAIT)).size())
        assertEquals(Color.RED, renderEdit(quadrants(), square.copy(panX = -1f)).getPixel(90, 10))
        assertEquals(Color.GREEN, renderEdit(quadrants(), square.copy(panX = 1f)).getPixel(10, 10))

        val corner = renderEdit(quadrants(), EditState(zoom = 2f, panX = 1f, panY = 1f))
        assertEquals(100 to 50, corner.size())
        assertEquals(List(4) { Color.WHITE }, corner.corners())
    }

    @Test fun rotatingAndMirroringTurnThePictureAsSeen() {
        val (red, green, blue, white) = listOf(Color.RED, Color.GREEN, Color.BLUE, Color.WHITE)
        val turned = renderEdit(quadrants(), EditState().turned())
        assertEquals(100 to 200, turned.size())
        assertEquals(listOf(blue, red, white, green), turned.corners())

        val mirrored = EditState(mirrored = true)
        assertEquals(listOf(green, red, white, blue), renderEdit(quadrants(), mirrored).corners())
        // Turning a mirrored photo still turns it clockwise on screen.
        assertEquals(listOf(white, green, blue, red), renderEdit(quadrants(), mirrored.turned()).corners())
    }

    @Test fun straighteningNeverShowsEmptyCorners() {
        val source = quadrants()
        for (crop in CropShape.entries) for (turns in 0..3) for (tilt in listOf(-15f, -4f, 7f, 15f)) {
            for (pan in listOf(-1f, 1f)) {
                val edit = EditState(
                    crop = crop, quarterTurns = turns, straighten = tilt, zoom = 1.5f, panX = pan, panY = -pan
                )
                for (state in listOf(edit, edit.copy(zoom = 1f))) {
                    val corners = renderEdit(source, state).let {
                        listOf(
                            it.getPixel(0, 0), it.getPixel(it.width - 1, 0),
                            it.getPixel(0, it.height - 1), it.getPixel(it.width - 1, it.height - 1)
                        )
                    }
                    assertTrue("$state left a gap", corners.all { Color.alpha(it) > 200 })
                }
            }
        }
    }

    @Test fun filtersAndAdjustmentsChangeColor() {
        fun red(edit: EditState, of: Int = 100) = Color.red(renderEdit(gray(of), edit).getPixel(32, 32))
        assertTrue(red(EditState(tone = Tone(brightness = 0.5f))) > 130)
        assertTrue(red(EditState(tone = Tone(contrast = 0.5f))) < 100)

        val warm = renderEdit(gray(100), EditState(tone = Tone(warmth = 1f))).getPixel(32, 32)
        assertTrue(Color.red(warm) > Color.blue(warm) + 20)

        for (look in listOf(Look.MONO, Look.NOIR)) {
            val pixel = renderEdit(quadrants(), EditState(look = look)).getPixel(10, 10)
            assertEquals(look.title, Color.red(pixel), Color.blue(pixel))
        }

        val vignette = renderEdit(gray(200), EditState(vignette = 1f))
        assertEquals(200, Color.red(vignette.getPixel(32, 32)))
        assertTrue(Color.red(vignette.getPixel(1, 1)) < 70)
    }

    @Test fun autoStretchesAFlatPhoto() {
        val flat = gray(100).also { Canvas(it).drawRect(0f, 0f, 32f, 64f, Paint().apply { color = Color.rgb(150, 150, 150) }) }
        val auto = renderEdit(flat, EditState(tone = autoTone(flat)))
        val spread = Color.red(auto.getPixel(10, 10)) - Color.red(auto.getPixel(50, 10))
        assertTrue("spread was $spread", spread in 55..60)
    }

    @Test fun brushBlursWhereItPaintsAndFollowsThePhoto() {
        val source = quadrants()
        // A stroke along the red/green border.
        val edit = EditState(blur = listOf(listOf(Offset(0.5f, 0.1f), Offset(0.5f, 0.4f))))
        val blurred = renderEdit(source, edit)
        assertTrue(blurred.getPixel(99, 25) != Color.RED)
        assertEquals(Color.RED, blurred.getPixel(10, 25))
        assertEquals(Color.WHITE, blurred.getPixel(150, 75))
        // Turned clockwise, that spot is now to the right of center.
        assertTrue(renderEdit(source, edit.turned()).getPixel(75, 99) != Color.RED)

        val dot = renderEdit(source, EditState(blur = listOf(listOf(Offset(0.5f, 0.25f)))))
        assertTrue("a tap blurs a spot", dot.getPixel(99, 25) != Color.RED)
    }

    @Test fun touchesLandOnThePhotoUnderTheFinger() {
        fun assertSpot(x: Float, y: Float, spot: Offset) {
            assertEquals(x, spot.x, 0.01f)
            assertEquals(y, spot.y, 0.01f)
        }
        // A 400 px wide preview of a 200 x 100 photo.
        assertSpot(0.25f, 0.5f, photoPoint(200, 100, EditState(), 100f, 100f, 400))
        // Turned clockwise, the top left of the screen is the bottom left of the photo.
        assertSpot(0f, 1f, photoPoint(200, 100, EditState().turned(), 0f, 0f, 100))
        assertSpot(1f, 0f, photoPoint(200, 100, EditState(mirrored = true), 0f, 0f, 200))
    }

    @Test fun draggingMovesThePictureWithTheFingerAndStopsAtTheEdge() {
        val zoomed = EditState().moved(200, 100, 0f, 0f, 2f, 200)
        assertEquals(2f, zoomed.zoom)
        // Dragging right reveals what was to the left.
        assertTrue(zoomed.moved(200, 100, 20f, 0f, 1f, 200).panX < 0f)
        assertEquals(-1f, zoomed.moved(200, 100, 9999f, 0f, 1f, 200).panX)
        assertEquals(MAX_EDIT_ZOOM, zoomed.moved(200, 100, 0f, 0f, 100f, 200).zoom)
        // Nothing to move when the whole photo is already on screen.
        assertEquals(EditState(), EditState().moved(200, 100, 50f, 50f, 1f, 200))
    }
}
