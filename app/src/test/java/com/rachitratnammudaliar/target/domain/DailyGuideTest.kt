package com.rachitratnammudaliar.target.domain

import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class DailyGuideTest {
    private val date = LocalDate.of(2027, 1, 1)
    private fun day(done: Int, due: Int) = DayRules.DayScore(date, done, due)

    @Test fun paceRoundsUpAndStopsAtGoal() {
        assertEquals(16L, DailyGuide.pace(46, 3))
        assertEquals(46L, DailyGuide.pace(46, 1))
        assertEquals(0L, DailyGuide.pace(-1, 2))
    }

    @Test fun restIsNotFailure() {
        assertFalse(DailyGuide.recover(day(0, 0)))
        assertTrue(DailyGuide.recover(day(1, 3)))
        assertFalse(DailyGuide.recover(day(2, 3)))
    }

    @Test fun compareRatesAcrossNewYear() {
        val history = (13 downTo 0).map { day(1, if (it >= 7) 4 else 2).copy(day = date.minusDays(it.toLong())) }
        assertTrue(DailyGuide.trend(history).contains("Up from"))
        assertTrue(DailyGuide.trend(emptyList()).startsWith("No targets"))
    }
}
