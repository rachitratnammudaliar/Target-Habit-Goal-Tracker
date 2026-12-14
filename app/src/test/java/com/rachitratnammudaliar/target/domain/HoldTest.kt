package com.rachitratnammudaliar.target.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class HoldTest {
    // Monday 2 November 2026.
    private val mon = LocalDate.of(2026, 11, 2)
    private val start = LocalDate.of(2026, 10, 26)

    @Test
    fun scoreRoundsUpToHalfPoints() {
        assertEquals(9.5, ScoreRound.up(9.1), 0.0)
        assertEquals(10.0, ScoreRound.up(9.6), 0.0)
        assertEquals(9.5, ScoreRound.up(9.5), 0.0)
        assertEquals(8.0, ScoreRound.up(8.0), 0.0)
        assertEquals(8.5, ScoreRound.up(8.01), 0.0)
        assertEquals(10.0, ScoreRound.up(10.4), 0.0)
        assertEquals("9.5", ScoreRound.text(9.1))
        assertEquals("10", ScoreRound.text(9.6))
        assertEquals("8", ScoreRound.text(8.0))
    }

    @Test
    fun slipsRoundTripThroughText() {
        val list = listOf(
            Slip(mon, HoldKind.SPEND, 1250, "snacks | late"),
            Slip(mon.minusDays(1), HoldKind.CLEAN),
        )
        val back = Slips.decode(Slips.encode(list))
        assertEquals(2, back.size)
        assertEquals(HoldKind.CLEAN, back[0].kind)
        assertEquals(1250L, back[1].cents)
        assertEquals("snacks   late", back[1].note)
        assertTrue(Slips.decode("garbage\n1|NOPE|0|").isEmpty())
    }

    @Test
    fun amountsParseToCents() {
        assertEquals(1250L, Slips.parseCents("12.50"))
        assertEquals(1250L, Slips.parseCents("12,5"))
        assertNull(Slips.parseCents("0"))
        assertNull(Slips.parseCents("abc"))
        assertEquals("€12.05", Slips.money(1205))
        assertEquals("€0.00", Slips.money(0))
    }

    @Test
    fun aDayIsHeldUnlessASlipIsLogged() {
        val slips = listOf(Slip(mon, HoldKind.CLEAN))
        assertFalse(HoldRules.held(slips, HoldKind.CLEAN, mon))
        assertTrue(HoldRules.held(slips, HoldKind.CLEAN, mon.minusDays(1)))
        assertTrue(HoldRules.held(slips, HoldKind.SPEND, mon))
    }

    @Test
    fun streakRestartsOnASlipAndBestIsKept() {
        // Held Mon 26 to Fri 30 Oct (5 days), slipped Sat 31 Oct, then Sun and Mon held.
        val slips = listOf(Slip(LocalDate.of(2026, 10, 31), HoldKind.CLEAN))
        assertEquals(2, HoldRules.streak(slips, HoldKind.CLEAN, mon, start))
        assertEquals(5, HoldRules.best(slips, HoldKind.CLEAN, mon, start))
        // With no slips the streak is every day since the start.
        assertEquals(8, HoldRules.streak(emptyList(), HoldKind.CLEAN, mon, start))
    }

    @Test
    fun junkFoodOnlyCountsOnWeekdays() {
        val sat = LocalDate.of(2026, 10, 31)
        assertFalse(HoldRules.applies(HoldKind.JUNK, sat))
        assertTrue(HoldRules.applies(HoldKind.JUNK, mon))
        // A slip on Friday, then the weekend does not add, Monday does.
        val fri = LocalDate.of(2026, 10, 30)
        assertEquals(1, HoldRules.streak(listOf(Slip(fri, HoldKind.JUNK)), HoldKind.JUNK, mon, start))
    }

    @Test
    fun wastedMoneyByWeekAndMonth() {
        val slips = listOf(
            Slip(mon, HoldKind.SPEND, 1500),
            Slip(mon.minusDays(3), HoldKind.SPEND, 700),   // Fri 30 Oct, last week and last month
            Slip(mon, HoldKind.CLEAN),
        )
        assertEquals(1500L, HoldRules.wastedThisWeek(slips, mon))
        assertEquals(1500L, HoldRules.wastedThisMonth(slips, mon))
        assertEquals(2200L, HoldRules.wasted(slips, LocalDate.of(2026, 10, 1), mon))
        assertEquals(mon, HoldRules.weekStart(mon.plusDays(3)))
    }

    @Test
    fun scrollingLimits() {
        val sat = LocalDate.of(2026, 10, 31)
        assertEquals(HoldRules.Scroll.FINE, HoldRules.scroll(60, mon))
        assertEquals(HoldRules.Scroll.WARN, HoldRules.scroll(75, mon))
        assertEquals(HoldRules.Scroll.SLIP, HoldRules.scroll(95, mon))
        assertEquals(HoldRules.Scroll.FINE, HoldRules.scroll(170, sat))
        assertEquals(HoldRules.Scroll.SLIP, HoldRules.scroll(190, sat))
    }

    @Test
    fun checkinIsWeekdaysAt2300() {
        assertEquals(23 * 60, HoldRules.CHECKIN_MINUTES)
        assertTrue(HoldRules.asksCheckin(mon))
        assertFalse(HoldRules.asksCheckin(LocalDate.of(2026, 10, 31)))
        assertFalse(HoldRules.asksCheckin(LocalDate.of(2026, 11, 1)))
    }

    @Test
    fun dailyRules() {
        assertTrue(DailyRules.wokeOnTime(7 * 60 + 30))
        assertTrue(DailyRules.wokeOnTime(8 * 60 + 30))
        assertFalse(DailyRules.wokeOnTime(7 * 60 + 29))
        assertFalse(DailyRules.wokeOnTime(8 * 60 + 31))
        assertTrue(DailyRules.bodyMoved(9000, 8.2))
        assertTrue(DailyRules.bodyMoved(12000, 3.0))
        assertFalse(DailyRules.bodyMoved(11000, 7.0))
        assertEquals(60, DailyRules.careerMinutes(mon))
        assertEquals(120, DailyRules.careerMinutes(LocalDate.of(2026, 11, 1)))
    }

    @Test
    fun studyTargetsByDay() {
        val sat = LocalDate.of(2026, 10, 31)
        assertEquals(DailyRules.Study(180, 240), DailyRules.study(mon, hasLessons = true, onVacation = false))
        assertEquals(DailyRules.Study(360, 360), DailyRules.study(mon, hasLessons = false, onVacation = false))
        assertEquals(DailyRules.Study(360, 360), DailyRules.study(mon, hasLessons = true, onVacation = true))
        assertEquals(DailyRules.Study(120, 120), DailyRules.study(sat, hasLessons = false, onVacation = false))
    }

    @Test
    fun extraStudyCarriesWithNoLimit() {
        val d1 = mon.minusDays(2)
        val d2 = mon.minusDays(1)
        val goals = mapOf(d1 to 240, d2 to 240)
        // Day one: 10 hours (600) = 360 extra. Day two: 3 hours (180) is 60 short, so 300 stays.
        assertEquals(360, DailyRules.carried(goals, mapOf(d1 to 600), d1, d2))
        assertEquals(300, DailyRules.carried(goals, mapOf(d1 to 600, d2 to 180), d1, mon))
        assertEquals(0, DailyRules.carried(goals, emptyMap(), d1, mon))
    }

    @Test
    fun examModeFreezesWorkUnlessTurnedOff() {
        val exam = Modes(examMode = true)
        assertTrue(Freeze.career(exam, true))
        assertFalse(Freeze.career(exam, false))
        assertFalse(Freeze.career(Modes(), true))
        assertEquals("Frozen in exam mode · streak kept", Freeze.careerNote(exam, true))
        assertNull(Freeze.careerNote(exam, false))
        val vac = Modes(vacationFrom = mon.minusDays(1), vacationTo = mon.plusDays(5))
        assertTrue(Freeze.lessons(vac, mon))
        assertFalse(Freeze.lessons(Modes(), mon))
    }

    @Test
    fun nextCheckinDay() {
        val fri = LocalDate.of(2026, 10, 30)
        // Monday before 23:00: today. After 23:00: Tuesday.
        assertEquals(mon, HoldRules.nextCheckinDay(mon, 22 * 60))
        assertEquals(mon.plusDays(1), HoldRules.nextCheckinDay(mon, 23 * 60))
        // Friday evening after the check-in, and the whole weekend: Monday.
        assertEquals(mon, HoldRules.nextCheckinDay(fri, 23 * 60 + 30))
        assertEquals(mon, HoldRules.nextCheckinDay(LocalDate.of(2026, 10, 31), 10 * 60))
        assertEquals(mon, HoldRules.nextCheckinDay(LocalDate.of(2026, 11, 1), 22 * 60))
    }

    @Test
    fun capsuleWords() {
        val exam = Modes(examMode = true, exams = listOf(Exam("Data Management Technology", mon.plusDays(21))))
        assertEquals("3 of 12 · Exam in 21 days", CapsuleText.title(3, 12, exam, mon))
        assertEquals("Data Management Technology", CapsuleText.detail(exam, mon, "Gym"))
        assertEquals("3 of 12", CapsuleText.title(3, 12, Modes(), mon))
        assertEquals("Next: Gym", CapsuleText.detail(Modes(), mon, "Gym"))
        assertEquals("All done for today", CapsuleText.detail(Modes(), mon, null))
        assertEquals("Nothing due", CapsuleText.title(0, 0, Modes(), mon))
        val vac = Modes(vacationFrom = mon, vacationTo = mon.plusDays(3))
        assertEquals("1 of 4 · Vacation", CapsuleText.title(1, 4, vac, mon))
    }
}
