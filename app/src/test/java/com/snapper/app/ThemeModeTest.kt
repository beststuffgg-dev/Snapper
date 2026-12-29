package com.snapper.app

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The app follows the phone's setting, and the launch window already has the same background. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ThemeModeTest {
    @get:Rule val rule = createComposeRule()

    private fun assertBackground(expected: Color) {
        var drawn: Color? = null
        rule.setContent { SnapperMaterialTheme { drawn = MaterialTheme.colorScheme.background } }
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        assertEquals(expected, drawn)
        assertEquals(expected, Color(context.getColor(R.color.window_background)))
    }

    @Test @Config(qualifiers = "notnight")
    fun lightPhoneGetsLight() = assertBackground(LightColors.background)

    @Test @Config(qualifiers = "night")
    fun darkPhoneGetsDark() = assertBackground(DarkColors.background)
}
