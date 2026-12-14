package com.rachitratnammudaliar.target.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class InsightsTest {
    private val day = LocalDate.of(2026, 12, 14)

    @Test fun rangesCountTheirDays() {
        assertEquals(1, InsightRanges.today(day).length)
        assertEquals(7, InsightRanges.week(day).length)
        assertEquals(30, InsightRanges.custom(day, 30).length)
        assertEquals(1, InsightRanges.custom(day, 0).length)
    }

    @Test fun theRangeBeforeHasTheSameLengthAndEndsTheDayBefore() {
        val week = InsightRanges.week(day)
        val before = week.previous()
        assertEquals(7, before.length)
        assertEquals(week.from.minusDays(1), before.to)
        assertEquals(7, week.days.size)
        assertEquals(day, week.days.last())
    }

    @Test fun anAreaScoreIsTheShareDoneOutOfTen() {
        assertEquals(5.0, AreaScores.score(2, 4)!!, 0.0001)
        assertEquals(10.0, AreaScores.score(3, 3)!!, 0.0001)
        assertEquals(0.0, AreaScores.score(0, 5)!!, 0.0001)
        assertNull(AreaScores.score(0, 0))
        assertEquals(10.0, AreaScores.score(9, 3)!!, 0.0001)
    }

    @Test fun theLifeScoreSkipsAreasWithNothingDue() {
        assertEquals(7.0, AreaScores.overall(listOf(8.0, null, 6.0))!!, 0.0001)
        assertNull(AreaScores.overall(listOf(null, null)))
        assertNull(AreaScores.overall(emptyList()))
    }

    @Test fun theChangeIsShownWithItsSign() {
        assertEquals("+0.4", AreaScores.delta(7.4, 7.0))
        assertEquals("-1.0", AreaScores.delta(6.0, 7.0))
        assertEquals("0.0", AreaScores.delta(7.0, 7.0))
        assertNull(AreaScores.delta(7.0, null))
    }

    @Test fun theRadarStartsAtTheTopAndGoesClockwise() {
        val (x0, y0) = RadarMath.corner(0, 6, 100f, 100f, 50f)
        assertEquals(100f, x0, 0.01f); assertEquals(50f, y0, 0.01f)
        val (x3, y3) = RadarMath.corner(3, 6, 100f, 100f, 50f)
        assertEquals(100f, x3, 0.01f); assertEquals(150f, y3, 0.01f)
        val (x1, _) = RadarMath.corner(1, 6, 100f, 100f, 50f)
        assert(x1 > 100f)
    }

    @Test fun theRadarRadiusFollowsTheScore() {
        assertEquals(50f, RadarMath.radiusFor(10.0, 50f), 0.001f)
        assertEquals(25f, RadarMath.radiusFor(5.0, 50f), 0.001f)
        assertEquals(0f, RadarMath.radiusFor(null, 50f), 0.001f)
        assertEquals(50f, RadarMath.radiusFor(14.0, 50f), 0.001f)
    }
}
