package com.rachitratnammudaliar.target.domain

import kotlin.math.abs

/**
 * Grade maths for a course on the Lithuanian 10-point scale.
 *
 * A course has assessments, each with a weight in percent (As1 = 5, Exam = 40) and, once marked,
 * a score out of 10. Points already earned = sum(score * weight / total weight).
 * What is needed on the rest = (target - earned) / (remaining weight / total weight).
 *
 * Pure Kotlin on purpose: no Android classes, so it is fully unit tested.
 */

/** One assessment as the grade maths sees it. [score] is null until it is marked. */
data class GradeItem(
    val weight: Double,
    val score: Double? = null,
    /** A mark the teacher may still change. The average then says it is provisional. */
    val provisional: Boolean = false,
    val isExam: Boolean = false,
)

data class GradeSummary(
    /** Sum of all weights. A well-formed course adds up to 100. */
    val totalWeight: Double,
    /** Weight of the assessments that are marked. */
    val gradedWeight: Double,
    /** Points banked so far on the 10 scale, for example 0.5 after 10/10 on a 5% item. */
    val earned: Double,
    /** Average of the marked work only, null when nothing is marked yet. */
    val currentAverage: Double?,
    /** The best final grade still possible: every remaining item scores 10. */
    val bestReachable: Double,
    /** The lowest final grade now: every remaining item scores 0. Equals [earned]. */
    val worstPossible: Double,
    val weightsValid: Boolean,
    val provisional: Boolean,
)

/** What the remaining work must average to reach a target grade. */
sealed class Needed {
    /** Already safe: the target is reached even with zeros on everything left. */
    object AlreadyAchieved : Needed()

    /** The remaining work must average [average] (0 to 10). */
    data class Reachable(val average: Double) : Needed()

    /** Out of reach: even 10 on everything left gives only [bestReachable]. */
    data class Impossible(val bestReachable: Double) : Needed()
}

/** The three numbers shown on the exam focus screen. */
data class ExamNeeds(val forTen: Needed, val forFloor: Needed, val forTarget: Needed)

object GradeEngine {
    const val MAX = 10.0
    private const val EPS = 1e-9
    private const val WEIGHT_TOTAL = 100.0

    fun totalWeight(items: List<GradeItem>): Double = items.sumOf { it.weight }

    /** True when the weights add up to 100 (within half a hundredth of a percent). */
    fun weightsValid(items: List<GradeItem>): Boolean =
        items.isNotEmpty() && items.all { it.weight > 0.0 } && abs(totalWeight(items) - WEIGHT_TOTAL) < 0.005

    fun summarize(items: List<GradeItem>): GradeSummary {
        val total = totalWeight(items)
        val graded = items.filter { it.score != null }
        val gradedWeight = graded.sumOf { it.weight }
        val share = if (total > EPS) 1.0 / total else 0.0
        val earned = graded.sumOf { (it.score ?: 0.0) * it.weight } * share
        val average = if (gradedWeight > EPS) graded.sumOf { (it.score ?: 0.0) * it.weight } / gradedWeight else null
        val remainingShare = (total - gradedWeight) * share
        return GradeSummary(
            totalWeight = total,
            gradedWeight = gradedWeight,
            earned = earned,
            currentAverage = average,
            bestReachable = earned + remainingShare * MAX,
            worstPossible = earned,
            weightsValid = weightsValid(items),
            provisional = graded.any { it.provisional },
        )
    }

    /** What the not-yet-marked work must average to finish on [target]. */
    fun needed(items: List<GradeItem>, target: Double): Needed {
        val s = summarize(items)
        val total = s.totalWeight
        if (total <= EPS) return Needed.Impossible(0.0)
        val remainingShare = (total - s.gradedWeight) / total
        if (s.earned >= target - EPS) return Needed.AlreadyAchieved
        if (remainingShare <= EPS) return Needed.Impossible(s.earned)
        val average = (target - s.earned) / remainingShare
        return if (average > MAX + EPS) Needed.Impossible(s.bestReachable) else Needed.Reachable(average.coerceIn(0.0, MAX))
    }

    /**
     * The exam focus screen opens when everything except the exam is marked and the exam is not.
     * Several exam items count as one block: all of them must be unmarked.
     */
    fun examFocus(items: List<GradeItem>): Boolean {
        val exams = items.filter { it.isExam }
        if (exams.isEmpty()) return false
        val others = items.filter { !it.isExam }
        return others.all { it.score != null } && exams.all { it.score == null }
    }

    fun examNeeds(items: List<GradeItem>, floor: Double, target: Double): ExamNeeds =
        ExamNeeds(needed(items, MAX), needed(items, floor), needed(items, target))

    /** Plain average of the courses that have a mark. Null when none do. No credit weighting. */
    fun semesterAverage(courseAverages: List<Double?>): Double? {
        val marked = courseAverages.filterNotNull()
        return if (marked.isEmpty()) null else marked.sum() / marked.size
    }

    /** A grade for display: one decimal, never "-0.0". */
    fun format(value: Double): String {
        val rounded = Math.round(value * 10.0) / 10.0
        return String.format(java.util.Locale.ROOT, "%.1f", if (rounded == 0.0) 0.0 else rounded)
    }
}
