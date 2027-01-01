package com.rachitratnammudaliar.target.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class ProgressTest {
    private val today = LocalDate.of(2026, 11, 4) // Wednesday
    private val start = LocalDate.of(2026, 9, 1)

    private fun inputs(
        courses: List<CourseGrade> = emptyList(),
        rate: Goals.Rate = Goals.Rate(0, 0),
        status: Status = Status.PENDING,
        score: DayRules.DayScore = DayRules.DayScore(today, 0, 0),
        minutes: Long = 0,
        lessons: List<String?> = emptyList(),
        attendance: Pair<Int, Int> = 0 to 0,
    ) = GoalInputs(today, courses, { _, _, _ -> rate }, { _, _ -> status }, score, { _, _, _ -> minutes }, lessons, { _, _ -> attendance })

    private fun goal(type: GoalType, threshold: Int = 0, course: Long? = null, target: Long? = null) = GoalDef(type, threshold, course, target, start)

    @Test fun annualStudyPaceUsesCalendarYearAndCourse() {
        val jan = LocalDate.of(2028, 1, 1)
        val x = GoalInputs(jan, emptyList(), { _, _, _ -> Goals.Rate(0,0) }, { _, _ -> Status.OFF },
            DayRules.DayScore(jan, 0, 0), { id, from, to ->
                assertEquals(2L, id)
                assertEquals(jan, from)
                assertEquals(jan, to)
                0L
            }, emptyList(), { _, _ -> 0 to 0 })
        val plan = GoalRules.progress(goal(GoalType.STUDY_YEAR, 36600, course = 2L), x)
        assertEquals("Course timer · 60 min per day from today", plan.note)
    }

    @Test
    fun semesterAverageGoalIsComputedFromCourses() {
        val courses = listOf(
            CourseGrade(1, "Programming", Frac(9375, 1000), 800, provisional = false, complete = false),
            CourseGrade(2, "Maths", Frac.of(8), 800, provisional = true, complete = true),
        )
        val p = GoalRules.progress(goal(GoalType.SEMESTER_AVERAGE, 800), inputs(courses))
        assertEquals("8.69 of 8", p.text) // (9.375 + 8) / 2 = 8.6875
        assertTrue(p.provisional)
        assertEquals(1f, p.fraction)
        assertFalse(p.met) // one course is not final yet
        assertTrue(p.onTrack)
        val ungraded = GoalRules.progress(goal(GoalType.SEMESTER_AVERAGE, 900), inputs(courses + CourseGrade(3, "Law", null, 800, false, false)))
        assertFalse(ungraded.met)
        assertEquals("1 course(s) have no grade yet", ungraded.note)
    }

    @Test
    fun everyCourseAtItsFloor() {
        val courses = listOf(CourseGrade(1, "Programming", Frac.of(9), 800, false, true), CourseGrade(2, "Maths", Frac(75, 10), 800, false, false))
        val p = GoalRules.progress(goal(GoalType.ALL_COURSES_FLOOR), inputs(courses))
        assertFalse(p.met)
        assertEquals("1 of 2 courses at their floor", p.text)
        assertEquals("Below the floor: Maths 7.50", p.note)
    }

    @Test
    fun courseGradeAndHitRate() {
        val c = listOf(CourseGrade(1, "Programming", Frac(85, 10), 800, false, false))
        val p = GoalRules.progress(goal(GoalType.COURSE_GRADE, 900, course = 1), inputs(c))
        assertEquals("8.50 of 9", p.text)
        assertFalse(p.met)
        val r = GoalRules.progress(goal(GoalType.TARGET_HIT_RATE, 8000, target = 5), inputs(rate = Goals.Rate(8, 10)))
        assertEquals("80% of 80%", r.text)
        assertTrue(r.met)
    }

    @Test
    fun studyAndDailyGoals() {
        assertEquals("6.5 of 10 h", GoalRules.progress(goal(GoalType.STUDY_HOURS_WEEK, 1000), inputs(minutes = 390)).text)
        assertTrue(GoalRules.progress(goal(GoalType.STUDY_TODAY, 200), inputs(minutes = 125)).met)
        val perfect = GoalRules.progress(goal(GoalType.PERFECT_DAY), inputs(score = DayRules.DayScore(today, 3, 3)))
        assertTrue(perfect.met)
        val lessons = GoalRules.progress(goal(GoalType.LESSONS_TODAY), inputs(lessons = listOf("DONE", null)))
        assertEquals("1 of 2 attended", lessons.text)
        assertEquals("1 not answered yet", lessons.note)
        assertTrue(GoalRules.progress(goal(GoalType.TARGET_TODAY, target = 1), inputs(status = Status.DONE)).met)
        assertEquals("75% of 90% (3 of 4)", GoalRules.progress(goal(GoalType.LESSON_ATTENDANCE, 9000), inputs(attendance = 3 to 4)).text)
    }

    @Test
    fun studyMinutesSplitAtMidnightInLocalTime() {
        val zone = ZoneId.of("Europe/Vilnius")
        val start = LocalDateTime.of(2026, 11, 3, 23, 15).atZone(zone).toInstant().toEpochMilli()
        val end = LocalDateTime.of(2026, 11, 4, 1, 0).atZone(zone).toInstant().toEpochMilli()
        assertEquals(mapOf(LocalDate.of(2026, 11, 3) to 45L, LocalDate.of(2026, 11, 4) to 60L), WeekStats.minutesByDay(start, end, zone))
        assertTrue(WeekStats.minutesByDay(end, start, zone).isEmpty())
    }

    @Test
    fun weeklyRatesForTheLastSixWeeks() {
        val g = Goal(Kind.CHECK, days = Days.ALL, startDay = LocalDate.of(2026, 10, 1))
        val logs = (0L..20L).associate { today.minusDays(it) to listOf(Log(if (it % 2 == 0L) LogType.DONE else LogType.MISSED, today.minusDays(it))) }
        val weeks = WeekStats.lastWeeks(listOf(g to logs), today, LocalDate.MIN)
        assertEquals(6, weeks.size)
        assertEquals(Goals.weekStart(today), weeks.last().first)
        // This week (Mon–Wed): Mon done? Mon is 2 days ago (done), Tue 1 day ago (missed), Wed today (done).
        assertEquals(Goals.Rate(2, 3), weeks.last().second)
    }

    private fun tw(name: String, done: Int, counted: Int, lastDone: Int = 0, lastCounted: Int = 0, kind: Kind = Kind.CHECK, min: Boolean = false, timed: Boolean = false) =
        TargetWeek(name, Goals.Rate(done, counted), Goals.Rate(lastDone, lastCounted), kind, min, timed)

    @Test
    fun sundayReviewNamesWhatWorkedAndWhatSlipped() {
        val r = Reviewer.review(
            ReviewInput(
                weekStart = LocalDate.of(2026, 11, 2),
                targets = listOf(tw("Wake up", 5, 5), tw("Run", 1, 5, kind = Kind.AMOUNT), tw("Read", 4, 7, 1, 7)),
                perfectDays = 2,
                courses = listOf(CourseWeek("Programming", 300, 200), CourseWeek("Maths", 30, 240)),
                lessonsAttended = 6, lessonsMissed = 1,
                deadlinesNextWeek = emptyList(), redFlags = listOf("LW2 in Programming: feedback pending"),
            ),
        )
        assertEquals(listOf("Wake up: 5 of 5 days", "Read went up from 14% to 57%", "2 perfect days", "5 h of study for Programming", "0.5 h of study for Maths"), r.worked)
        assertEquals(listOf("Run: 1 of 5 days", "1 lesson missed", "Study for Maths fell from 4 h to 0.5 h", "Flagged: LW2 in Programming: feedback pending"), r.slipped)
        assertEquals("Give Run a minimum version, so a busy day still counts as partly done.", r.suggestion)
    }

    @Test
    fun aDeadlineNextWeekComesFirst() {
        val r = Reviewer.review(
            ReviewInput(
                LocalDate.of(2026, 11, 2), listOf(tw("Run", 1, 5, kind = Kind.AMOUNT)), 0, emptyList(), 0, 0,
                listOf(DeadlineSoon("As3", "Programming", LocalDate.of(2026, 11, 12), started = false), DeadlineSoon("As2", "Maths", LocalDate.of(2026, 11, 10), started = false)),
                emptyList(),
            ),
        )
        assertEquals("Start As2 (Maths) early in the week: it's due Tuesday.", r.suggestion)
    }

    @Test
    fun aQuietWeek() {
        val r = Reviewer.review(ReviewInput(LocalDate.of(2026, 11, 2), emptyList(), 0, emptyList(), 0, 0, emptyList(), emptyList()))
        assertEquals("Mark this week's days, so next Sunday's review has something to go on.", r.suggestion)
        assertEquals(listOf("Nothing slipped."), r.slipped)
        val good = Reviewer.review(ReviewInput(LocalDate.of(2026, 11, 2), listOf(tw("Wake up", 6, 7)), 1, emptyList(), 3, 0, emptyList(), emptyList()))
        assertEquals("Keep the same plan: it worked this week.", good.suggestion)
        val timed = Reviewer.review(ReviewInput(LocalDate.of(2026, 11, 2), listOf(tw("Wake up", 1, 5, timed = true)), 0, emptyList(), 0, 0, emptyList(), emptyList()))
        assertEquals("Move Wake up 30 minutes later for next week and see if it sticks.", timed.suggestion)
    }
}
