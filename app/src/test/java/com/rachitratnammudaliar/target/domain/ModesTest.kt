package com.rachitratnammudaliar.target.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class ModesTest {
    private val today = LocalDate.of(2026, 12, 9)

    @Test fun examsSurviveSavingAndAreSortedByDay() {
        val list = listOf(Exam("Mathematics", LocalDate.of(2027, 1, 31)), Exam("Java | final", LocalDate.of(2027, 1, 12)))
        val back = Exams.decode(Exams.encode(list))
        assertEquals(listOf("Java final", "Mathematics"), back.map { it.name })
        assertEquals(LocalDate.of(2027, 1, 12), back.first().day)
        assertEquals(0, Exams.decode("nonsense\n|x\n12|").size)
    }

    @Test fun onlyExamsToComeAreShownNearestFirst() {
        val list = listOf(Exam("Past", today.minusDays(1)), Exam("Later", today.plusDays(20)), Exam("Soon", today.plusDays(3)), Exam("Today", today))
        assertEquals(listOf("Today", "Soon", "Later"), Exams.upcoming(list, today).map { it.name })
        assertEquals(3L, Exams.daysLeft(list[2], today))
        assertEquals("today", Exams.whenText(0))
        assertEquals("tomorrow", Exams.whenText(1))
        assertEquals("in 5 days", Exams.whenText(5))
    }

    @Test fun theTipChangesAsTheExamGetsCloser() {
        assertEquals(5, listOf(30L, 10L, 5L, 2L, 0L).map { Exams.tip(it) }.toSet().size)
    }

    @Test fun vacationCoversItsDaysOnly() {
        val m = Modes(vacationFrom = today, vacationTo = today.plusDays(9))
        assertFalse(m.onVacation(today.minusDays(1)))
        assertTrue(m.onVacation(today))
        assertTrue(m.onVacation(today.plusDays(9)))
        assertFalse(m.onVacation(today.plusDays(10)))
        assertTrue(m.vacationPending(today.plusDays(9)))
        assertFalse(m.vacationPending(today.plusDays(10)))
        assertFalse(Modes().onVacation(today))
    }

    @Test fun planBlocksAreTickedForOneDayOnly() {
        val m = Modes(vacationDoneDay = today, vacationDone = setOf(0, 2))
        assertEquals(setOf(0, 2), m.doneOn(today))
        assertEquals(emptySet<Int>(), m.doneOn(today.plusDays(1)))
        assertEquals(listOf("Study", "Gym"), Vacations.decodePlan(Vacations.encodePlan(listOf(" Study ", "", "Gym"))))
    }

    @Test fun nagsStartLateStayOutOfQuietHoursAndRollToTomorrow() {
        val m = Modes(pushOn = true, pushMust = setOf(1L), pushFromMinutes = 17 * 60, pushEveryMinutes = 30)
        val n = NotifySettings(quietStart = 22 * 60 + 30)
        assertEquals(today to 17 * 60, PushRules.next(today, 16 * 60, m, n))
        assertEquals(today to 18 * 60 + 30, PushRules.next(today, 18 * 60, m, n))
        assertEquals(today to 22 * 60 + 20, PushRules.next(today, 21 * 60 + 50, m, n))
        assertEquals(today.plusDays(1) to 17 * 60, PushRules.next(today, 22 * 60 + 20, m, n))
        assertTrue(PushRules.mayNag(18 * 60, m, n))
        assertFalse(PushRules.mayNag(16 * 60, m, n))
        assertFalse(PushRules.mayNag(23 * 60, m, n))
        assertFalse(PushRules.mayNag(18 * 60, m.copy(pushMust = emptySet()), n))
        assertFalse(PushRules.mayNag(18 * 60, m.copy(pushOn = false), n))
    }

    @Test fun theWordsGetFirmer() {
        assertEquals(3, listOf(16 * 60, 21 * 60, 23 * 60).map { PushRules.message(it) }.toSet().size)
    }
}
