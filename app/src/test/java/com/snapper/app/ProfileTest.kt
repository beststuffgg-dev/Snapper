package com.snapper.app

import android.app.NotificationManager
import android.content.pm.PackageManager
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ProfileTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    @Test fun homeOpensTheProfileAndTheNameIsKept() {
        rule.onNodeWithContentDescription("Open profile", useUnmergedTree = true).performClick()
        rule.onNodeWithText("Your name").performTextInput("Sam")
        rule.waitForIdle()
        assertEquals("Sam", loadProfile(rule.activity).name)
        rule.onNodeWithText("Daily reminder").performScrollTo().assertIsDisplayed()
    }

    @Test fun noWarningAboutNotificationsBeforeAnyoneAskedForThem() {
        shadowOf(rule.activity.getSystemService(NotificationManager::class.java)).setNotificationsEnabled(false)
        rule.onNodeWithContentDescription("Open profile", useUnmergedTree = true).performClick()
        rule.onNodeWithText("Daily reminder").assertExists()
        rule.onNodeWithText("Notifications are turned off for Snapper.").assertDoesNotExist()
        // Turning the switch on and being unable to is when it matters.
        rule.onNodeWithText("Daily reminder").performScrollTo().performClick()
        rule.waitForIdle()
        val request = shadowOf(rule.activity).lastRequestedPermission
        rule.runOnUiThread {
            val denied = IntArray(request.requestedPermissions.size) { PackageManager.PERMISSION_DENIED }
            rule.activity.onRequestPermissionsResult(request.requestCode, request.requestedPermissions, denied)
        }
        rule.onNodeWithText("Notifications are turned off for Snapper.").performScrollTo().assertIsDisplayed()
    }
}
