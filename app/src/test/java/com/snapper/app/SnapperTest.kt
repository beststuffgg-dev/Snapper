package com.snapper.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.net.Uri
import androidx.compose.ui.geometry.Offset
import androidx.exifinterface.media.ExifInterface
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class SnapperTest {
    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()

    private fun stripes(width: Int, height: Int) = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply {
        for (x in 0 until width) for (y in 0 until height) setPixel(x, y, if (x / 4 % 2 == 0) Color.BLACK else Color.WHITE)
    }

    @Test fun oneWordTermsMatchWholeWordsOnly() {
        assertFalse(ObjectClassifier.matches(listOf("car"), "Carpet"))
        assertFalse(ObjectClassifier.matches(listOf("traffic light"), "Light"))
        assertTrue(ObjectClassifier.matches(listOf("cup"), "coffee cup"))
        assertTrue(ObjectClassifier.matches(listOf("school bus"), "school bus"))
    }

    @Test fun dailyTaskAlternatesAndReadsNaturally() {
        val tasks = (0L until 80L step 2).map { taskForToday(it) as DailyTask.ObjectHunt }
        assertEquals(SNAPPER_OBJECT_LABELS, tasks.map { it.label })
        assertEquals("Find sunglasses", tasks.first { it.label == "sunglasses" }.title)
        assertEquals("Find an apple", tasks.first { it.label == "apple" }.title)
        assertEquals(REAL_COLORS.map { "Capture ${it.name}" }, (1L until 2L * REAL_COLORS.size step 2).map { taskForToday(it).title })
    }

    private fun solid(argb: Int) = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888).apply { eraseColor(argb) }

    private val tomato = REAL_COLORS.first { it.name == "tomato red" }.argb

    private fun total(bitmap: Bitmap, argb: Int) = scoreColor(bitmap, argb, "it").total

    private fun darker(argb: Int, percent: Int) =
        Color.rgb(Color.red(argb) * percent / 100, Color.green(argb) * percent / 100, Color.blue(argb) * percent / 100)

    @Test fun colorScoreRewardsTheColorAndRejectsOthers() {
        REAL_COLORS.forEach { assertEquals(it.name, 100, total(solid(it.argb), it.argb)) }
        val charcoal = REAL_COLORS.first { it.name == "charcoal" }.argb
        assertEquals(0, total(solid(Color.GRAY), tomato))
        assertEquals(0, total(solid(Color.WHITE), charcoal))
        assertTrue(total(solid(darker(tomato, 85)), tomato) > 70)
    }

    @Test fun colorBreakdownSaysWhatLostThePoints() {
        val half = solid(Color.GRAY)
        Canvas(half).drawRect(0f, 0f, 16f, 32f, Paint().apply { color = tomato })
        val score = scoreColor(half, tomato, "tomato red")
        val (coverage, shade, middle) = score.parts
        assertEquals(38, coverage.points) // 50% of the 80% needed, out of 60
        assertEquals("50% of the photo is tomato red. 80% or more earns full points.", coverage.reason)
        assertEquals(30, shade.points)
        assertEquals(6, middle.points)
        assertEquals("Move closer so tomato red fills more of the frame.", score.tip)
        assertEquals("Yours is darker than tomato red.", scoreColor(solid(darker(tomato, 62)), tomato, "tomato red").parts[1].reason)
    }

    /** Blocks of two grays: hard edges everywhere. */
    private fun blocks(dark: Int, light: Int) = Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888).apply {
        for (x in 0 until 256) for (y in 0 until 256) {
            val v = if ((x / 16 + y / 16) % 2 == 0) dark else light
            setPixel(x, y, Color.rgb(v, v, v))
        }
    }

    @Test fun objectScoreNeedsTheObjectThenJudgesFocusAndLight() {
        val sharp = blocks(60, 190)
        assertEquals(100, scoreObject(sharp, 90, "a cup").total)
        assertEquals(0, scoreObject(sharp, 0, "a cup").total)

        val smeared = Bitmap.createScaledBitmap(Bitmap.createScaledBitmap(sharp, 32, 32, true), 256, 256, true)
        val soft = scoreObject(smeared, 90, "a cup")
        assertEquals("Blurry.", soft.parts[1].reason)
        assertEquals(0, soft.parts[1].points)
        assertEquals("Hold still, and step back if the camera can't focus that close.", soft.tip)

        val dim = scoreObject(blocks(5, 30), 90, "a cup").parts[2]
        assertEquals("Too dark in places to show detail.", dim.reason)
        assertEquals(0, dim.points)

        val unsure = scoreObject(sharp, 14, "a cup")
        assertEquals(listOf(14, 6, 6), unsure.parts.map { it.points })
    }

    @Test fun historyKeepsOrderAndLocation() {
        val entries = (1..5).map {
            val parts = listOf(ScorePart("Focus", it, 15, "Sharp | \"crisp\"."))
            PhotoEntry(Uri.parse("content://p/$it"), "t|$it", it, "2026-01-01", 1.5, null, it == 2, parts, "tip $it")
        }
        saveHistory(context, entries)
        assertEquals(entries, loadHistory(context))
    }

    @Test fun historyFromTheOldFormatIsKept() {
        context.getSharedPreferences("snapper", 0).edit()
            .putStringSet("entries", setOf("content://p/1|Find a cup|40|2026-01-01|||false", "content://p/2|Find a dog|90|2026-01-03|1.0|2.0|true"))
            .commit()
        val loaded = loadHistory(context)
        assertEquals(listOf(90, 40), loaded.map { it.score })
        assertEquals(2.0, loaded.first().longitude!!, 0.0)
    }

    @Test fun squareCropAndBlurReachTheExport() {
        val source = stripes(200, 100)
        val cropped = renderEdit(source, EditState(cropSquare = true))
        assertEquals(100 to 100, cropped.width to cropped.height)
        val blurred = renderEdit(source, EditState(blurLines = listOf(Offset(0.2f, 0.5f) to Offset(0.8f, 0.5f))))
        val onLine = Color.red(blurred.getPixel(100, 50))
        assertTrue("blurred pixel should be grey, was $onLine", onLine in 40..215)
        assertEquals(source.getPixel(100, 2), blurred.getPixel(100, 2))
    }

    @Test fun loadBitmapAppliesExifRotation() {
        val file = File(context.cacheDir, "rotated.jpg")
        file.outputStream().use { stripes(200, 100).compress(Bitmap.CompressFormat.JPEG, 90, it) }
        ExifInterface(file).apply {
            setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_ROTATE_90.toString())
            saveAttributes()
        }
        val bitmap = loadBitmap(context, Uri.fromFile(file), 1024)!!
        assertEquals(100 to 200, bitmap.width to bitmap.height)
    }

    @Test fun appStarts() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario -> scenario.onActivity { assertFalse(it.isFinishing) } }
    }
}
