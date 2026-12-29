package com.snapper.app

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit

internal data class ReminderSettings(
    val on: Boolean = false,
    val time: LocalTime = LocalTime.of(18, 0),
    /** When reminders were last switched on. */
    val since: LocalDate = LocalDate.now(),
    /** Whether the player has said yes or no yet. */
    val asked: Boolean = false
)

/** The player's answer, from the offer on Home or the switch on the profile. */
internal fun ReminderSettings.turnedOn(on: Boolean) =
    copy(on = on, since = if (on) LocalDate.now() else since, asked = true)

internal enum class Nudge { DAILY, LAST_CALL }

internal data class Note(val title: String, val text: String)

private val LAST_CALL_AT = LocalTime.of(21, 30)
private const val QUIET_AFTER_DAYS = 7L
private const val NUDGE = "nudge"
private const val CHANNEL = "daily"
private const val NOTE_ID = 1

internal fun loadReminder(context: Context): ReminderSettings {
    val prefs = prefs(context)
    val defaults = ReminderSettings()
    return ReminderSettings(
        on = prefs.getBoolean("reminder_on", false),
        time = LocalTime.ofSecondOfDay(prefs.getInt("reminder_time", defaults.time.toSecondOfDay()).toLong()),
        since = prefs.getString("reminder_since", null)?.let(LocalDate::parse) ?: defaults.since,
        asked = prefs.contains("reminder_on")
    )
}

/** Stores the settings and sets or cancels the alarms to match. */
internal fun saveReminder(context: Context, settings: ReminderSettings) {
    prefs(context).edit()
        .putBoolean("reminder_on", settings.on)
        .putInt("reminder_time", settings.time.toSecondOfDay())
        .putString("reminder_since", settings.since.toString())
        .apply()
    scheduleReminders(context, settings)
}

/** When [nudge] fires each day, or null if these settings don't call for it. */
internal fun ReminderSettings.timeOf(nudge: Nudge): LocalTime? = when {
    !on -> null
    nudge == Nudge.DAILY -> time
    // No second message right on the heels of the first.
    else -> LAST_CALL_AT.takeIf { time <= LAST_CALL_AT.minusHours(1) }
}

internal fun nextAt(time: LocalTime, now: ZonedDateTime): ZonedDateTime =
    now.with(time).let { if (it.isAfter(now)) it else now.plusDays(1).with(time) }

/** Inexact alarms: Android may deliver them a little late, and they need no special permission. */
internal fun scheduleReminders(context: Context, settings: ReminderSettings = loadReminder(context)) {
    val alarms = context.getSystemService(AlarmManager::class.java)
    val now = ZonedDateTime.now()
    Nudge.entries.forEach { nudge ->
        val alarm = PendingIntent.getBroadcast(
            context, nudge.ordinal,
            Intent(context, ReminderReceiver::class.java).putExtra(NUDGE, nudge.name),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val time = settings.timeOf(nudge)
        if (time == null) alarms.cancel(alarm)
        else alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, nextAt(time, now).toInstant().toEpochMilli(), alarm)
    }
}

/** What to say when [nudge] fires, or null to stay quiet. */
internal fun reminderNote(nudge: Nudge, profile: Profile, since: LocalDate, today: LocalDate): Note? {
    if (today in profile.days) return null
    val lastSeen = maxOf(profile.days.keys.maxOrNull() ?: since, since)
    val away = ChronoUnit.DAYS.between(lastSeen, today)
    if (away > QUIET_AFTER_DAYS) return null
    val streak = progressOf(profile.days, today).streak
    val challenge = taskForToday(today.toEpochDay()).title
    fun oneOf(vararg notes: Note) = notes[(today.toEpochDay() % notes.size).toInt()]
    return when {
        nudge == Nudge.LAST_CALL -> Note(
            "Last call for your $streak-day streak", "$challenge before midnight, or it starts over."
        ).takeIf { streak > 0 }
        // Rather than nag someone who has clearly stopped, say so once and go quiet.
        away == QUIET_AFTER_DAYS -> Note(
            "We'll stop for now",
            "These reminders don't seem to be helping. Take a photo any time and they'll start again."
        )
        streak > 0 -> oneOf(
            Note("Day ${streak + 1} is waiting", "$challenge. Your streak would love it."),
            Note("Your $streak-day streak says hi", "$challenge to keep it going."),
            Note("Don't leave it hanging", "$streak in a row so far. Today: $challenge.")
        )
        else -> oneOf(
            Note("Today's challenge is ready", "$challenge. One photo does it."),
            Note("Your camera misses you", "$challenge and start a new streak."),
            Note("Got a minute?", "$challenge. Go on, look around.")
        )
    }
}

internal fun dismissReminder(context: Context) = NotificationManagerCompat.from(context).cancel(NOTE_ID)

private fun post(context: Context, note: Note) {
    val granted = Build.VERSION.SDK_INT < 33 ||
        context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    if (!granted) return
    val manager = NotificationManagerCompat.from(context)
    manager.createNotificationChannel(
        NotificationChannelCompat.Builder(CHANNEL, NotificationManagerCompat.IMPORTANCE_DEFAULT)
            .setName("Daily reminders").build()
    )
    val open = context.packageManager.getLaunchIntentForPackage(context.packageName) ?: return
    manager.notify(
        NOTE_ID,
        NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(note.title)
            .setContentText(note.text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(note.text))
            .setContentIntent(PendingIntent.getActivity(context, 0, open, PendingIntent.FLAG_IMMUTABLE))
            .setAutoCancel(true)
            .build()
    )
}

/** Runs at reminder times, and after a restart, update or clock change to put the alarms back. */
// Not exported, and the system broadcasts it listens for only restore alarms, so there is no action to check.
@SuppressLint("UnsafeProtectedBroadcastReceiver")
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val settings = loadReminder(context)
        val nudge = intent.getStringExtra(NUDGE)?.let(Nudge::valueOf)
        if (nudge != null && settings.on) {
            reminderNote(nudge, loadProfile(context), settings.since, LocalDate.now())?.let { post(context, it) }
        }
        scheduleReminders(context, settings)
    }
}
