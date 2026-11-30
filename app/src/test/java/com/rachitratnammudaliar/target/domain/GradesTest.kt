package com.rachitratnammudaliar.target.domain

import com.rachitratnammudaliar.target.domain.AssessmentStatus.DONE
import com.rachitratnammudaliar.target.domain.AssessmentStatus.GRADED
import com.rachitratnammudaliar.target.domain.AssessmentStatus.NOT_STARTED
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GradesTest {
    private fun graded(name: String, weight: String, score: String, provisional: Boolean = false, exam: Boolean = false) =
        GradeItem(name, Grades.parseWeight(weight)!!, GRADED, Grades.parseScore(score), provisional, exam)

    private fun open(name: String, weight: String, exam: Boolean = false, status: AssessmentStatus = NOT_STARTED) =
        GradeItem(name, Grades.parseWeight(weight)!!, status, null, false, exam)

    /** As1 9 × 5% + As2 8 × 10% + LW1 10 × 25% = 3.75 earned, 60% still to come. */
    private val course = listOf(
        graded("As1", "5", "9"),
        graded("As2", "10", "8"),
        graded("LW1", "25", "10"),
        open("Project", "20", status = DONE),
        open("Exam", "40", exam = true),
    )

    @Test
    fun earnedIsTheSumOfScoreTimesWeight() {
        val s = Grades.summary(course, target = 1000, floor = 800)
        assertEquals(Frac(375, 100), s.earned)
        assertEquals(4000, s.gradedWeight)
        assertEquals(6000, s.remainingWeight)
        assertEquals("3.75", Grades.show(s.earned))
        // Average on what's graded so far: 3.75 / 0.40 = 9.375.
        assertEquals(Frac(9375, 1000), s.average)
        assertEquals("9.38", Grades.show(s.average!!))
    }

    @Test
    fun neededAverageOnTheRemainingWeight() {
        val s = Grades.summary(course, target = 900, floor = 800)
        // (9 − 3.75) / 0.60 = 8.75 exactly.
        assertEquals(Need.Required(Frac(875, 100)), s.forTarget)
        // (8 − 3.75) / 0.60 = 7.0833…, shown rounded up so reaching it is always enough.
        val floor = s.forFloor as Need.Required
        assertEquals(Frac(85, 12), floor.score)
        assertEquals("7.09", Grades.showNeeded(floor.score))
    }

    @Test
    fun impossibleTargetShowsTheBestReachableGrade() {
        val s = Grades.summary(course, target = 1000, floor = 800)
        // (10 − 3.75) / 0.60 = 10.42 > 10, so 10 can't be reached; full marks on the rest gives 3.75 + 6 = 9.75.
        assertEquals(Need.Impossible(best = Frac(975, 100)), s.forTen)
        assertEquals(s.forTen, s.forTarget)
    }

    @Test
    fun exactlyTenNeededIsStillPossible() {
        val items = listOf(graded("As1", "50", "10"), open("Exam", "50", exam = true))
        assertEquals(Need.Required(Frac.of(10)), Grades.summary(items, 1000, 800).forTen)
    }

    @Test
    fun targetAlreadySecured() {
        val items = listOf(graded("As1", "90", "10"), open("Exam", "10", exam = true))
        // 9 earned already, so the floor of 8 is safe whatever the exam score.
        assertEquals(Need.Secured, Grades.summary(items, 1000, 800).forFloor)
        assertEquals(Need.Required(Frac.of(10)), Grades.summary(items, 1000, 800).forTen)
    }

    @Test
    fun finishedCourseHasAFinalGrade() {
        val items = listOf(graded("As1", "60", "9"), graded("Exam", "40", "7", exam = true))
        val s = Grades.summary(items, 1000, 800)
        assertEquals(Frac(82, 10), s.earned)
        assertEquals(Need.Final(Frac(82, 10), met = false), s.forTen)
        assertEquals(Need.Final(Frac(82, 10), met = true), s.forFloor)
        assertTrue(s.complete)
    }

    @Test
    fun noFloatingPointDrift() {
        // 7.1 × 30% is 2.13 exactly, and three thirds-ish weights still total 100.
        val items = listOf(graded("A", "33.33", "7.1"), graded("B", "33.33", "7.1"), graded("C", "33.34", "7.1"))
        val s = Grades.summary(items, 1000, 800)
        assertEquals(10000, s.totalWeight)
        assertEquals(Frac(71, 10), s.earned)
        assertEquals("7.10", Grades.show(s.earned))
    }

    @Test
    fun weightsMustTotal100() {
        val items = listOf(graded("As1", "50", "9"), open("Exam", "40", exam = true))
        val s = Grades.summary(items, 1000, 800)
        assertFalse(s.weightsOk)
        assertEquals(9000, s.totalWeight)
        assertNull(s.forTen)
        assertNull(s.forTarget)
        assertNull(s.forFloor)
    }

    @Test
    fun editingWeightsRecalculates() {
        val before = Grades.summary(course, 1000, 800)
        val edited = course.map { if (it.name == "Exam") it.copy(weight = 3000) else if (it.name == "Project") it.copy(weight = 3000) else it }
        val after = Grades.summary(edited, 1000, 800)
        assertEquals(before.earned, after.earned)
        assertEquals(10000, after.totalWeight)
        assertEquals(6000, after.remainingWeight)
        val moved = course.map { if (it.name == "Exam") it.copy(weight = 3000) else if (it.name == "LW1") it.copy(weight = 3500) else it }
        // LW1 now 35%: 0.45 + 0.8 + 3.5 = 4.75.
        assertEquals(Frac(475, 100), Grades.summary(moved, 1000, 800).earned)
    }

    @Test
    fun scaleWeightsTo100KeepsTheTotalExact() {
        assertEquals(listOf(3334, 3333, 3333), Grades.scaleTo100(listOf(1, 1, 1)))
        assertEquals(listOf(500, 1000, 2500, 2000, 4000), Grades.scaleTo100(listOf(500, 1000, 2500, 2000, 4000)))
        assertEquals(listOf(5000, 5000), Grades.scaleTo100(listOf(4000, 4000)))
        assertEquals(10000, Grades.scaleTo100(listOf(700, 1300, 2900)).sum())
        assertEquals(listOf(0, 0), Grades.scaleTo100(listOf(0, 0)))
    }

    @Test
    fun provisionalMarksLabelTheAverage() {
        val items = listOf(graded("As1", "60", "9", provisional = true), open("Exam", "40", exam = true))
        val s = Grades.summary(items, 1000, 800)
        assertTrue(s.provisional)
        assertFalse(Grades.summary(course, 1000, 800).provisional)
    }

    @Test
    fun ungradedOrDoneItemsDontCountAsGraded() {
        // Done but not graded yet, and a graded status with no score, both stay in the remaining weight.
        val items = listOf(open("As1", "30", status = DONE), GradeItem("As2", 3000, GRADED, null), open("Exam", "40", exam = true))
        val s = Grades.summary(items, 1000, 800)
        assertEquals(Frac.ZERO, s.earned)
        assertEquals(10000, s.remainingWeight)
        assertNull(s.average)
        assertEquals(Need.Required(Frac.of(8)), s.forFloor)
    }

    @Test
    fun examFocusWhenEveryNonExamItemIsGraded() {
        assertFalse(Grades.summary(course, 1000, 800).examFocus)
        val ready = listOf(graded("As1", "20", "9"), graded("LW1", "40", "8.5"), open("Exam", "40", exam = true))
        val s = Grades.summary(ready, 900, 800)
        assertTrue(s.examFocus)
        // Earned 1.8 + 3.4 = 5.2; the exam is the whole remaining 40%.
        assertEquals(Frac(52, 10), s.earned)
        assertEquals(Need.Impossible(Frac(92, 10)), s.forTen)
        assertEquals(Need.Required(Frac(95, 10)), s.forTarget) // (9 − 5.2) / 0.4
        assertEquals(Need.Required(Frac(7, 1)), s.forFloor) // (8 − 5.2) / 0.4
        // Once the exam is graded too, the course is done and focus mode ends.
        assertFalse(Grades.summary(ready.map { if (it.isExam) it.copy(status = GRADED, score = 700) else it }, 900, 800).examFocus)
    }

    @Test
    fun formulaShowsTheNumbers() {
        val text = Grades.formula(Grades.summary(course, 900, 800), 900)
        assertEquals("earned = 9 × 5% + 8 × 10% + 10 × 25% = 3.75\nneeded = (9 − 3.75) ÷ 0.60 = 8.75", text)
    }

    @Test
    fun semesterAverageIsAPlainAverage() {
        assertEquals(Frac(85, 10), Grades.semesterAverage(listOf(Frac.of(9), Frac.of(8))))
        assertEquals(Frac(26, 3), Grades.semesterAverage(listOf(Frac.of(9), Frac.of(8), Frac.of(9))))
        assertEquals("8.67", Grades.show(Frac(26, 3)))
        assertNull(Grades.semesterAverage(emptyList()))
    }

    @Test
    fun courseGradeForTheSemester() {
        // A finished course counts with its final grade, an unfinished one with its average so far.
        val done = Grades.summary(listOf(graded("As1", "60", "9"), graded("Exam", "40", "7", exam = true)), 1000, 800)
        assertEquals(Frac(82, 10), done.grade)
        assertEquals(Frac(9375, 1000), Grades.summary(course, 1000, 800).grade)
        assertNull(Grades.summary(listOf(open("Exam", "100", exam = true)), 1000, 800).grade)
    }

    @Test
    fun parsingScoresAndWeights() {
        assertEquals(750, Grades.parseScore("7.5"))
        assertEquals(750, Grades.parseScore("7,5"))
        assertEquals(1000, Grades.parseScore("10"))
        assertNull(Grades.parseScore("10.5"))
        assertNull(Grades.parseScore("7.555"))
        assertNull(Grades.parseScore("-1"))
        assertNull(Grades.parseScore("abc"))
        assertEquals(500, Grades.parseWeight("5"))
        assertEquals(750, Grades.parseWeight("7,5 %"))
        assertEquals(3333, Grades.parseWeight("33.33"))
        assertNull(Grades.parseWeight("101"))
        assertNull(Grades.parseWeight("33.333"))
        assertEquals("7.5", Grades.scoreText(750))
        assertEquals("10", Grades.scoreText(1000))
        assertEquals("33.33%", Grades.weightText(3333))
        assertEquals("5%", Grades.weightText(500))
    }

    @Test
    fun roundingDirections() {
        // Needed scores round up, so hitting the shown number is always enough; the best reachable rounds down.
        assertEquals("7.09", Grades.showNeeded(Frac(85, 12)))
        assertEquals("7.08", Grades.showBest(Frac(85, 12)))
        assertEquals("7.08", Grades.show(Frac(85, 12)))
        assertEquals("8.75", Grades.showNeeded(Frac(875, 100)))
    }
}
