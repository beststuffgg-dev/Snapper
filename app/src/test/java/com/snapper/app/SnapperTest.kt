package com.snapper.app

import android.graphics.Bitmap
import android.graphics.Color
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

    @Test fun colorScoreRewardsTheColorAndRejectsOthers() {
        REAL_COLORS.forEach { assertEquals(it.name, 100, scoreColor(solid(it.argb), it.argb)) }
        val tomato = REAL_COLORS.first { it.name == "tomato red" }.argb
        val charcoal = REAL_COLORS.first { it.name == "charcoal" }.argb
        assertTrue(scoreColor(solid(Color.GRAY), tomato) < 10)
        assertTrue(scoreColor(solid(Color.WHITE), charcoal) < 10)
        val shaded = Color.rgb(Color.red(tomato) * 85 / 100, Color.green(tomato) * 85 / 100, Color.blue(tomato) * 85 / 100)
        assertTrue(scoreColor(solid(shaded), tomato) > 70)
    }

    @Test fun historyKeepsOrderAndLocation() {
        val entries = (1..5).map { PhotoEntry(Uri.parse("content://p/$it"), "t|$it", it, "2026-01-01", 1.5, null, it == 2) }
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
