package com.rachitratnammudaliar.target.domain

import java.time.LocalDate

// Pure logic for exam prep, vacation and push mode. No Android here, so it is tested on the JVM.

data class Exam(val name: String, val day: LocalDate)

/** Everything the three modes remember. */
data class Modes(
    val exams: List<Exam> = emptyList(),
    /** Exam prep: the Today screen leads with the exams and what to revise. */
    val examMode: Boolean = false,
    /** Vacation from this day to [vacationTo], both included. */
    val vacationFrom: LocalDate? = null,
    val vacationTo: LocalDate? = null,
    /** The daily plan for vacation days, one block each. */
    val vacationPlan: List<String> = Vacations.DEFAULT_PLAN,
    /** Which plan blocks are ticked, and the day they were ticked for (older days are forgotten). */
    val vacationDoneDay: LocalDate? = null,
    val vacationDone: Set<Int> = emptySet(),
    /** Push mode: must-do targets that nag until done. */
    val pushOn: Boolean = false,
    val pushMust: Set<Long> = emptySet(),
    /** The nagging starts at this time of day (minutes after midnight) and repeats every [pushEveryMinutes]. */
    val pushFromMinutes: Int = 17 * 60,
    val pushEveryMinutes: Int = 30,
) {
    fun onVacation(day: LocalDate): Boolean {
        val from = vacationFrom ?: return false
        val to = vacationTo ?: return false
        return !day.isBefore(from) && !day.isAfter(to)
    }

    /** A vacation is set and has not ended yet. */
    fun vacationPending(today: LocalDate): Boolean = vacationTo?.let { !it.isBefore(today) } ?: false

    /** Plan blocks ticked on [day]. */
    fun doneOn(day: LocalDate): Set<Int> = if (vacationDoneDay == day) vacationDone else emptySet()
}

object Exams {
    private fun clean(name: String) = name.replace('|', ' ').replace('\n', ' ').replace(Regex("\\s+"), " ").trim().take(60)

    fun encode(list: List<Exam>): String = list.sortedBy { it.day }.joinToString("\n") { "${it.day.toEpochDay()}|${clean(it.name)}" }

    fun decode(text: String): List<Exam> = text.lines().mapNotNull { line ->
        val at = line.indexOf('|')
        if (at <= 0) return@mapNotNull null
        val day = line.substring(0, at).toLongOrNull() ?: return@mapNotNull null
        val name = clean(line.substring(at + 1))
        if (name.isEmpty()) null else Exam(name, LocalDate.ofEpochDay(day))
    }.sortedBy { it.day }

    /** Exams still to come (today included), nearest first. */
    fun upcoming(list: List<Exam>, today: LocalDate): List<Exam> = list.filter { !it.day.isBefore(today) }.sortedBy { it.day }

    fun daysLeft(exam: Exam, today: LocalDate): Long = exam.day.toEpochDay() - today.toEpochDay()

    fun whenText(daysLeft: Long): String = when {
        daysLeft <= 0L -> "today"
        daysLeft == 1L -> "tomorrow"
        else -> "in $daysLeft days"
    }

    /** What to do with the days left, in plain words. */
    fun tip(daysLeft: Long): String = when {
        daysLeft <= 0L -> "Exam day. Eat, arrive early, read each question twice."
        daysLeft <= 2L -> "Light revision of your summary sheet, then sleep early."
        daysLeft <= 7L -> "Do a full practice paper against the clock, then fix the mistakes."
        daysLeft <= 14L -> "Practise questions on every topic. Mark the ones you get wrong."
        else -> "Cover the weak topics first, one at a time."
    }
}

object Vacations {
    val DEFAULT_PLAN = listOf(
        "Study or practise, 2 hours",
        "Gym or a long walk",
        "Build something or earn, 2 hours",
        "Lithuanian, 30 minutes",
        "Read, cook, rest",
    )

    fun encodePlan(plan: List<String>): String = plan.map { it.replace('\n', ' ').trim().take(80) }.filter { it.isNotEmpty() }.take(12).joinToString("\n")

    fun decodePlan(text: String): List<String> = text.lines().map { it.trim().take(80) }.filter { it.isNotEmpty() }.take(12)

    fun daysText(from: LocalDate, to: LocalDate): String = "${java.time.temporal.ChronoUnit.DAYS.between(from, to) + 1} days"
}

object PushRules {
    /** Whether a nag may show now: after the start time, outside quiet hours. */
    fun mayNag(nowMinutes: Int, m: Modes, n: NotifySettings): Boolean =
        m.pushOn && m.pushMust.isNotEmpty() && nowMinutes >= m.pushFromMinutes && !Planner.quiet(nowMinutes, n)

    /** The next nag after [nowMinutes] on [day]: every [Modes.pushEveryMinutes], never before the start time or in quiet hours. */
    fun next(day: LocalDate, nowMinutes: Int, m: Modes, n: NotifySettings): Pair<LocalDate, Int> {
        var d = day
        var t = maxOf(nowMinutes + m.pushEveryMinutes.coerceAtLeast(5), m.pushFromMinutes)
        var guard = 0
        while (guard++ < 300) {
            if (t >= 24 * 60) {
                d = d.plusDays(1)
                t = m.pushFromMinutes
            } else if (Planner.quiet(t, n)) {
                t += 15
            } else return d to t
        }
        return d.plusDays(1) to m.pushFromMinutes
    }

    /** The words of a nag; they get firmer as the day runs out. */
    fun message(nowMinutes: Int): String = when {
        nowMinutes < 20 * 60 -> "There is still time. Do it now, before the day takes over."
        nowMinutes < 22 * 60 -> "The day is nearly over. You decided this for yourself."
        else -> "Last chance today. Even ten minutes counts. Start now."
    }
}
