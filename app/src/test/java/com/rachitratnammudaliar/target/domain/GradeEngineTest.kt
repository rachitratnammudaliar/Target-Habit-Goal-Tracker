package com.rachitratnammudaliar.target.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GradeEngineTest {
    /** The Algorithms and Data Structures table: As1-As5 5% each, LW1 10, As6 5, LW2 10, SW1 10, Exam 40. */
    private fun isa(vararg scores: Double?): List<GradeItem> {
        val weights = listOf(5.0, 5.0, 5.0, 5.0, 5.0, 10.0, 5.0, 10.0, 10.0, 40.0)
        return weights.mapIndexed { i, w ->
            GradeItem(weight = w, score = scores.getOrNull(i), isExam = i == weights.lastIndex)
        }
    }

    private fun assertNeeded(expected: Double, actual: Needed) {
        assertTrue("expected Reachable but was $actual", actual is Needed.Reachable)
        assertEquals(expected, (actual as Needed.Reachable).average, 1e-6)
    }

    @Test
    fun isaWeightsAddUpTo100() {
        val items = isa()
        assertEquals(100.0, GradeEngine.totalWeight(items), 1e-9)
        assertTrue(GradeEngine.weightsValid(items))
    }

    @Test
    fun weightsThatDoNotAddUpAreInvalid() {
        assertFalse(GradeEngine.weightsValid(listOf(GradeItem(60.0), GradeItem(30.0))))
        assertFalse(GradeEngine.weightsValid(emptyList()))
        assertFalse(GradeEngine.weightsValid(listOf(GradeItem(100.0), GradeItem(0.0))))
    }

    @Test
    fun nothingMarkedYet() {
        val s = GradeEngine.summarize(isa())
        assertEquals(0.0, s.earned, 1e-9)
        assertNull(s.currentAverage)
        assertEquals(10.0, s.bestReachable, 1e-9)
        assertEquals(0.0, s.worstPossible, 1e-9)
        assertFalse(s.provisional)
    }

    @Test
    fun oneFullMarkOnFivePercent() {
        val items = isa(10.0)
        val s = GradeEngine.summarize(items)
        assertEquals(0.5, s.earned, 1e-9)
        assertEquals(10.0, s.currentAverage!!, 1e-9)
        assertEquals(5.0, s.gradedWeight, 1e-9)
        assertEquals(10.0, s.bestReachable, 1e-9)
        // To finish on 10 the rest must still average exactly 10; for an 8 floor, about 7.9.
        assertNeeded(10.0, GradeEngine.needed(items, 10.0))
        assertNeeded(7.5 / 0.95, GradeEngine.needed(items, 8.0))
        assertEquals("7.9", GradeEngine.format(7.5 / 0.95))
    }

    @Test
    fun aDroppedMarkMakesTenImpossible() {
        // As1 10, As2 10, As3 8: earned = (10*5 + 10*5 + 8*5) / 100 = 1.4
        val items = isa(10.0, 10.0, 8.0)
        val s = GradeEngine.summarize(items)
        assertEquals(1.4, s.earned, 1e-9)
        assertEquals(140.0 / 15.0, s.currentAverage!!, 1e-9)
        assertEquals(9.9, s.bestReachable, 1e-9)
        val n = GradeEngine.needed(items, 10.0)
        assertTrue(n is Needed.Impossible)
        assertEquals(9.9, (n as Needed.Impossible).bestReachable, 1e-9)
        // An 8 is still comfortably possible.
        assertNeeded((8.0 - 1.4) / 0.85, GradeEngine.needed(items, 8.0))
    }

    @Test
    fun alreadyAchievedEvenWithZerosOnTheRest() {
        // Everything but the exam scores 10: earned 6.0 so a 5 is safe, a 6 is safe, a 7 is not.
        val items = isa(10.0, 10.0, 10.0, 10.0, 10.0, 10.0, 10.0, 10.0, 10.0)
        assertTrue(GradeEngine.needed(items, 5.0) is Needed.AlreadyAchieved)
        assertTrue(GradeEngine.needed(items, 6.0) is Needed.AlreadyAchieved)
        assertNeeded(2.5, GradeEngine.needed(items, 7.0))
    }

    @Test
    fun neededIsNeverNegativeOrAboveTen() {
        val items = isa(10.0)
        assertEquals(Needed.AlreadyAchieved, GradeEngine.needed(items, 0.2))
        val low = GradeEngine.needed(isa(0.0, 0.0, 0.0, 0.0, 0.0), 1.0)
        assertTrue(low is Needed.Reachable)
        assertTrue((low as Needed.Reachable).average in 0.0..10.0)
    }

    @Test
    fun finishedCourseIsAchievedOrImpossibleNeverReachable() {
        val all = isa(9.0, 9.0, 9.0, 9.0, 9.0, 9.0, 9.0, 9.0, 9.0, 9.0)
        val s = GradeEngine.summarize(all)
        assertEquals(9.0, s.earned, 1e-9)
        assertEquals(9.0, s.bestReachable, 1e-9)
        assertTrue(GradeEngine.needed(all, 9.0) is Needed.AlreadyAchieved)
        val miss = GradeEngine.needed(all, 10.0)
        assertTrue(miss is Needed.Impossible)
        assertEquals(9.0, (miss as Needed.Impossible).bestReachable, 1e-9)
    }

    @Test
    fun examFocusOpensOnlyWhenEverythingElseIsMarked() {
        assertFalse(GradeEngine.examFocus(isa()))
        assertFalse(GradeEngine.examFocus(isa(10.0, 10.0)))
        assertTrue(GradeEngine.examFocus(isa(10.0, 9.0, 9.0, 8.0, 9.0, 9.0, 9.0, 9.0, 9.0)))
        // The exam itself is marked: the course is finished, no focus screen.
        assertFalse(GradeEngine.examFocus(isa(10.0, 9.0, 9.0, 8.0, 9.0, 9.0, 9.0, 9.0, 9.0, 9.0)))
        // A course with no exam item has no exam focus.
        assertFalse(GradeEngine.examFocus(listOf(GradeItem(100.0, 10.0))))
    }

    @Test
    fun examNeedsForTenFloorAndTarget() {
        // Everything else 9: earned = 9 * 0.6 = 5.4, exam is 40% of the grade.
        val items = isa(9.0, 9.0, 9.0, 9.0, 9.0, 9.0, 9.0, 9.0, 9.0)
        val needs = GradeEngine.examNeeds(items, floor = 8.0, target = 9.0)
        // 4.6 / 0.4 = 11.5 is above 10, so a 10 is out of reach: the best possible is 5.4 + 4.0 = 9.4.
        assertTrue(needs.forTen is Needed.Impossible)
        assertEquals(9.4, (needs.forTen as Needed.Impossible).bestReachable, 1e-9)
        assertNeeded((8.0 - 5.4) / 0.4, needs.forFloor)
        assertNeeded((9.0 - 5.4) / 0.4, needs.forTarget)
    }

    @Test
    fun provisionalMarksAreFlagged() {
        val items = listOf(GradeItem(50.0, 8.0, provisional = true), GradeItem(50.0, null))
        val s = GradeEngine.summarize(items)
        assertTrue(s.provisional)
        assertEquals(4.0, s.earned, 1e-9)
    }

    @Test
    fun weightsNotAddingTo100AreNormalised() {
        // 60 + 30 = 90 in total. Scoring 10 on the 60 earns 6.0 / 0.9 of the way: 6.666...
        val items = listOf(GradeItem(60.0, 10.0), GradeItem(30.0, null))
        val s = GradeEngine.summarize(items)
        assertFalse(s.weightsValid)
        assertEquals(60.0 / 9.0, s.earned, 1e-9)
        assertEquals(10.0, s.bestReachable, 1e-9)
    }

    @Test
    fun semesterAverageIsPlain() {
        assertNull(GradeEngine.semesterAverage(emptyList()))
        assertNull(GradeEngine.semesterAverage(listOf(null, null)))
        assertEquals(9.0, GradeEngine.semesterAverage(listOf(10.0, 8.0, null))!!, 1e-9)
    }

    @Test
    fun formatShowsOneDecimalAndNeverNegativeZero() {
        assertEquals("9.9", GradeEngine.format(9.85 + 0.0001))
        assertEquals("10.0", GradeEngine.format(10.0))
        assertEquals("0.0", GradeEngine.format(-0.04))
        assertEquals("7.9", GradeEngine.format(7.894736))
    }
}
