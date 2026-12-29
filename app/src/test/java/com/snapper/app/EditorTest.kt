package com.snapper.app

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.saveable.SaverScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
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
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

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

    @Test fun editsSurviveTheActivityBeingRecreated() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val file = File(context.cacheDir, "rotate.jpg")
        file.outputStream().use {
            Bitmap.createBitmap(64, 48, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.JPEG, 90, it)
        }
        val restoration = StateRestorationTester(rule)
        restoration.setContent { EditorScreen(Uri.fromFile(file), taskForToday(1), {}) { _, _ -> } }
        fun open(tab: String) {
            rule.waitUntil(5000) { runCatching { rule.onNodeWithText("Done").assertIsEnabled() }.isSuccess }
            rule.onNodeWithText(tab).performClick()
        }
        open("Crop")
        rule.onNodeWithText("Mirror").performScrollTo().performClick()
        rule.onNodeWithText("Mirror").assertIsSelected()
        rule.onNodeWithText("1:1").performScrollTo().performClick()
        rule.onNodeWithText("1:1").assertIsSelected()

        restoration.emulateSavedInstanceStateRestore()

        rule.waitUntil(5000) { runCatching { rule.onNodeWithText("Done").assertIsEnabled() }.isSuccess }
        rule.onNodeWithText("Mirror").assertIsSelected() // still on the Crop tab
        rule.onNodeWithText("1:1").assertIsSelected()
    }

    @Test fun everyEditCanBeSavedAndRestored() {
        val edit = EditState(
            Look.NOIR, Tone(0.1f, 0.2f, 0.3f, 0.4f), 0.5f, CropShape.TALL, 2f, -0.5f, 0.25f, 3, true, -7f,
            listOf(listOf(Offset(0.1f, 0.2f), Offset(0.3f, 0.4f)), listOf(Offset(0.5f, 0.6f)))
        )
        val saved = with(EditStateSaver) { SaverScope { true }.save(edit)!! }
        assertEquals(edit, EditStateSaver.restore(saved))
    }

    @Test fun leavingWithEditsAsksFirst() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val file = File(context.cacheDir, "back.jpg")
        file.outputStream().use {
            Bitmap.createBitmap(64, 48, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.JPEG, 90, it)
        }
        var left = 0
        var passedOn = 0
        rule.setContent {
            BackHandler { passedOn++ } // stands in for the activity's own handler
            EditorScreen(Uri.fromFile(file), taskForToday(1), { left++ }) { _, _ -> }
        }
        rule.waitUntil(5000) { runCatching { rule.onNodeWithText("Done").assertIsEnabled() }.isSuccess }
        val back = rule.onNodeWithContentDescription("Back")

        back.performClick()
        assertEquals("nothing to lose, so no question", 1, left)

        rule.onNodeWithText("Vivid").performScrollTo().performClick()
        rule.waitForIdle() // runOnUiThread does not wait for the click to take effect
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() } // the system gesture
        rule.onNodeWithText("Keep editing").performClick()
        assertEquals("the editor must catch it first", 0, passedOn)
        back.performClick()
        rule.onNodeWithText("Keep editing").performClick()
        assertEquals(1, left)
        back.performClick()
        rule.onNodeWithText("Discard").performClick()
        assertEquals(2, left)
    }

    @Test fun slidersSayTheirValue() {
        var edit = EditState(tone = Tone(brightness = 0.25f))
        val source = EditSource(Bitmap.createBitmap(90, 120, Bitmap.Config.ARGB_8888))
        rule.setContent { EditTools(EditTool.ADJUST, {}, edit, source, { edit = it(edit) }, Modifier) }
        rule.onNodeWithContentDescription("Brightness")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "+25"))
    }
}
