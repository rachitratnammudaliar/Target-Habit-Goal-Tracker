package com.rachitratnammudaliar.target.domain

import java.math.BigDecimal
import java.math.BigInteger
import java.math.RoundingMode

/**
 * An exact fraction, so grade maths never rounds until a number is shown.
 * Always stored in lowest terms with a positive denominator.
 */
class Frac private constructor(val num: Long, val den: Long) : Comparable<Frac> {
    operator fun plus(o: Frac) = reduced(num * o.den + o.num * den, den * o.den)
    operator fun minus(o: Frac) = reduced(num * o.den - o.num * den, den * o.den)
    operator fun times(o: Frac) = reduced(num * o.num, den * o.den)
    operator fun div(o: Frac): Frac {
        require(o.num != 0L) { "Division by zero" }
        return reduced(num * o.den, den * o.num)
    }
    override fun compareTo(other: Frac): Int = (num.toBigInteger() * other.den.toBigInteger()).compareTo(other.num.toBigInteger() * den.toBigInteger())
    fun signum(): Int = java.lang.Long.signum(num)
    fun toBigDecimal(scale: Int, mode: RoundingMode): BigDecimal = BigDecimal(num).divide(BigDecimal(den), scale, mode)

    override fun equals(other: Any?) = other is Frac && other.num == num && other.den == den
    override fun hashCode() = 31 * num.hashCode() + den.hashCode()
    override fun toString() = if (den == 1L) "$num" else "$num/$den"

    companion object {
        operator fun invoke(num: Long, den: Long): Frac = reduced(num, den)

        private fun reduced(num: Long, den: Long): Frac {
            require(den != 0L) { "Zero denominator" }
            val g = BigInteger.valueOf(num).gcd(BigInteger.valueOf(den)).toLong().coerceAtLeast(1)
            val sign = if (den < 0) -1 else 1
            return Frac(sign * num / g, sign * den / g)
        }
        operator fun invoke(num: Int, den: Int): Frac = invoke(num.toLong(), den.toLong())
        fun of(n: Long): Frac = reduced(n, 1L)
        fun of(n: Int): Frac = of(n.toLong())
        val ZERO = of(0)
    }
}

/** Where an assessment is: not started, done (handed in) but not graded, or graded. Stored by [name]. */
enum class AssessmentStatus(val label: String) {
    NOT_STARTED("Not started"),
    DONE("Done"),
    GRADED("Graded");

    companion object {
        fun fromName(name: String): AssessmentStatus = entries.firstOrNull { it.name == name } ?: NOT_STARTED
    }
}

/**
 * One row of a course's grading table, in exact integer units:
 * [weight] in basis points (5% = 500, 100% = 10 000) and [score] in hundredths of a point (7.5 = 750, 10 = 1000).
 */
data class GradeItem(
    val name: String,
    val weight: Int,
    val status: AssessmentStatus,
    val score: Int?,
    val provisional: Boolean = false,
    val isExam: Boolean = false,
) {
    val graded: Boolean get() = status == AssessmentStatus.GRADED && score != null
}

/** What it takes to reach a grade. */
sealed interface Need {
    /** Reached already, whatever the remaining scores are. */
    data object Secured : Need
    /** An average of [score] (out of 10) is needed on the remaining weight. */
    data class Required(val score: Frac) : Need
    /** Out of reach even with 10 on everything left; [best] is the highest grade still possible. */
    data class Impossible(val best: Frac) : Need
    /** Nothing left to grade: the course grade is [grade]. */
    data class Final(val grade: Frac, val met: Boolean) : Need
}

data class CourseSummary(
    val items: List<GradeItem>,
    val totalWeight: Int,
    val gradedWeight: Int,
    val remainingWeight: Int,
    /** Points out of 10 already earned: sum of score × weight / 100. */
    val earned: Frac,
    /** Average on the graded part only; null if nothing is graded. */
    val average: Frac?,
    /** Some mark in [earned] is provisional. */
    val provisional: Boolean,
    /** Every row is graded. */
    val complete: Boolean,
    /** The highest grade still possible: earned + 10 × remaining. */
    val best: Frac,
    /** Everything but the exam is graded: time to focus on the exam. */
    val examFocus: Boolean,
    /** Weights total exactly 100%; when not, no "needed" numbers are given. */
    val weightsOk: Boolean,
    val forTen: Need?,
    val forTarget: Need?,
    val forFloor: Need?,
) {
    /** The course's grade for the semester average: the final grade, or the average so far. */
    val grade: Frac? get() = if (complete) earned else average
}

/**
 * The grade engine. 10-point scale, exact maths:
 * earned = Σ score × weight / 100; needed = (target − earned) / (remaining weight / 100).
 */
object Grades {
    const val TEN = 1000
    const val FULL = 10000
    const val DEFAULT_TARGET = 1000
    const val DEFAULT_FLOOR = 800

    private val TEN_FRAC = Frac.of(10)

    /** Points out of 10 from the graded rows. score (1/100) × weight (1/10 000 of the total) → 1/1 000 000. */
    fun earned(items: List<GradeItem>): Frac =
        Frac(items.filter { it.graded }.sumOf { it.score!!.toLong() * it.weight }, 1_000_000L)

    /** What it takes to finish with [target] (hundredths of a point). */
    fun need(items: List<GradeItem>, target: Int): Need {
        val earned = earned(items)
        val remaining = items.filterNot { it.graded }.sumOf { it.weight }
        val goal = Frac(target.toLong(), 100L)
        if (remaining == 0) return Need.Final(earned, earned >= goal)
        val needed = (goal - earned) / Frac(remaining.toLong(), FULL.toLong())
        return when {
            needed.signum() <= 0 -> Need.Secured
            needed > TEN_FRAC -> Need.Impossible(best(earned, remaining))
            else -> Need.Required(needed)
        }
    }

    private fun best(earned: Frac, remaining: Int) = earned + TEN_FRAC * Frac(remaining.toLong(), FULL.toLong())

    fun summary(items: List<GradeItem>, target: Int = DEFAULT_TARGET, floor: Int = DEFAULT_FLOOR): CourseSummary {
        val total = items.sumOf { it.weight }
        val graded = items.filter { it.graded }
        val gradedWeight = graded.sumOf { it.weight }
        val remaining = total - gradedWeight
        val earned = earned(items)
        val ok = total == FULL
        return CourseSummary(
            items = items,
            totalWeight = total,
            gradedWeight = gradedWeight,
            remainingWeight = remaining,
            earned = earned,
            average = if (gradedWeight > 0) earned / Frac(gradedWeight.toLong(), FULL.toLong()) else null,
            provisional = graded.any { it.provisional },
            complete = items.isNotEmpty() && graded.size == items.size,
            best = best(earned, remaining),
            examFocus = ok && items.any { it.isExam && !it.graded } && items.filterNot { it.isExam }.all { it.graded },
            weightsOk = ok,
            forTen = if (ok) need(items, TEN) else null,
            forTarget = if (ok) need(items, target) else null,
            forFloor = if (ok) need(items, floor) else null,
        )
    }

    /** A plain average of course grades, no credits. Null with no courses. */
    fun semesterAverage(grades: List<Frac>): Frac? =
        if (grades.isEmpty()) null else grades.fold(Frac.ZERO) { a, b -> a + b } / Frac.of(grades.size)

    /**
     * Scales weights so they total exactly 100%, keeping their proportions (largest remainder,
     * ties to the earlier row). All zeros stay zeros.
     */
    fun scaleTo100(weights: List<Int>): List<Int> {
        val sum = weights.sumOf { it.toLong() }
        if (sum == 0L) return weights.map { 0 }
        val exact = weights.map { it.toLong() * FULL }
        val floors = exact.map { (it / sum).toInt() }.toMutableList()
        var left = FULL - floors.sum()
        exact.mapIndexed { i, e -> i to e % sum }.sortedWith(compareByDescending<Pair<Int, Long>> { it.second }.thenBy { it.first })
            .forEach { (i, _) -> if (left > 0) { floors[i]++; left-- } }
        return floors
    }

    // Showing numbers. Averages round half up; a needed score rounds up, so reaching the shown number is
    // always enough; the best reachable grade rounds down, so it's never promised higher than it is.
    fun show(f: Frac): String = f.toBigDecimal(2, RoundingMode.HALF_UP).toPlainString()
    fun showNeeded(f: Frac): String = f.toBigDecimal(2, RoundingMode.CEILING).toPlainString()
    fun showBest(f: Frac): String = f.toBigDecimal(2, RoundingMode.FLOOR).toPlainString()

    /** "7.5" → 750. Null unless 0–10 with at most two decimals. */
    fun parseScore(text: String): Int? = parseHundredths(text)?.takeIf { it in 0..TEN }

    /** "7,5 %" → 750 basis points. Null unless 0–100 with at most two decimals. */
    fun parseWeight(text: String): Int? = parseHundredths(text.replace("%", ""))?.takeIf { it in 0..FULL }

    private fun parseHundredths(text: String): Int? {
        val clean = text.trim().replace(',', '.').replace(" ", "")
        if (!Regex("""\d+(\.\d{1,2})?""").matches(clean)) return null
        return runCatching { BigDecimal(clean).movePointRight(2).intValueExact() }.getOrNull()
    }

    fun scoreText(score: Int): String = BigDecimal(score).movePointLeft(2).stripTrailingZeros().toPlainString()
    fun weightText(weight: Int): String = scoreText(weight) + "%"

    /** 6000 basis points → "0.60", the remaining weight as a share of the whole. */
    private fun share(weight: Int): String =
        BigDecimal(weight).movePointLeft(4).stripTrailingZeros().let { if (it.scale() < 2) it.setScale(2) else it }.toPlainString()

    /** The working for [target], with the real numbers, so the result can be checked by hand. */
    fun formula(s: CourseSummary, target: Int): String {
        val graded = s.items.filter { it.graded }
        val terms = if (graded.isEmpty()) "0" else graded.joinToString(" + ") { "${scoreText(it.score!!)} × ${weightText(it.weight)}" }
        val earned = "earned = $terms = ${show(s.earned)}"
        if (!s.weightsOk) return "$earned\nweights total ${weightText(s.totalWeight)}, not 100%"
        val goal = scoreText(target)
        val working = "($goal − ${show(s.earned)}) ÷ ${share(s.remainingWeight)}"
        return earned + "\n" + when (val n = need(s.items, target)) {
            is Need.Required -> "needed = $working = ${showNeeded(n.score)}"
            is Need.Secured -> "needed = $working ≤ 0, so $goal is already reached"
            is Need.Impossible -> "needed = $working, more than 10\nbest = ${show(s.earned)} + 10 × ${share(s.remainingWeight)} = ${showBest(n.best)}"
            is Need.Final -> "final grade = ${show(n.grade)}"
        }
    }
}
