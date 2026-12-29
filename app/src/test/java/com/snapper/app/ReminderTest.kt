package com.snapper.app

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationManager
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ReminderTest {
    private val context = ApplicationProvider.getApplicationContext<android.app.Application>()
    private val today = LocalDate.of(2026, 3, 10)

    private fun playedDaysAgo(vararg ago: Long) =
        Profile("id", "", today.minusDays(30), ago.associate { today.minusDays(it) to 50 })

    private fun note(nudge: Nudge, profile: Profile, since: LocalDate = today.minusDays(30)) =
        reminderNote(nudge, profile, since, today)

    @Test fun quietOnceTodayIsDone() {
        assertNull(note(Nudge.DAILY, playedDaysAgo(0, 1)))
        assertNull(note(Nudge.LAST_CALL, playedDaysAgo(0, 1)))
    }

    @Test fun lastCallOnlyWhenAStreakIsAtRisk() {
        assertTrue(note(Nudge.LAST_CALL, playedDaysAgo(1, 2))!!.title.contains("2-day"))
        assertNull(note(Nudge.LAST_CALL, playedDaysAgo(2)))
        assertNotNull(note(Nudge.DAILY, playedDaysAgo(2)))
    }

    @Test fun givesUpPolitelyAfterAWeek() {
        assertEquals("We'll stop for now", note(Nudge.DAILY, playedDaysAgo(7))!!.title)
        assertNull(note(Nudge.DAILY, playedDaysAgo(8)))
        // Switching reminders back on after a long break starts the week again.
        assertNotNull(note(Nudge.DAILY, playedDaysAgo(40), since = today))
    }

    @Test fun nextTimeIsTodayIfStillAheadElseTomorrow() {
        val noon = ZonedDateTime.of(today, LocalTime.NOON, ZoneId.of("Europe/London"))
        assertEquals(noon.withHour(18), nextAt(LocalTime.of(18, 0), noon))
        assertEquals(noon.plusDays(1).withHour(9), nextAt(LocalTime.of(9, 0), noon))
        assertEquals(noon.plusDays(1), nextAt(LocalTime.NOON, noon))
    }

    @Test fun switchingOnSetsBothAlarmsAndOffClearsThem() {
        val alarms = shadowOf(context.getSystemService(AlarmManager::class.java))
        saveReminder(context, ReminderSettings(on = true, asked = true))
        assertEquals(2, alarms.scheduledAlarms.size)
        saveReminder(context, ReminderSettings(on = true, time = LocalTime.of(21, 0), asked = true))
        assertEquals("a late reminder needs no last call", 1, alarms.scheduledAlarms.size)
        saveReminder(context, ReminderSettings(asked = true))
        assertEquals(0, alarms.scheduledAlarms.size)
    }

    @Test fun anAlarmPostsANotificationThatOpensTheApp() {
        shadowOf(context).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        saveReminder(context, ReminderSettings(on = true, asked = true))
        ReminderReceiver().onReceive(context, Intent().putExtra("nudge", Nudge.DAILY.name))

        val posted = shadowOf(context.getSystemService(NotificationManager::class.java)).allNotifications.single()
        assertNotNull(posted.extras.getString(Notification.EXTRA_TITLE))
        assertNotNull(posted.contentIntent)
        assertEquals("and the next one is lined up", 2,
            shadowOf(context.getSystemService(AlarmManager::class.java)).scheduledAlarms.size)
    }
}
