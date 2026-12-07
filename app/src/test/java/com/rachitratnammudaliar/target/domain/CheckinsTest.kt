package com.rachitratnammudaliar.target.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class CheckinsTest {
    private val today = LocalDate.of(2026, 12, 4)
    private fun yes(day: Long, goal: Long = 1) = Checkin(goal, today.toEpochDay() - day, true)

    @Test fun roundTrips() {
        val list = listOf(Checkin(1, 100, true, "Gym | leg day"), Checkin(2, 101, false))
        val back = Checkins.decode(Checkins.encode(list))
        assertEquals(2, back.size)
        assertEquals(true, back[0].did)
        assertEquals("Gym   leg day", back[0].note)
    }

    @Test fun anAnswerReplacesTheOldOneForThatDay() {
        val first = listOf(Checkin(1, 5, false))
        val next = Checkins.answer(first, Checkin(1, 5, true, "did it"))
        assertEquals(1, next.size)
        assertEquals(true, next[0].did)
    }

    @Test fun streakCountsDaysInARow() = assertEquals(3, Checkins.streak(listOf(yes(0), yes(1), yes(2), yes(4)), 1, today))

    @Test fun streakSurvivesAnUnansweredToday() = assertEquals(2, Checkins.streak(listOf(yes(1), yes(2)), 1, today))

    @Test fun aMissedDayBreaksTheStreak() = assertEquals(0, Checkins.streak(listOf(yes(3)), 1, today))

    @Test fun otherGoalsDoNotCount() = assertEquals(0, Checkins.streak(listOf(yes(0, goal = 2)), 1, today))

    @Test fun countdown() {
        assertNull(Checkins.countdownText(null))
        assertEquals("128 days left", Checkins.countdownText(Checkins.daysLeft(today.plusDays(128), today)))
        assertEquals("1 day left", Checkins.countdownText(1))
        assertEquals("Last day", Checkins.countdownText(0))
        assertEquals("Date passed", Checkins.countdownText(-2))
    }

    @Test fun gradesAndWakeUpTargetsAreNotAskedAbout() {
        assertEquals(false, Checkins.asks(GoalType.SEMESTER_AVERAGE, null))
        assertEquals(false, Checkins.asks(GoalType.ALL_COURSES_FLOOR, null))
        assertEquals(false, Checkins.asks(GoalType.COURSE_GRADE, null))
        // "Wake up 90% on time" is measured by the wake-up target itself.
        assertEquals(false, Checkins.asks(GoalType.TARGET_HIT_RATE, "BY_TIME"))
        // A physique goal measured by a gym target still gets the daily question.
        assertEquals(true, Checkins.asks(GoalType.TARGET_HIT_RATE, "DONE_ONLY"))
        assertEquals(true, Checkins.asks(GoalType.STUDY_HOURS_WEEK, null))
    }
}
