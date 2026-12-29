package com.snapper.app

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.time.LocalDate

/** The profile and reminder settings as screen state. Every change is saved as it is made. */
internal class PlayerState(private val context: Context) {
    var profile by mutableStateOf(loadProfile(context))
        private set
    var reminder by mutableStateOf(loadReminder(context))
        private set

    fun change(changed: Profile) {
        profile = changed
        saveProfile(context, changed)
    }

    fun change(changed: ReminderSettings) {
        reminder = changed
        saveReminder(context, changed)
    }

    /** Counts a finished photo. Returns the XP from before it, to show what it earned. */
    fun record(day: LocalDate, score: Int): Int {
        val before = progressOf(profile.days, day).xp
        change(profile.withPhoto(day, score))
        dismissReminder(context)
        return before
    }
}
