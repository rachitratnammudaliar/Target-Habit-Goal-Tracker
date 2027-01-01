package com.rachitratnammudaliar.target.domain

import java.time.LocalDate

/** The answer to "Did you do something today for this goal?": yes or no, with a small note. */
data class Checkin(val goalId: Long, val day: Long, val did: Boolean, val note: String = "")

/** Daily check-ins for long-term goals, kept as text in the settings: one line per answer. */
object Checkins {
    fun encode(list: List<Checkin>): String =
        list.joinToString("\n") { "${it.goalId}|${it.day}|${if (it.did) 1 else 0}|${it.note.replace('|', ' ').replace('\n', ' ')}" }

    fun decode(text: String): List<Checkin> = text.lines().mapNotNull { line ->
        val p = line.split('|')
        val goal = p.getOrNull(0)?.toLongOrNull() ?: return@mapNotNull null
        val day = p.getOrNull(1)?.toLongOrNull() ?: return@mapNotNull null
        Checkin(goal, day, p.getOrNull(2) == "1", p.getOrNull(3).orEmpty())
    }

    /**
     * Whether "Did you do something today?" makes sense for a goal. Grades and tracked targets already
     * measure themselves, so they are not asked about (a wake-up time target is ticked when you wake up).
     */
    fun asks(type: GoalType?, targetKind: String?): Boolean = when (type) {
        GoalType.STUDY_YEAR, GoalType.SEMESTER_AVERAGE, GoalType.ALL_COURSES_FLOOR, GoalType.COURSE_GRADE -> false
        GoalType.TARGET_HIT_RATE, GoalType.TARGET_TODAY -> targetKind != "BY_TIME"
        else -> true
    }

    /** One answer per goal and day: a new answer replaces the old one. */
    fun answer(list: List<Checkin>, c: Checkin): List<Checkin> = list.filterNot { it.goalId == c.goalId && it.day == c.day } + c

    fun on(list: List<Checkin>, goalId: Long, day: LocalDate): Checkin? = list.firstOrNull { it.goalId == goalId && it.day == day.toEpochDay() }

    /** Days in a row with a yes, ending today, or yesterday while today is still unanswered. */
    fun streak(list: List<Checkin>, goalId: Long, today: LocalDate): Int {
        val yes = list.filter { it.goalId == goalId && it.did }.map { it.day }.toSet()
        var day = today.toEpochDay()
        if (day !in yes) day--
        var n = 0
        while (day in yes) { n++; day-- }
        return n
    }

    fun yesCount(list: List<Checkin>, goalId: Long): Int = list.count { it.goalId == goalId && it.did }

    /** Days left until [end]; null with no end date. Zero on the day, negative after it. */
    fun daysLeft(end: LocalDate?, today: LocalDate): Long? = end?.let { it.toEpochDay() - today.toEpochDay() }

    fun countdownText(daysLeft: Long?): String? = when {
        daysLeft == null -> null
        daysLeft > 1 -> "$daysLeft days left"
        daysLeft == 1L -> "1 day left"
        daysLeft == 0L -> "Last day"
        else -> "Date passed"
    }

    /** A short, kind line for a long-term goal. After a missed day it welcomes you back instead of scolding. */
    fun motivation(fraction: Float, streak: Int, met: Boolean, daysLeft: Long?, answeredYesToday: Boolean?): String = when {
        met -> "You did it. Look how far you came."
        answeredYesToday == true && streak >= 7 -> "$streak days in a row. This is how it is built."
        answeredYesToday == true -> "Today counted. One more step."
        streak >= 3 -> "$streak days in a row. Keep it going today."
        daysLeft != null && daysLeft in 0..7 -> "Final stretch. Every day matters now."
        fraction >= 0.75f -> "Almost there. Finish strong."
        fraction >= 0.4f -> "Over the middle. Keep going."
        else -> "Small steps count. Start today."
    }
}
