package com.snapper.app

import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ProgressTest {
    private val context = ApplicationProvider.getApplicationContext<android.app.Application>()
    private val today = LocalDate.of(2026, 3, 1) // right after a month boundary

    private fun days(vararg ago: Pair<Int, Int>) = ago.associate { (back, score) -> today.minusDays(back.toLong()) to score }

    @Test fun xpIsPointsPlusAGrowingStreakBonus() {
        val progress = progressOf(days(2 to 80, 1 to 50, 0 to 0), today)
        assertEquals(3, progress.streak)
        assertEquals(130, progress.points)
        assertEquals(80 + 5 + 50 + 10 + 0 + 15, progress.xp)
    }

    @Test fun streakSurvivesUntilAWholeDayIsMissed() {
        assertEquals(2, progressOf(days(2 to 10, 1 to 10), today).streak)
        val lapsed = progressOf(days(3 to 10, 2 to 10), today)
        assertEquals(0, lapsed.streak)
        assertEquals(2, lapsed.bestStreak)
        assertEquals("XP already earned is kept", 35, lapsed.xp)
    }

    @Test fun bonusStopsAtFifty() {
        val month = (0..19).associate { today.minusDays(it.toLong()) to 0 }
        assertEquals((1..20).sumOf { minOf(5 * it, 50) }, progressOf(month, today).xp)
    }

    @Test fun levelsCostFiftyMoreEachTime() {
        assertEquals(Level(1, 99, 100), levelFor(99))
        assertEquals(Level(2, 0, 150), levelFor(100))
        assertEquals(Level(4, 25, 250), levelFor(475))
    }

    @Test fun aRetakeImprovesTheDayButCannotFarmIt() {
        val profile = Profile("id", "", today, emptyMap()).withPhoto(today, 60).withPhoto(today, 40).withPhoto(today, 75)
        assertEquals(mapOf(today to 75), profile.days)
    }

    @Test fun earlierPhotosCountAndTheIdStays() {
        val uri = Uri.parse("content://photo/1")
        saveHistory(
            context,
            listOf(PhotoEntry(uri, "t", 70, "2026-02-28"), PhotoEntry(uri, "t", 90, "2026-02-28"), PhotoEntry(uri, "t", 30, "2026-02-27"))
        )
        val first = loadProfile(context)
        assertEquals(mapOf(LocalDate.of(2026, 2, 28) to 90, LocalDate.of(2026, 2, 27) to 30), first.days)
        assertEquals(LocalDate.of(2026, 2, 27), first.joined)
        saveProfile(context, first.copy(name = "Sam"))
        assertEquals(first.copy(name = "Sam"), loadProfile(context))
    }
}
