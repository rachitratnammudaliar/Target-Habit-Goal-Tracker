package com.rachitratnammudaliar.target.domain

import java.time.LocalDate

/** An inclusive run of days the Insights screen looks at. */
data class DayRange(val from: LocalDate, val to: LocalDate) {
    val days: List<LocalDate> get() = generateSequence(from) { it.plusDays(1) }.takeWhile { !it.isAfter(to) }.toList()
    val length: Int get() = (to.toEpochDay() - from.toEpochDay()).toInt() + 1
    /** The same number of days straight before this range. */
    fun previous(): DayRange = DayRange(from.minusDays(length.toLong()), from.minusDays(1))
}

/** The ranges behind the Today, Week and Custom chips. */
object InsightRanges {
    fun today(day: LocalDate) = DayRange(day, day)
    fun week(day: LocalDate) = DayRange(day.minusDays(6), day)
    fun custom(day: LocalDate, days: Int) = DayRange(day.minusDays((days.coerceAtLeast(1) - 1).toLong()), day)
}

/** An area's score is the share of its due targets that were done, out of 10. Nothing due means no score. */
object AreaScores {
    fun score(done: Int, due: Int): Double? = if (due <= 0) null else done.coerceIn(0, due) * 10.0 / due

    /** The life score: the plain average of the areas that had something due. */
    fun overall(scores: Collection<Double?>): Double? = scores.filterNotNull().let { if (it.isEmpty()) null else it.average() }

    /** "+0.4", "-1.0" or "0.0", for the change since the range before. */
    fun delta(now: Double?, before: Double?): String? {
        if (now == null || before == null) return null
        val d = Math.round((now - before) * 10) / 10.0
        return (if (d > 0) "+" else "") + "%.1f".format(java.util.Locale.US, d)
    }
}

/** Where the corners of the radar chart go. */
object RadarMath {
    /** Corner [index] of [count] around the centre, starting at the top and going clockwise. */
    fun corner(index: Int, count: Int, cx: Float, cy: Float, radius: Float): Pair<Float, Float> {
        val angle = -Math.PI / 2 + 2 * Math.PI * index / count
        return Pair((cx + radius * Math.cos(angle)).toFloat(), (cy + radius * Math.sin(angle)).toFloat())
    }

    /** How far out a score of 0 to 10 sits, given the radius of the outer ring. */
    fun radiusFor(score: Double?, outer: Float): Float = ((score ?: 0.0).coerceIn(0.0, 10.0) / 10.0 * outer).toFloat()
}
