package com.rachitratnammudaliar.target.widget

/** The words on widget tiles. Plain functions, so they can be tested without a phone. */
object WidgetText {
    /** Minutes after midnight as 07:05. Past 24:00 (after midnight) wraps, so 1470 is 00:30. */
    fun clock(minutes: Int): String = "%02d:%02d".format((minutes / 60) % 24, minutes % 60)

    /** 3.0 is "3", 2.5 stays "2.5". */
    fun number(v: Double): String =
        if (v == Math.rint(v) && kotlin.math.abs(v) < 1e9) v.toLong().toString() else "%.1f".format(v)

    /** "3 / 10 km", or "3 / 10" when there is no unit. */
    fun amount(got: Double, goal: Double, unit: String): String =
        listOf("${number(got)} / ${number(goal)}", unit).filter { it.isNotBlank() }.joinToString(" ")

    /** Minutes after midnight [minutesAgo] before [nowMinutes], and whether that is yesterday. */
    fun ago(nowMinutes: Int, minutesAgo: Int): Pair<Int, Boolean> {
        val m = nowMinutes - minutesAgo
        return if (m < 0) (m + 24 * 60) to true else m to false
    }
}
