package com.snapper.app

import android.content.Context
import org.json.JSONObject
import java.time.LocalDate
import java.util.UUID

/** The player. The id and the best score of each day are what an account would upload, if there is ever one. */
internal data class Profile(
    val id: String,
    val name: String,
    val joined: LocalDate,
    val days: Map<LocalDate, Int>
) {
    /** Only the best photo of a day counts, so a retake can improve the day but not farm it. */
    fun withPhoto(day: LocalDate, score: Int) = copy(days = days + (day to maxOf(score, days[day] ?: 0)))
}

/** XP to get from [level] to the next one: 100, 150, 200 and so on. */
private fun levelCost(level: Int) = 50 + 50 * level

internal data class Level(val number: Int, val xp: Int, val cost: Int)

internal fun levelFor(totalXp: Int): Level {
    var number = 1
    var left = totalXp
    while (left >= levelCost(number)) left -= levelCost(number++)
    return Level(number, left, levelCost(number))
}

internal data class Progress(
    val streak: Int,
    val bestStreak: Int,
    val points: Int,
    val daysPlayed: Int,
    val xp: Int,
    val doneToday: Boolean
) {
    val level get() = levelFor(xp)
}

/**
 * Everything is worked out from the days played, so there is no running total to fall out of step.
 * A day is worth its best score, plus 5 XP for each day of the streak it belongs to, up to 50.
 */
internal fun progressOf(days: Map<LocalDate, Int>, today: LocalDate): Progress {
    var run = 0
    var best = 0
    var xp = 0
    var previous: LocalDate? = null
    days.toSortedMap().forEach { (day, score) ->
        run = if (previous?.plusDays(1) == day) run + 1 else 1
        best = maxOf(best, run)
        xp += score + minOf(5 * run, 50)
        previous = day
    }
    // A streak stays alive until a whole day has been missed.
    val alive = previous?.isBefore(today.minusDays(1)) == false
    return Progress(if (alive) run else 0, best, days.values.sum(), days.size, xp, today in days)
}

internal fun loadProfile(context: Context): Profile {
    val stored = prefs(context).getString("profile", null)?.let { runCatching { readProfile(it) }.getOrNull() }
    if (stored != null) return stored
    // First run, or an upgrade: count the photos already taken.
    val today = LocalDate.now()
    var profile = Profile(UUID.randomUUID().toString(), "", today, emptyMap())
    loadHistory(context).forEach { entry ->
        runCatching { LocalDate.parse(entry.date) }.getOrNull()?.let { profile = profile.withPhoto(it, entry.score) }
    }
    return profile.copy(joined = profile.days.keys.minOrNull() ?: today).also { saveProfile(context, it) }
}

internal fun saveProfile(context: Context, profile: Profile) {
    val days = JSONObject()
    profile.days.forEach { (day, score) -> days.put(day.toString(), score) }
    val json = JSONObject()
        .put("id", profile.id).put("name", profile.name).put("joined", profile.joined.toString()).put("days", days)
    prefs(context).edit().putString("profile", json.toString()).apply()
}

private fun readProfile(text: String): Profile {
    val json = JSONObject(text)
    val days = json.getJSONObject("days")
    return Profile(
        json.getString("id"),
        json.getString("name"),
        LocalDate.parse(json.getString("joined")),
        days.keys().asSequence().associate { LocalDate.parse(it) to days.getInt(it) }
    )
}
