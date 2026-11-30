package com.rachitratnammudaliar.target.domain

import java.time.LocalDate

/**
 * How a target stands on one day in 2.0. Five statuses, plus [OFF] for days it isn't scheduled,
 * which are neutral everywhere.
 */
enum class Status(val label: String) {
    PENDING("To do"),
    DONE("Done"),
    PARTLY("Partly done"),
    MISSED("Missed"),
    /** Skipped on purpose, or paused: never breaks a streak. */
    SKIPPED("Skipped"),
    /** Not one of the target's days. */
    OFF("Not scheduled"),
}

/** A day of a target: its [status], with the amount and time behind it when there is one. */
data class DayState(
    val status: Status,
    /** AMOUNT, or a number given with Partly done. */
    val amount: Double? = null,
    /** BY_TIME: the time logged, minutes after midnight (past 24:00 after midnight). */
    val time: Int? = null,
    /** BY_TIME: logged after that day's target time. Still Done; shown as "late". */
    val late: Boolean = false,
    /** Marked by hand (Done, Partly, Missed, Skip), rather than worked out from a time or an amount. */
    val manual: Boolean = false,
)

object DayRules {
    private const val EPS = 1e-9

    /**
     * The state of [goal] on [day]. A hand mark wins over a time or an amount: Skip (or a pause), then
     * Missed, then Partly, then Done. Nothing is ever marked Missed automatically, except days before
     * [autoMissBefore], the day 2.0 started being used: those keep their 1.x meaning, where a day left
     * empty was missed.
     */
    fun state(goal: Goal, logs: List<Log>, day: LocalDate, today: LocalDate, autoMissBefore: LocalDate = LocalDate.MIN): DayState {
        if (day.isBefore(goal.startDay)) return DayState(Status.OFF)
        val scheduled = goal.weekly || Days.has(goal.days, day.dayOfWeek)
        if (!scheduled) return DayState(Status.OFF)
        val amount = if (goal.kind == Kind.AMOUNT) Goals.amount(logs) else null
        val time = if (goal.kind == Kind.BY_TIME) Goals.time(logs) else null
        if (logs.any { it.type == LogType.SKIP } || Goals.isPaused(goal, day)) return DayState(Status.SKIPPED, amount, time, manual = true)
        if (logs.any { it.type == LogType.MISSED }) return DayState(Status.MISSED, amount, time, manual = true)
        logs.lastOrNull { it.type == LogType.PARTLY }?.let { p ->
            return DayState(Status.PARTLY, if (p.value > 0) p.value else amount, time, manual = true)
        }
        if (logs.any { it.type == LogType.DONE }) return DayState(Status.DONE, amount, time, manual = true)

        val over = day.isBefore(today)
        when (goal.kind) {
            Kind.CHECK -> {}
            Kind.BY_TIME -> if (time != null) return DayState(Status.DONE, null, time, late = time > Goals.targetTime(goal, logs, day))
            Kind.AMOUNT -> {
                val got = amount ?: 0.0
                if (goal.weekly) {
                    // Hidden 1.x weekly targets: a day with something done counts; empty days are neutral.
                    if (got > 0) return DayState(Status.DONE, got)
                } else {
                    if (goal.goalValue > 0 && got >= goal.goalValue - EPS) return DayState(Status.DONE, got)
                    if (goal.minValue > 0 && got >= goal.minValue - EPS) return DayState(Status.PARTLY, got)
                    if (over && got > 0) return DayState(Status.PARTLY, got)
                }
            }
        }
        // Hidden 1.x "times a week" targets: a day not done is neutral, never to mark.
        if (goal.weekly) return DayState(Status.OFF, amount)
        if (over && day.isBefore(autoMissBefore)) return DayState(Status.MISSED, amount, time)
        return DayState(Status.PENDING, amount, time)
    }

    /**
     * Days in a row done, counting back from today. Skipped, not scheduled, partly done and
     * not-yet-marked days neither add nor break; only a Missed day breaks it.
     */
    fun currentStreak(goal: Goal, logsByDay: Map<LocalDate, List<Log>>, today: LocalDate, autoMissBefore: LocalDate = LocalDate.MIN): Int {
        var streak = 0
        var day = today
        val stop = maxOf(goal.startDay, today.minusDays(3660))
        while (!day.isBefore(stop)) {
            when (state(goal, logsByDay[day].orEmpty(), day, today, autoMissBefore).status) {
                Status.DONE -> streak++
                Status.MISSED -> return streak
                else -> {}
            }
            day = day.minusDays(1)
        }
        return streak
    }

    fun bestStreak(goal: Goal, logsByDay: Map<LocalDate, List<Log>>, today: LocalDate, autoMissBefore: LocalDate = LocalDate.MIN): Int {
        var day = maxOf(goal.startDay, logsByDay.keys.minOrNull() ?: today, today.minusDays(3660))
        var best = 0
        var run = 0
        while (!day.isAfter(today)) {
            when (state(goal, logsByDay[day].orEmpty(), day, today, autoMissBefore).status) {
                Status.DONE -> { run++; best = maxOf(best, run) }
                Status.MISSED -> run = 0
                else -> {}
            }
            day = day.plusDays(1)
        }
        return best
    }

    /** Done out of the days that were done, partly done or missed, from [from] to [to]. */
    fun hitRate(goal: Goal, logsByDay: Map<LocalDate, List<Log>>, from: LocalDate, to: LocalDate, today: LocalDate, autoMissBefore: LocalDate = LocalDate.MIN): Goals.Rate {
        var done = 0
        var counted = 0
        var day = maxOf(from, goal.startDay)
        while (!day.isAfter(minOf(to, today))) {
            when (state(goal, logsByDay[day].orEmpty(), day, today, autoMissBefore).status) {
                Status.DONE -> { done++; counted++ }
                Status.PARTLY, Status.MISSED -> counted++
                else -> {}
            }
            day = day.plusDays(1)
        }
        return Goals.Rate(done, counted)
    }

    /** One day across targets: done out of those due (skipped and not scheduled left out). */
    data class DayScore(val day: LocalDate, val done: Int, val due: Int) {
        val fraction: Float get() = if (due == 0) 0f else done.toFloat() / due
        /** Every target due that day is done. */
        val perfect: Boolean get() = due > 0 && done == due
    }

    fun dayScore(goals: List<Pair<Goal, Map<LocalDate, List<Log>>>>, day: LocalDate, today: LocalDate, autoMissBefore: LocalDate = LocalDate.MIN): DayScore {
        var done = 0
        var due = 0
        goals.forEach { (goal, byDay) ->
            when (state(goal, byDay[day].orEmpty(), day, today, autoMissBefore).status) {
                Status.DONE -> { done++; due++ }
                Status.OFF, Status.SKIPPED -> {}
                else -> due++
            }
        }
        return DayScore(day, done, due)
    }

    /**
     * Past days still waiting for an answer, newest first: scheduled, not marked and not worked out from
     * a time or an amount. Days before [autoMissBefore] are never listed.
     */
    fun <K> toMark(goals: List<Triple<K, Goal, Map<LocalDate, List<Log>>>>, today: LocalDate, autoMissBefore: LocalDate): List<Pair<K, LocalDate>> {
        val out = mutableListOf<Pair<K, LocalDate>>()
        goals.forEach { (key, goal, byDay) ->
            var day = today.minusDays(1)
            val stop = maxOf(goal.startDay, autoMissBefore, today.minusDays(3660))
            while (!day.isBefore(stop)) {
                if (state(goal, byDay[day].orEmpty(), day, today, autoMissBefore).status == Status.PENDING) out += key to day
                day = day.minusDays(1)
            }
        }
        return out.sortedByDescending { it.second }
    }
}
