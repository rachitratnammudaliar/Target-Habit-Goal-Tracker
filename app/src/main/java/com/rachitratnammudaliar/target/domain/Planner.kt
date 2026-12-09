package com.rachitratnammudaliar.target.domain

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * When notifications are due. Every time is stored as local wall-clock minutes (07:00 = 420) and is
 * turned into an instant only when planning, in the phone's current time zone. So "Wake up by 07:00"
 * stays 07:00 after flying from Vilnius to London, and across the EU clock changes.
 */
enum class EventKind { TARGET, LESSON, DEADLINE, SUMMARY, BACKUP }

/** Something to notify about: [refId] is the target, lesson or assessment; [day] is the day it's for. */
data class Event(val kind: EventKind, val refId: Long, val day: LocalDate, val minutes: Int)

data class TargetSlot(val id: Long, val days: Int, val startDay: LocalDate, val minutesOn: (LocalDate) -> Int, val pausedOn: (LocalDate) -> Boolean = { false }, val everyDays: Int = 0)
private fun TargetSlot.dueOn(day: LocalDate): Boolean =
    if (everyDays > 1) Math.floorMod(day.toEpochDay() - startDay.toEpochDay(), everyDays.toLong()) == 0L else Days.has(days, day.dayOfWeek)

data class LessonSlot(val id: Long, val weekday: Int, val startMinutes: Int)
data class DeadlineSlot(val assessmentId: Long, val deadline: LocalDate)

data class NotifySettings(
    val summaryOn: Boolean = false,
    val summaryMinutes: Int = 21 * 60,
    val deadlinesOn: Boolean = true,
    /** Deadline reminders come the day before, at this time. */
    val deadlineMinutes: Int = 18 * 60,
    val backupOn: Boolean = true,
    val backupMinutes: Int = 19 * 60,
    /** Quiet hours from [quietStart] to [quietEnd] (may cross midnight); -1 = off. */
    val quietStart: Int = 22 * 60 + 30,
    val quietEnd: Int = 7 * 60,
    /** At most this many notifications a day. */
    val dailyCap: Int = 10,
)

object Planner {
    /**
     * The instant a wall-clock time happens on [date] in [zone]. In a spring-forward gap (02:30 on
     * 29 March in London doesn't exist) it moves later by the gap, to 03:30. In an autumn overlap
     * (01:30 happens twice) it's the first one, so nothing fires twice.
     */
    fun instant(date: LocalDate, minutes: Int, zone: ZoneId): Instant =
        ZonedDateTime.of(date.plusDays((minutes / (24 * 60)).toLong()), LocalTime.of(minutes % (24 * 60) / 60, minutes % 60), zone).toInstant()

    /** All events on [day] (wall-clock), unordered. */
    fun eventsOn(
        day: LocalDate,
        targets: List<TargetSlot>,
        lessons: List<LessonSlot>,
        deadlines: List<DeadlineSlot>,
        s: NotifySettings,
        /** False on a day without lessons (vacation). */
        lessonsOn: (LocalDate) -> Boolean = { true },
    ): List<Event> {
        val out = mutableListOf<Event>()
        targets.forEach { t ->
            if (!day.isBefore(t.startDay) && t.dueOn(day) && !t.pausedOn(day)) out += Event(EventKind.TARGET, t.id, day, t.minutesOn(day))
        }
        if (lessonsOn(day)) lessons.forEach { l -> if (l.weekday == day.dayOfWeek.value) out += Event(EventKind.LESSON, l.id, day, l.startMinutes) }
        if (s.deadlinesOn) deadlines.forEach { d -> if (d.deadline.minusDays(1) == day) out += Event(EventKind.DEADLINE, d.assessmentId, d.deadline, s.deadlineMinutes) }
        if (s.summaryOn) out += Event(EventKind.SUMMARY, 0, day, s.summaryMinutes)
        if (s.backupOn && day.dayOfMonth == 1) out += Event(EventKind.BACKUP, 0, day, s.backupMinutes)
        return out
    }

    /**
     * Events from just after [after] up to [days] days ahead, with their instants, in order. Deadline
     * events are timed on the day before their [Event.day].
     */
    fun upcoming(
        after: Instant,
        zone: ZoneId,
        targets: List<TargetSlot>,
        lessons: List<LessonSlot>,
        deadlines: List<DeadlineSlot>,
        s: NotifySettings,
        days: Long = 8,
        lessonsOn: (LocalDate) -> Boolean = { true },
    ): List<Pair<Event, Instant>> {
        val first = after.atZone(zone).toLocalDate()
        return (0 until days).flatMap { i ->
            val day = first.plusDays(i)
            eventsOn(day, targets, lessons, deadlines, s, lessonsOn).map { e -> e to instant(day, e.minutes, zone) }
        }.filter { it.second.isAfter(after) }.sortedWith(compareBy({ it.second }, { it.first.kind.ordinal }, { it.first.refId }))
    }

    /** Within quiet hours? The window may cross midnight (22:30 to 07:00). */
    fun quiet(minutes: Int, s: NotifySettings): Boolean {
        if (s.quietStart < 0 || s.quietEnd < 0 || s.quietStart == s.quietEnd) return false
        return if (s.quietStart < s.quietEnd) minutes in s.quietStart until s.quietEnd
        else minutes >= s.quietStart || minutes < s.quietEnd
    }

    enum class Decision { SEND, QUIET, CAPPED }

    /** Whether to show a notification now, given how many were shown today. */
    fun decide(nowMinutes: Int, sentToday: Int, s: NotifySettings): Decision = when {
        quiet(nowMinutes, s) -> Decision.QUIET
        sentToday >= s.dailyCap -> Decision.CAPPED
        else -> Decision.SEND
    }
}
