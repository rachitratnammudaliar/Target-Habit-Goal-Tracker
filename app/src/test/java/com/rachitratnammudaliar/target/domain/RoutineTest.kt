package com.rachitratnammudaliar.target.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class RoutineTest {
    private val c = RoutineConfig()
    private val wednesday = LocalDate.of(2026, 12, 16)
    private val friday = LocalDate.of(2026, 12, 18)
    private val saturday = LocalDate.of(2026, 12, 19)
    private val maths = ClassSlot(1, "Mathematics", "PR20 3-53", 14 * 60 + 30, 17 * 60, false)
    private val java = ClassSlot(2, "Programming Java", "PR22A 4-408", 17 * 60 + 5, 19 * 60 + 30, false)
    // Lithuanian has its own tests below; here it is done so the older order stays the same.
    private val morning = setOf(Step.WAKE, Step.PRAY, Step.LITHUANIAN)

    private fun at(h: Int, m: Int = 0, day: LocalDate = wednesday, classes: List<ClassSlot> = listOf(maths, java), done: Set<Step> = morning, study: Int = 0, work: Int = 0) =
        DayInput(day, h * 60 + m, classes, done, study, work)

    private fun step(x: DayInput) = (Routine.now(x, c) as? RoutineNow.Do)?.step

    @Test fun wakeThenPrayFirst() {
        assertEquals(Step.WAKE, step(at(7, 40, done = emptySet())))
        assertEquals(Step.PRAY, step(at(7, 40, done = setOf(Step.WAKE, Step.LITHUANIAN))))
    }

    @Test fun studyFillsTheGapBeforeClass() {
        val now = Routine.now(at(10), c) as RoutineNow.Do
        assertEquals(Step.STUDY, now.step)
        assertEquals("0m of 4h · Mathematics at 14:30", now.detail)
    }

    @Test fun classShowsFifteenMinutesEarlyWithRoom() {
        val now = Routine.now(at(17, 0, classes = listOf(java)), c) as RoutineNow.Do
        assertEquals(Step.CLASS, now.step)
        assertEquals("Programming Java", now.title)
        assertEquals("17:05 · PR22A 4-408", now.detail)
        assertEquals(2L, now.classId)
    }

    @Test fun answeredClassMovesOn() {
        val classes = listOf(maths.copy(answered = true), java.copy(answered = true))
        assertEquals(Step.STUDY, step(at(15, classes = classes)))
    }

    @Test fun lateJavaPushesTheEveningAfterIt() {
        val classes = listOf(maths.copy(answered = true), java.copy(answered = true))
        // 18:00 is evening, but Java runs to 19:30, so study fills the gap until then.
        assertEquals(Step.STUDY, step(at(18, 30, classes = classes)))
        assertEquals(Step.NOTES, step(at(19, 31, classes = classes)))
        assertEquals(Step.GYM, step(at(19, 31, classes = classes, done = morning + Step.NOTES)))
        assertEquals(Step.FAMILY, step(at(19, 31, classes = classes, done = morning + Step.NOTES + Step.GYM)))
    }

    @Test fun familyFirstWhenChosen() {
        val x = at(18, 30, day = friday, classes = emptyList())
        assertEquals(Step.FAMILY, (Routine.now(x, c.copy(familyFirst = true)) as RoutineNow.Do).step)
    }

    @Test fun nightPrayerThenSleepThenNightCheck() {
        assertEquals(Step.NIGHT_PRAYER, step(at(22, 40)))
        assertEquals(Step.SLEEP, step(at(22, 40, done = morning + Step.NIGHT_PRAYER)))
        assertEquals(RoutineNow.NightCheck, Routine.now(at(23, 0), c))
        assertEquals(RoutineNow.NightCheck, Routine.now(at(1, 30), c))
    }

    @Test fun freeDayHasNoClassesAndABiggerStudyGoal() {
        val now = Routine.now(at(10, day = friday, classes = emptyList()), c) as RoutineNow.Do
        assertEquals(Step.STUDY, now.step)
        assertEquals("0m of 6h", now.detail)
    }

    @Test fun weekendGoalAndWorkAfterStudy() {
        val x = at(12, day = saturday, classes = emptyList(), study = 120)
        val now = Routine.now(x, c) as RoutineNow.Do
        assertEquals(Step.WORK, now.step)
        assertEquals("0m of 2h", now.detail)
        assertEquals(RoutineNow.Free, Routine.now(x.copy(workMinutes = 120), c))
    }

    @Test fun switchedOffStepsAreLeftOut() {
        val x = at(7, 40, done = emptySet())
        assertEquals(Step.PRAY, (Routine.now(x, c.copy(weekdayOff = setOf(Step.WAKE))) as RoutineNow.Do).step)
    }

    @Test fun lateStartStillPraysFirstAndClassesKeepTheirTime() {
        // Woke at 14:40: prayer first, then the class that is already on.
        assertEquals(Step.PRAY, step(at(14, 40, done = setOf(Step.WAKE, Step.LITHUANIAN))))
        assertEquals(Step.CLASS, step(at(14, 40)))
    }

    @Test fun studyGoalByMode() {
        assertEquals(480, c.studyGoal(wednesday, hasLessons = true, vacation = false, exam = true))
        assertEquals(360, c.studyGoal(wednesday, hasLessons = true, vacation = true, exam = false))
        assertEquals(240, c.studyGoal(wednesday, hasLessons = true, vacation = false, exam = false))
        assertEquals(120, c.studyGoal(saturday, hasLessons = false, vacation = false, exam = false))
    }

    @Test fun nextChangeIsTheNearestBoundary() {
        assertEquals(14 * 60 + 15, Routine.nextChange(at(10), c))
        assertEquals(23 * 60, Routine.nextChange(at(22, 45), c))
        assertNull(Routine.nextChange(at(23, 10), c))
    }

    @Test fun configRoundTripsAndKeepsDefaults() {
        val custom = c.copy(weekendOff = setOf(Step.NOTES, Step.CLASS), familyFirst = true, nightCheckAt = 22 * 60 + 30, studyVacation = 300)
        assertEquals(custom, RoutineConfigs.decode(RoutineConfigs.encode(custom)))
        assertEquals(RoutineConfig(), RoutineConfigs.decode(""))
        assertEquals(RoutineConfig(), RoutineConfigs.decode("nightCheckAt=99999;junk"))
    }

    @Test fun targetsMapToSteps() {
        assertEquals(Step.WAKE, Step.ofTarget("Wake up between 07:30 and 08:30"))
        assertEquals(Step.PRAY, Step.ofTarget("Morning prayer"))
        assertEquals(Step.PRAY, Step.ofTarget("Bible reading"))
        assertEquals(Step.NOTES, Step.ofTarget("Review today's notes, 15 min"))
        assertEquals(Step.STUDY, Step.ofTarget("Self-study, Friday 6 h"))
        assertEquals(Step.FAMILY, Step.ofTarget("Mom and Dad, 40 min"))
        assertEquals(Step.SLEEP, Step.ofTarget("In bed by 23:30"))
        assertNull(Step.ofTarget("Healthy food"))
    }

    @Test fun wakeIsTheFirstUnlockAfterSeven() {
        assertEquals(800L, PhoneUse.wakeAt(listOf(100L, 900L, 800L), after = 700L))
        assertNull(PhoneUse.wakeAt(listOf(100L), after = 700L))
    }

    @Test fun aQuickLookAtThePhoneIsNotLateBedtime() {
        val min = 60_000L
        val quick = PhoneUse.night(listOf(0L to 2 * min, 10 * min to 12 * min), from = 0L, to = 60 * min)
        assertFalse(PhoneUse.late(quick))
        val scrolling = PhoneUse.night(listOf(0L to 40 * min), from = 0L, to = 60 * min)
        assertTrue(PhoneUse.late(scrolling))
        assertEquals(40 * min, scrolling.lastUseEnd)
        // Use that started before the window only counts from the window's start.
        assertEquals(5 * min, PhoneUse.night(listOf(-30 * min to 5 * min), 0L, 60 * min).usedMillis)
    }

    @Test fun screenEventsPairIntoSessions() {
        val s = PhoneUse.sessions(listOf(10L to true, 20L to false, 30L to true, 35L to true, 50L to false, 70L to true), end = 100L)
        assertEquals(listOf(10L to 20L, 30L to 50L, 70L to 100L), s)
    }

    @Test fun asksAboutExamsWithinAWeekOnce() {
        val today = wednesday
        val exam = Exam("Java", today.plusDays(3))
        assertEquals(exam, RoutineAsks.examToAsk(listOf(exam), today, examMode = false, asked = emptySet()))
        assertNull(RoutineAsks.examToAsk(listOf(exam), today, examMode = false, asked = setOf(RoutineAsks.key(exam))))
        assertNull(RoutineAsks.examToAsk(listOf(exam), today, examMode = true, asked = emptySet()))
        assertNull(RoutineAsks.examToAsk(listOf(Exam("Far", today.plusDays(20))), today, false, emptySet()))
    }

    @Test fun timetableCheckOnSundayEvening() {
        val sunday = LocalDate.of(2026, 12, 20)
        assertTrue(RoutineAsks.askTimetable(sunday, 18 * 60, askedWeek = 0))
        assertFalse(RoutineAsks.askTimetable(sunday, 17 * 60, askedWeek = 0))
        assertFalse(RoutineAsks.askTimetable(sunday, 19 * 60, askedWeek = sunday.toEpochDay()))
        assertFalse(RoutineAsks.askTimetable(saturday, 19 * 60, askedWeek = 0))
    }

    @Test fun selfStudyAskOnFreeWeekdayMornings() {
        assertTrue(RoutineAsks.askSelfStudy(friday, 9 * 60 + 5, hasLessons = false, vacation = false, studied = 0, askedDay = 0))
        assertFalse(RoutineAsks.askSelfStudy(wednesday, 9 * 60 + 5, hasLessons = true, vacation = false, studied = 0, askedDay = 0))
        assertFalse(RoutineAsks.askSelfStudy(saturday, 9 * 60 + 5, hasLessons = false, vacation = false, studied = 0, askedDay = 0))
        assertFalse(RoutineAsks.askSelfStudy(friday, 9 * 60 + 5, hasLessons = false, vacation = false, studied = 30, askedDay = 0))
    }
}
