package com.rachitratnammudaliar.target.domain

import java.time.LocalDate

object DailyGuide {
    fun pace(remaining: Long, days: Int): Long =
        if (days < 1 || remaining <= 0) 0 else 1 + (remaining - 1) / days

    fun recover(yesterday: DayRules.DayScore) =
        yesterday.due > 0 && yesterday.done * 2 < yesterday.due

    fun trend(days: List<DayRules.DayScore>): String {
        val recent = days.takeLast(7)
        val due = recent.sumOf { it.due }
        if (due == 0) return "No targets were due in the last seven days."
        val done = recent.sumOf { it.done }
        val prior = days.dropLast(7).takeLast(7)
        val previousDue = prior.sumOf { it.due }
        val change = when {
            done == due -> "All done. Keep this pace."
            previousDue == 0 -> "Pick one priority for tomorrow."
            done.toLong() * previousDue > prior.sumOf { it.done }.toLong() * due ->
                "Up from the previous week. Keep your routine steady."
            done * 2 < due -> "Try a focus day with just one priority."
            else -> "Start tomorrow with one unfinished habit."
        }
        return "$done of $due in the last seven days. $change"
    }
}
