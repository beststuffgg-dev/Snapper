package com.snapper.app

import android.content.ContentProvider
import android.content.ContentValues
import android.database.MatrixCursor
import android.net.Uri
import android.provider.MediaStore
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Stands in for the gallery: two photos, ids 7 and 8. */
class TwoPhotoProvider : ContentProvider() {
    override fun onCreate() = true
    override fun query(uri: Uri, projection: Array<String>?, where: String?, args: Array<String>?, sort: String?) =
        MatrixCursor(arrayOf(MediaStore.Images.Media._ID)).apply { addRow(arrayOf(7L)); addRow(arrayOf(8L)) }
    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, where: String?, args: Array<String>?) = 0
    override fun update(uri: Uri, values: ContentValues?, where: String?, args: Array<String>?) = 0
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PickerTest {
    @get:Rule val rule = createComposeRule()

    @Test fun tappingATodayPhotoPicksIt() {
        shadowOf(ApplicationProvider.getApplicationContext<android.app.Application>())
            .grantPermissions(android.Manifest.permission.READ_MEDIA_IMAGES)
        Robolectric.buildContentProvider(TwoPhotoProvider::class.java).create(MediaStore.AUTHORITY)

        var picked: Uri? = null
        rule.setContent { PickerScreen(taskForToday(1), {}, { picked = it }, {}) }
        rule.waitUntil(5000) {
            rule.onAllNodesWithContentDescription("Photo 2 from today").fetchSemanticsNodes().isNotEmpty()
        }
        rule.onNodeWithContentDescription("Photo 2 from today").performClick()

        assertEquals("content://media/external/images/media/8", picked.toString())
    }
}
