package com.rachitratnammudaliar.target.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class DayPlanTest {
    private val c = RoutineConfig()
    private val friday = LocalDate.of(2026, 12, 18)
    private val saturday = LocalDate.of(2026, 12, 19)
    private val sunday = LocalDate.of(2026, 12, 20)
    private val monday = LocalDate.of(2026, 12, 21)
    private val term = DayPlans(DayPlan.TERM_REST, examFrom = DayPlan.TERM_EXAM_FROM, examTo = DayPlan.TERM_EXAM_TO)

    private fun day(kind: DayKind, h: Int, m: Int = 0, done: Set<Step> = emptySet(), study: Int = 0, lith: Int = 0, topic: String = "", d: LocalDate = monday) =
        DayInput(d, h * 60 + m, emptyList(), done, study, 0, kind = kind, lithuanianMinutes = lith, topic = topic)

    // --- Which day is which ---

    @Test fun fridayAndSaturdayAreRestThenExamFocusFromSunday() {
        assertEquals(DayKind.REST, DayPlan.kind(term, friday))
        assertEquals(DayKind.REST, DayPlan.kind(term, saturday))
        assertEquals(DayKind.EXAM, DayPlan.kind(term, sunday))
        assertEquals(DayKind.EXAM, DayPlan.kind(term, LocalDate.of(2027, 1, 18)))
        assertEquals(DayKind.NORMAL, DayPlan.kind(term, LocalDate.of(2027, 1, 19)))
        assertEquals(DayKind.NORMAL, DayPlan.kind(term, LocalDate.of(2026, 12, 17)))
        // Rest only this once: next Friday is an exam day.
        assertEquals(DayKind.EXAM, DayPlan.kind(term, friday.plusWeeks(1)))
    }

    @Test fun restWinsOverFocusAndFocusWinsOverExam() {
        val p = term.copy(focusDay = monday.toEpochDay(), focusIds = setOf(1L))
        assertEquals(DayKind.FOCUS, DayPlan.kind(p, monday))
        assertEquals(DayKind.REST, DayPlan.kind(p.copy(restDays = p.restDays + monday.toEpochDay()), monday))
        // A focus without any pick is no focus.
        assertEquals(DayKind.EXAM, DayPlan.kind(term.copy(focusDay = monday.toEpochDay()), monday))
        // Focus is for one day only.
        assertEquals(DayKind.EXAM, DayPlan.kind(p, monday.plusDays(1)))
    }

    // --- What counts ---

    @Test fun restDayKeepsPrayerAndTheFamilyCall() {
        assertFalse(DayPlan.setAside(DayKind.REST, 1, "Morning prayer", emptySet()))
        assertFalse(DayPlan.setAside(DayKind.REST, 2, "Night prayer", emptySet()))
        assertFalse(DayPlan.setAside(DayKind.REST, 3, "Bible reading", emptySet()))
        assertFalse(DayPlan.setAside(DayKind.REST, 4, "Mom and Dad, 20 min", emptySet()))
        assertTrue(DayPlan.setAside(DayKind.REST, 5, "Self-study, weekend 2 h", emptySet()))
        assertTrue(DayPlan.setAside(DayKind.REST, 6, DayPlan.LITHUANIAN_TARGET, emptySet()))
        assertTrue(DayPlan.setAside(DayKind.REST, 7, "Gym or bodyweight workout", emptySet()))
        assertTrue(DayPlan.setAside(DayKind.REST, 8, "In bed by 23:30", emptySet()))
    }

    @Test fun focusCountsOnlyThePicksAndTheFamilyCall() {
        val picks = setOf(10L, 11L)
        assertFalse(DayPlan.setAside(DayKind.FOCUS, 10, "Self-study, 4 h (at least 3)", picks))
        assertFalse(DayPlan.setAside(DayKind.FOCUS, 11, DayPlan.LITHUANIAN_TARGET, picks))
        assertFalse(DayPlan.setAside(DayKind.FOCUS, 12, "Mom and Dad, 40 min", picks))
        assertTrue(DayPlan.setAside(DayKind.FOCUS, 13, "Morning prayer", picks))
        assertTrue(DayPlan.setAside(DayKind.FOCUS, 14, "Gym or bodyweight workout", picks))
    }

    @Test fun examFocusSwapsTheEverydayStudyForTheExamTarget() {
        assertTrue(DayPlan.setAside(DayKind.EXAM, 1, "Self-study, 4 h (at least 3)", emptySet()))
        assertTrue(DayPlan.setAside(DayKind.EXAM, 2, "Self-study, weekend 2 h", emptySet()))
        assertFalse(DayPlan.setAside(DayKind.EXAM, 3, DayPlan.EXAM_TARGET, emptySet()))
        assertTrue(DayPlan.setAside(DayKind.EXAM, 4, DayPlan.LITHUANIAN_TARGET, emptySet()))
        assertFalse(DayPlan.setAside(DayKind.EXAM, 5, "Morning prayer", emptySet()))
        assertFalse(DayPlan.setAside(DayKind.EXAM, 6, "Bible reading", emptySet()))
        assertFalse(DayPlan.setAside(DayKind.EXAM, 7, "Night prayer", emptySet()))
        assertFalse(DayPlan.setAside(DayKind.EXAM, 8, "Wake up between 07:30 and 08:30", emptySet()))
        assertFalse(DayPlan.setAside(DayKind.EXAM, 9, "In bed by 23:30", emptySet()))
        assertFalse(DayPlan.setAside(DayKind.EXAM, 10, "Mom and Dad, 20 min", emptySet()))
        // Only the basics in exam weeks: gym, steps, work, notes and the rest pause.
        assertTrue(DayPlan.setAside(DayKind.EXAM, 11, "Gym or bodyweight workout", emptySet()))
        assertTrue(DayPlan.setAside(DayKind.EXAM, 12, "Steps 12,000 or 8 km", emptySet()))
        assertTrue(DayPlan.setAside(DayKind.EXAM, 13, "Work and outreach, 1 h", emptySet()))
        assertTrue(DayPlan.setAside(DayKind.EXAM, 14, "Review notes, 15 min", emptySet()))
        assertTrue(DayPlan.setAside(DayKind.EXAM, 15, "Healthy food, no junk", emptySet()))
        // Outside exam focus the exam target never counts.
        assertTrue(DayPlan.setAside(DayKind.NORMAL, 3, DayPlan.EXAM_TARGET, emptySet()))
        assertFalse(DayPlan.setAside(DayKind.NORMAL, 1, "Self-study, 4 h (at least 3)", emptySet()))
    }

    @Test fun newTargetsBelongToTheirSteps() {
        assertEquals(Step.LITHUANIAN, Step.ofTarget(DayPlan.LITHUANIAN_TARGET))
        assertEquals(Step.FAMILY, Step.ofTarget(DayPlan.FAMILY_TARGET))
        assertEquals(Step.STUDY, Step.ofTarget(DayPlan.EXAM_TARGET))
    }

    // --- The widget on a rest day ---

    @Test fun restDayAsksOnlyForPrayerAndTheFamilyCall() {
        assertEquals(RoutineNow.Rest(Step.PRAY), Routine.now(day(DayKind.REST, 9, d = saturday), c))
        assertEquals(RoutineNow.Rest(null), Routine.now(day(DayKind.REST, 12, done = setOf(Step.PRAY), d = saturday), c))
        assertEquals(RoutineNow.Rest(Step.FAMILY), Routine.now(day(DayKind.REST, 18, 30, done = setOf(Step.PRAY), d = saturday), c))
        assertEquals(RoutineNow.Rest(Step.NIGHT_PRAYER), Routine.now(day(DayKind.REST, 22, 40, done = setOf(Step.PRAY, Step.FAMILY), d = saturday), c))
        assertEquals(RoutineNow.Rest(null), Routine.now(day(DayKind.REST, 22, 40, done = setOf(Step.PRAY, Step.FAMILY, Step.NIGHT_PRAYER), d = saturday), c))
        // The night check still comes at 23:00.
        assertEquals(RoutineNow.NightCheck, Routine.now(day(DayKind.REST, 23, 5, d = saturday), c))
    }

    // --- Exam focus ---

    @Test fun examDayIsStudyWithTheTopicAndEightHours() {
        val now = Routine.now(day(DayKind.EXAM, 10, done = setOf(Step.WAKE, Step.PRAY), study = 190, topic = "DMT: SQL joins"), c) as RoutineNow.Do
        assertEquals(Step.STUDY, now.step)
        assertEquals("3h 10m of 8h · DMT: SQL joins", now.detail)
        assertEquals(480, Routine.studyGoal(day(DayKind.EXAM, 10), c))
    }

    @Test fun examDayHasNoNotesWorkOrClasses() {
        val classes = listOf(ClassSlot(1, "Mathematics", "", 14 * 60 + 30, 17 * 60, false))
        val x = day(DayKind.EXAM, 15, done = setOf(Step.WAKE, Step.PRAY, Step.LITHUANIAN), study = 480).copy(classes = classes)
        // Study is done and there is no class, notes or work: free until the evening.
        assertEquals(RoutineNow.Free, Routine.now(x, c))
        assertEquals(Step.GYM, (Routine.now(x.copy(now = 18 * 60 + 10), c) as RoutineNow.Do).step)
        assertEquals("A short walk or the gym", (Routine.now(x.copy(now = 18 * 60 + 10), c) as RoutineNow.Do).detail)
    }

    @Test fun examStudyWordsShowTheBonus() {
        assertEquals("3h 10m of 8h", DayPlan.examStudy(190))
        assertEquals("8h ✓ · bonus to 10h", DayPlan.examStudy(480))
        assertEquals("9h 30m ✓ · bonus to 10h", DayPlan.examStudy(570))
        assertEquals("10h 🏆", DayPlan.examStudy(600))
    }

    @Test fun familyIsAtLeastTwentyMinutesEveryDay() {
        val now = Routine.now(day(DayKind.EXAM, 19, done = setOf(Step.WAKE, Step.PRAY, Step.LITHUANIAN, Step.GYM), study = 480), c) as RoutineNow.Do
        assertEquals(Step.FAMILY, now.step)
        assertEquals("At least 20 minutes · every day", now.detail)
    }

    // --- Lithuanian ---

    @Test fun lithuanianComesAfterStudyOrFromFivePm() {
        val morning = setOf(Step.WAKE, Step.PRAY)
        // Morning: study first.
        assertEquals(Step.STUDY, (Routine.now(day(DayKind.EXAM, 10, done = morning, study = 60), c) as RoutineNow.Do).step)
        // From 17:00, Lithuanian comes before more study.
        val five = Routine.now(day(DayKind.EXAM, 17, 0, done = morning, study = 300, lith = 10), c) as RoutineNow.Do
        assertEquals(Step.LITHUANIAN, five.step)
        assertEquals("10m / 30m · Mondly auto-counts", five.detail)
        // Study done early: Lithuanian next.
        assertEquals(Step.LITHUANIAN, (Routine.now(day(DayKind.EXAM, 13, done = morning, study = 480), c) as RoutineNow.Do).step)
        // 30 minutes reached: it's done even without a tick.
        assertEquals(Step.STUDY, (Routine.now(day(DayKind.EXAM, 17, 30, done = morning, study = 300, lith = 30), c) as RoutineNow.Do).step)
    }

    @Test fun aRunningLithuanianTimerKeepsTheStepUntilStopped() {
        val morning = setOf(Step.WAKE, Step.PRAY)
        // 35 minutes on the running timer: past 30, but it stays so the timer can be stopped and saved.
        val x = day(DayKind.EXAM, 17, 35, done = morning, study = 300, lith = 35).copy(lithuanianRunning = true)
        assertEquals(Step.LITHUANIAN, (Routine.now(x, c) as RoutineNow.Do).step)
        // Even in the morning, before 17:00.
        assertEquals(Step.LITHUANIAN, (Routine.now(x.copy(now = 9 * 60), c) as RoutineNow.Do).step)
        // Stopped at 35: done.
        assertEquals(Step.STUDY, (Routine.now(x.copy(lithuanianRunning = false), c) as RoutineNow.Do).step)
    }

    @Test fun widgetCountdownIsShort() {
        assertEquals("DMT 14d", DayPlan.countdownShort(DayPlan.TERM_EXAMS, monday))
        assertEquals("Java tomorrow", DayPlan.countdownShort(DayPlan.TERM_EXAMS, LocalDate.of(2027, 1, 11)))
        assertEquals("English today", DayPlan.countdownShort(DayPlan.TERM_EXAMS, LocalDate.of(2027, 1, 18)))
    }

    @Test fun mondlyMinutesAddOnlyWhatIsNew() {
        val usage = mapOf(DayPlan.MONDLY to 25 * 60_000L, "com.whatsapp" to 99 * 60_000L, "com.atistudios.mondly.other" to 5 * 60_000L)
        assertEquals(30, DayPlan.mondlyMinutes(usage))
        assertEquals(0, DayPlan.mondlyMinutes(mapOf("com.whatsapp" to 60_000L)))
        assertEquals(12, DayPlan.mondlyToAdd(30, 18))
        assertEquals(0, DayPlan.mondlyToAdd(18, 30))
    }

    // --- Skips ---

    @Test fun skipLogRoundTripsAndCountsTheWeek() {
        val list = listOf(
            SkipNote(monday, "Gym", SkipReason.IMPORTANT),
            SkipNote(monday.plusDays(1), "Class: Maths|x", SkipReason.NOT_NEEDED),
            SkipNote(monday.plusDays(2), "Study", SkipReason.NONE),
            SkipNote(monday.minusDays(1), "Gym", SkipReason.NONE),
        )
        val back = DayPlan.decodeSkips(DayPlan.encodeSkips(list))
        assertEquals(4, back.size)
        assertEquals("Class: Maths x", back[1].what)
        val week = DayPlan.weekSkips(back, monday.plusDays(3))
        assertEquals(1, week[SkipReason.IMPORTANT])
        assertEquals(1, week[SkipReason.NOT_NEEDED])
        assertEquals(1, week[SkipReason.NONE])
        assertEquals(2, DayPlan.trimSkips(back, monday.plusWeeks(8).plusDays(1)).size)
    }

    @Test fun staysHomeSuggestsMondlyThenTheTopic() {
        assertEquals(listOf("🇱🇹 30 min Mondly", "📚 Revise SQL joins"), DayPlan.swaps("SQL joins", lithuanianDone = false))
        assertEquals(listOf("📚 Study 30 min"), DayPlan.swaps("", lithuanianDone = true))
    }

    @Test fun restDaysRoundTrip() {
        assertEquals(DayPlan.TERM_REST, DayPlan.decodeDays(DayPlan.encodeDays(DayPlan.TERM_REST)))
        assertEquals(emptySet<Long>(), DayPlan.decodeDays(""))
    }

    @Test fun countdownNamesTheNextExam() {
        assertEquals("DMT exam in 14 days", DayPlan.countdown(DayPlan.TERM_EXAMS, monday))
        assertEquals("DMT exam today", DayPlan.countdown(DayPlan.TERM_EXAMS, LocalDate.of(2027, 1, 4)))
        assertEquals("English exam tomorrow", DayPlan.countdown(DayPlan.TERM_EXAMS, LocalDate.of(2027, 1, 17)))
        assertNull(DayPlan.countdown(DayPlan.TERM_EXAMS, LocalDate.of(2027, 1, 19)))
    }
}

class NoClassesTest {
    private val from = java.time.LocalDate.of(2026, 12, 20)
    private val to = java.time.LocalDate.of(2027, 1, 18)
    private val plans = DayPlans(examFrom = from, examTo = to)

    @org.junit.Test fun examFocusMeansNoClasses() {
        org.junit.Assert.assertTrue(DayPlan.noClasses(Modes(), plans, java.time.LocalDate.of(2026, 12, 23)))
    }

    @org.junit.Test fun focusDayInsideExamFocusHasNoClassesEither() {
        val d = java.time.LocalDate.of(2026, 12, 23)
        org.junit.Assert.assertTrue(DayPlan.noClasses(Modes(), plans.copy(focusDay = d.toEpochDay(), focusIds = setOf(1L)), d))
    }

    @org.junit.Test fun restDayAndVacationMeanNoClasses() {
        val d = java.time.LocalDate.of(2027, 2, 3)
        org.junit.Assert.assertTrue(DayPlan.noClasses(Modes(), DayPlans(restDays = setOf(d.toEpochDay())), d))
        org.junit.Assert.assertTrue(DayPlan.noClasses(Modes(vacationFrom = d, vacationTo = d), DayPlans(), d))
    }

    @org.junit.Test fun ordinaryDayAfterExamsHasClasses() {
        org.junit.Assert.assertFalse(DayPlan.noClasses(Modes(), plans, java.time.LocalDate.of(2027, 2, 3)))
        org.junit.Assert.assertTrue(DayPlan.noClasses(Modes(examMode = true), plans, java.time.LocalDate.of(2027, 2, 3)))
    }
}
