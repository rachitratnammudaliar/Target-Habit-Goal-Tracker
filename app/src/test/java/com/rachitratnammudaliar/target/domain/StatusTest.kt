package com.rachitratnammudaliar.target.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class StatusTest {
    // Monday 2 November 2026.
    private val today = LocalDate.of(2026, 11, 2)
    private val start = LocalDate.of(2026, 10, 1)
    private val gym = Goal(Kind.CHECK, days = Days.ALL, startDay = start)
    private val run = Goal(Kind.AMOUNT, goalValue = 10.0, minValue = 2.0, days = Days.ALL, startDay = start)
    private val wake = Goal(Kind.BY_TIME, timeMinutes = 7 * 60, days = Days.WEEKDAYS, startDay = start)

    private fun log(type: LogType, day: LocalDate = today, value: Double = 1.0) = Log(type, day, value)
    private fun st(goal: Goal, vararg logs: Log, day: LocalDate = today, rulesFrom: LocalDate = LocalDate.MIN) =
        DayRules.state(goal, logs.toList(), day, today, rulesFrom)

    @Test
    fun handMarks() {
        assertEquals(Status.PENDING, st(gym).status)
        assertEquals(Status.DONE, st(gym, log(LogType.DONE)).status)
        assertEquals(Status.MISSED, st(gym, log(LogType.MISSED)).status)
        assertEquals(Status.SKIPPED, st(gym, log(LogType.SKIP)).status)
        val partly = st(gym, log(LogType.PARTLY, value = 0.0))
        assertEquals(Status.PARTLY, partly.status)
        assertTrue(partly.manual)
    }

    @Test
    fun skipWinsThenMissedThenPartlyThenDone() {
        assertEquals(Status.SKIPPED, st(gym, log(LogType.DONE), log(LogType.SKIP), log(LogType.MISSED)).status)
        assertEquals(Status.MISSED, st(run, log(LogType.HEALTH, value = 12.0), log(LogType.MISSED)).status)
        assertEquals(Status.PARTLY, st(gym, log(LogType.DONE), log(LogType.PARTLY)).status)
    }

    @Test
    fun amountsWithAMinimum() {
        assertEquals(Status.PENDING, st(run, log(LogType.HEALTH, value = 1.5)).status)
        val min = st(run, log(LogType.HEALTH, value = 2.0))
        assertEquals(Status.PARTLY, min.status)
        assertEquals(2.0, min.amount!!, 0.0)
        assertFalse(min.manual)
        assertEquals(Status.DONE, st(run, log(LogType.AMOUNT, value = 4.0), log(LogType.HEALTH, value = 10.0)).status)
        // A day that's over with some of it done is Partly done, with the number.
        val yesterday = today.minusDays(1)
        val past = st(run, log(LogType.HEALTH, yesterday, 1.5), day = yesterday)
        assertEquals(Status.PARTLY, past.status)
        assertEquals(1.5, past.amount!!, 0.0)
        // Partly done by hand with a number.
        assertEquals(6.0, st(run, log(LogType.PARTLY, value = 6.0)).amount!!, 0.0)
    }

    @Test
    fun timesCountAsDoneAndRememberLate() {
        val onTime = st(wake, log(LogType.TIME, value = 415.0))
        assertEquals(Status.DONE, onTime.status)
        assertFalse(onTime.late)
        val late = st(wake, log(LogType.TIME, value = 440.0))
        assertEquals(Status.DONE, late.status)
        assertTrue(late.late)
        assertEquals(440, late.time)
    }

    @Test
    fun unscheduledDaysAreNeutral() {
        val saturday = LocalDate.of(2026, 10, 31)
        assertEquals(Status.OFF, st(wake, day = saturday).status)
        assertEquals(Status.OFF, st(gym, day = start.minusDays(1)).status)
        assertEquals(Status.OFF, st(wake, log(LogType.TIME, saturday, 400.0), day = saturday).status)
    }

    @Test
    fun pauseIsAMultiDaySkip() {
        val paused = gym.copy(pauseStart = today.minusDays(3), pauseEnd = today.plusDays(3))
        assertEquals(Status.SKIPPED, st(paused).status)
        assertEquals(Status.SKIPPED, st(paused, day = today.minusDays(3)).status)
        assertEquals(Status.PENDING, st(paused, day = today.minusDays(4)).status)
    }

    @Test
    fun nothingIsMissedAutomatically() {
        assertEquals(Status.PENDING, st(gym, day = today.minusDays(30)).status)
        // Except days from before 2.0 was first opened, which keep their 1.x meaning.
        val rulesFrom = today.minusDays(10)
        assertEquals(Status.MISSED, st(gym, day = today.minusDays(11), rulesFrom = rulesFrom).status)
        assertEquals(Status.PENDING, st(gym, day = today.minusDays(10), rulesFrom = rulesFrom).status)
        assertEquals(Status.PENDING, st(gym, rulesFrom = today.plusDays(5)).status)
    }

    @Test
    fun hiddenWeeklyTargetsNeverWaitToBeMarked() {
        val weekly = gym.copy(weeklyTimes = 3)
        assertEquals(Status.OFF, st(weekly, day = today.minusDays(1)).status)
        assertEquals(Status.DONE, st(weekly, log(LogType.DONE)).status)
        val total = Goal(Kind.AMOUNT, goalValue = 15.0, weekTotal = true, startDay = start)
        assertEquals(Status.DONE, st(total, log(LogType.AMOUNT, value = 1.5)).status)
        assertEquals(Status.OFF, st(total).status)
    }

    @Test
    fun streaksSkipPartlyAndUnmarkedDontBreakMissedDoes() {
        val d = { n: Long -> today.minusDays(n) }
        val logs = mapOf(
            d(0) to listOf(log(LogType.DONE, d(0))),
            d(1) to listOf(log(LogType.SKIP, d(1))),
            d(2) to listOf(log(LogType.DONE, d(2))),
            d(3) to listOf(log(LogType.PARTLY, d(3))),
            // d(4) left unmarked
            d(5) to listOf(log(LogType.DONE, d(5))),
            d(6) to listOf(log(LogType.MISSED, d(6))),
            d(7) to listOf(log(LogType.DONE, d(7))),
            d(8) to listOf(log(LogType.DONE, d(8))),
            d(9) to listOf(log(LogType.DONE, d(9))),
            d(10) to listOf(log(LogType.DONE, d(10))),
        )
        val g = gym.copy(startDay = d(10))
        assertEquals(3, DayRules.currentStreak(g, logs, today))
        assertEquals(4, DayRules.bestStreak(g, logs, today))
        // Not done yet today doesn't break it either.
        assertEquals(2, DayRules.currentStreak(g, logs - d(0), today))
        val rate = DayRules.hitRate(g, logs, d(10), today, today)
        assertEquals(7, rate.done)
        assertEquals(9, rate.counted)
    }

    @Test
    fun perfectDay() {
        val goals = listOf(
            gym to mapOf(today to listOf(log(LogType.DONE))),
            wake to mapOf(today to listOf(log(LogType.TIME, value = 400.0))),
            run.copy(days = Days.WEEKEND) to emptyMap(),
        )
        val s = DayRules.dayScore(goals, today, today)
        assertEquals(2, s.done)
        assertEquals(2, s.due)
        assertTrue(s.perfect)
        val notYet = DayRules.dayScore(goals + (run to emptyMap()), today, today)
        assertFalse(notYet.perfect)
        // A skipped target doesn't stop a perfect day; a day with nothing due isn't perfect.
        assertTrue(DayRules.dayScore(goals + (run to mapOf(today to listOf(log(LogType.SKIP)))), today, today).perfect)
        assertFalse(DayRules.dayScore(emptyList(), today, today).perfect)
    }

    @Test
    fun toMarkListsUnmarkedPastDaysNewestFirst() {
        val rulesFrom = today.minusDays(3)
        val list = DayRules.toMark(
            listOf(
                Triple("gym", gym, mapOf(today.minusDays(1) to listOf(log(LogType.DONE, today.minusDays(1))))),
                Triple("wake", wake, emptyMap()),
                Triple("run", run, mapOf(today.minusDays(2) to listOf(log(LogType.HEALTH, today.minusDays(2), 3.0)))),
            ),
            today, rulesFrom,
        )
        // Fri 30 Oct is wake's last weekday before the weekend; Sat/Sun are off for it. Today isn't listed.
        assertEquals(
            listOf("run" to today.minusDays(1), "gym" to today.minusDays(2), "gym" to today.minusDays(3), "run" to today.minusDays(3), "wake" to today.minusDays(3)),
            list.sortedWith(compareByDescending<Pair<String, LocalDate>> { it.second }.thenBy { it.first }),
        )
    }

    @Test
    fun everyThreeDaysRepeatsFromItsStartWhateverTheWeekday() {
        // Sunday 29 November 2026, then Wednesday 2, Saturday 5 and Tuesday 8 December.
        val sunday = LocalDate.of(2026, 11, 29)
        val shower = Goal(Kind.CHECK, days = Days.ALL, startDay = sunday, everyDays = 3)
        val due = (0..9).map { sunday.plusDays(it.toLong()) }.filter { Goals.isScheduled(shower, it) }
        assertEquals(listOf(sunday, sunday.plusDays(3), sunday.plusDays(6), sunday.plusDays(9)), due)
        assertEquals(Status.OFF, DayRules.state(shower, emptyList(), sunday.plusDays(1), sunday.plusDays(1)).status)
        assertEquals(Status.PENDING, DayRules.state(shower, emptyList(), sunday.plusDays(3), sunday.plusDays(3)).status)
        assertEquals(Status.OFF, DayRules.state(shower, emptyList(), sunday.minusDays(3), sunday.plusDays(3)).status)
    }

    @Test
    fun aBedtimeAfterMidnightCountsForTheNightBefore() {
        // In bed by 02:00 is stored as 26:00; 01:30 is logged as 25:30.
        val bed = Goal(Kind.BY_TIME, timeMinutes = 26 * 60, days = Days.ALL, startDay = start)
        val onTime = st(bed, log(LogType.TIME, value = (25 * 60 + 30).toDouble()))
        assertEquals(Status.DONE, onTime.status)
        assertFalse(onTime.late)
        assertTrue(st(bed, log(LogType.TIME, value = (26 * 60 + 10).toDouble())).late)
        assertEquals(mapOf(5 to 26 * 60), DayTimes.parse("5=1560"))
        assertEquals(26 * 60, Times.afterMidnight(2 * 60, night = true))
        assertEquals(2 * 60, Times.afterMidnight(2 * 60, night = false))
        assertEquals(7 * 60, Times.afterMidnight(7 * 60, night = true))
    }
}
