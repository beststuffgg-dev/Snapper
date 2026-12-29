package com.snapper.app

import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import java.io.ByteArrayOutputStream
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class EditorTest {
    @get:Rule val rule = createComposeRule()

    @Test fun doneScoresExportsAndReportsOnce() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val task = taskForToday(1) as DailyTask.ColorHunt
        val file = File(context.cacheDir, "photo.jpg")
        val bitmap = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).apply { eraseColor(task.argb) }
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 100, it) }
        val exported = ByteArrayOutputStream()
        // Robolectric's MediaStore hands out this URI for the first insert.
        shadowOf(context.contentResolver)
            .registerOutputStream(Uri.parse("content://media/external/images/media/1"), exported)

        val results = mutableListOf<Score>()
        rule.setContent { EditorScreen(Uri.fromFile(file), task, {}) { _, score -> results.add(score) } }
        rule.waitUntil(5000) { runCatching { rule.onNodeWithText("Done").assertIsEnabled() }.isSuccess }
        rule.onNodeWithText("Done").performClick()
        rule.onNodeWithText("Done").assertDoesNotExist() // no second tap while saving
        rule.waitUntil(5000) { results.isNotEmpty() }

        assertEquals(1, results.size)
        assertTrue("score was ${results[0]}", results[0].total >= 95)
        assertTrue(exported.size() > 0)
    }
}
