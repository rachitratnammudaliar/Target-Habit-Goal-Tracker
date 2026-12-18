package com.rachitratnammudaliar.target.domain

import java.time.DayOfWeek
import java.time.LocalDate

// Target 3.2: the daily routine behind the home screen widget, the night check and the automatic ticks.
// Pure logic, no Android, so it is tested on the JVM.

/** One step of the day, in the order a good day runs. */
enum class Step(val emoji: String, val label: String) {
    WAKE("⏰", "Wake up"),
    PRAY("🙏", "Pray + Bible"),
    CLASS("🎓", "Class"),
    NOTES("📝", "Review notes"),
    STUDY("📚", "Study"),
    WORK("💼", "Work + outreach"),
    LITHUANIAN("🇱🇹", "Lithuanian"),
    GYM("🏋️", "Gym"),
    FAMILY("📞", "Call Mom & Dad"),
    NIGHT_PRAYER("🙏", "Night prayer"),
    SLEEP("🛏️", "In bed by 23:30");

    companion object {
        /** The steps a person can switch off. Sleep is always checked from the phone. */
        val SWITCHABLE = listOf(WAKE, PRAY, CLASS, NOTES, STUDY, WORK, LITHUANIAN, GYM, FAMILY, NIGHT_PRAYER)

        /** Which step a target belongs to, from its name. Null: not part of the routine. */
        fun ofTarget(name: String): Step? {
            val n = name.lowercase()
            return when {
                n.startsWith("wake") -> WAKE
                n.startsWith("morning prayer") || n.startsWith("bible") -> PRAY
                n.contains("notes") -> NOTES
                n.startsWith("self-study") -> STUDY
                n.startsWith("work and outreach") -> WORK
                n.startsWith("lithuanian") -> LITHUANIAN
                n.startsWith("gym") -> GYM
                n.startsWith("mom and dad") -> FAMILY
                n.startsWith("night prayer") -> NIGHT_PRAYER
                n.startsWith("in bed") -> SLEEP
                else -> null
            }
        }
    }
}

/** Everything about the routine the person can change in Settings. Times are minutes after midnight. */
data class RoutineConfig(
    val weekdayOff: Set<Step> = emptySet(),
    val weekendOff: Set<Step> = emptySet(),
    /** Evening order: family before gym. */
    val familyFirst: Boolean = false,
    val eveningFrom: Int = 18 * 60,
    val nightPrayerFrom: Int = 22 * 60 + 30,
    val nightCheckAt: Int = 23 * 60,
    /** The first phone unlock after this time is the wake-up time. */
    val wakeAfter: Int = 7 * 60,
    /** Study goals in minutes. */
    val studyLessonDay: Int = 240,
    val studyFreeDay: Int = 360,
    val studyWeekend: Int = 120,
    val studyVacation: Int = 360,
    val studyExam: Int = DayPlan.EXAM_STUDY,
    /** Lithuanian shows from this time if it isn't done yet, or as soon as study is done. */
    val lithuanianFrom: Int = 17 * 60,
    val workWeekday: Int = 60,
    val workWeekend: Int = 120,
) {
    fun off(weekend: Boolean): Set<Step> = if (weekend) weekendOff else weekdayOff

    fun studyGoal(day: LocalDate, hasLessons: Boolean, vacation: Boolean, exam: Boolean): Int = when {
        exam -> studyExam
        vacation -> studyVacation
        Routine.weekend(day) -> studyWeekend
        hasLessons -> studyLessonDay
        else -> studyFreeDay
    }

    fun workGoal(day: LocalDate): Int = if (Routine.weekend(day)) workWeekend else workWeekday
}

object RoutineConfigs {
    private fun steps(s: Set<Step>) = s.joinToString(",") { it.name }
    private fun parseSteps(s: String?) = s.orEmpty().split(',').mapNotNull { n -> Step.entries.firstOrNull { it.name == n } }.toSet()

    fun encode(c: RoutineConfig): String = listOf(
        "weekdayOff=${steps(c.weekdayOff)}", "weekendOff=${steps(c.weekendOff)}", "familyFirst=${c.familyFirst}",
        "eveningFrom=${c.eveningFrom}", "nightPrayerFrom=${c.nightPrayerFrom}", "nightCheckAt=${c.nightCheckAt}", "wakeAfter=${c.wakeAfter}",
        "studyLessonDay=${c.studyLessonDay}", "studyFreeDay=${c.studyFreeDay}", "studyWeekend=${c.studyWeekend}",
        "studyVacation=${c.studyVacation}", "studyExam=${c.studyExam}", "workWeekday=${c.workWeekday}", "workWeekend=${c.workWeekend}", "lithuanianFrom=${c.lithuanianFrom}",
    ).joinToString(";")

    /** Anything missing or unreadable keeps its default. */
    fun decode(text: String): RoutineConfig {
        val m = text.split(';').mapNotNull { p -> p.indexOf('=').takeIf { it > 0 }?.let { p.substring(0, it) to p.substring(it + 1) } }.toMap()
        val d = RoutineConfig()
        fun int(k: String, def: Int, range: IntRange) = m[k]?.toIntOrNull()?.takeIf { it in range } ?: def
        val day = 0 until 24 * 60
        val goal = 0..16 * 60
        return RoutineConfig(
            weekdayOff = if ("weekdayOff" in m) parseSteps(m["weekdayOff"]) else d.weekdayOff,
            weekendOff = if ("weekendOff" in m) parseSteps(m["weekendOff"]) else d.weekendOff,
            familyFirst = m["familyFirst"]?.toBooleanStrictOrNull() ?: d.familyFirst,
            eveningFrom = int("eveningFrom", d.eveningFrom, day),
            nightPrayerFrom = int("nightPrayerFrom", d.nightPrayerFrom, day),
            nightCheckAt = int("nightCheckAt", d.nightCheckAt, day),
            wakeAfter = int("wakeAfter", d.wakeAfter, day),
            studyLessonDay = int("studyLessonDay", d.studyLessonDay, goal),
            studyFreeDay = int("studyFreeDay", d.studyFreeDay, goal),
            studyWeekend = int("studyWeekend", d.studyWeekend, goal),
            studyVacation = int("studyVacation", d.studyVacation, goal),
            studyExam = int("studyExam", d.studyExam, goal),
            workWeekday = int("workWeekday", d.workWeekday, goal),
            workWeekend = int("workWeekend", d.workWeekend, goal),
            lithuanianFrom = int("lithuanianFrom", d.lithuanianFrom, day),
        )
    }
}

/** A lesson today. [answered]: attended, missed or skipped already. */
data class ClassSlot(val id: Long, val title: String, val place: String, val start: Int, val end: Int, val answered: Boolean)

/** What the routine needs to know about today. [done]: steps finished or skipped. Minutes include a running timer. */
data class DayInput(
    val day: LocalDate,
    val now: Int,
    val classes: List<ClassSlot>,
    val done: Set<Step>,
    val studyMinutes: Int,
    val workMinutes: Int,
    val vacation: Boolean = false,
    val exam: Boolean = false,
    /** Target 3.5: rest day, focus day or exam focus. */
    val kind: DayKind = DayKind.NORMAL,
    val lithuanianMinutes: Int = 0,
    /** The Lithuanian timer is running: the step stays until it is stopped, so the minutes are saved. */
    val lithuanianRunning: Boolean = false,
    /** What to study today (exam focus), shown with the study step. */
    val topic: String = "",
)

/** What the widget shows. */
sealed interface RoutineNow {
    data class Do(val step: Step, val title: String, val detail: String, val classId: Long? = null) : RoutineNow
    /** Nothing left in the routine before the night check. */
    data object Free : RoutineNow
    data object NightCheck : RoutineNow
    /** A rest day. [step]: prayer or the family call, still to do; null when they are done. */
    data class Rest(val step: Step?) : RoutineNow
}

object Routine {
    /** Classes show this long before they start. */
    const val CLASS_EARLY = 15
    /** Before this time it is still last night: the night check stays. */
    const val NIGHT_ENDS = 4 * 60

    fun weekend(day: LocalDate) = day.dayOfWeek == DayOfWeek.SATURDAY || day.dayOfWeek == DayOfWeek.SUNDAY

    fun clock(minutes: Int): String = "%02d:%02d".format((minutes / 60) % 24, minutes % 60)

    fun hours(minutes: Int): String {
        val h = minutes / 60
        val m = minutes % 60
        return when {
            h == 0 -> "${m}m"
            m == 0 -> "${h}h"
            else -> "${h}h ${m}m"
        }
    }

    fun studyGoal(x: DayInput, c: RoutineConfig) = c.studyGoal(x.day, x.classes.isNotEmpty(), x.vacation, x.exam || x.kind == DayKind.EXAM)

    /** The one thing to do now. */
    fun now(x: DayInput, c: RoutineConfig): RoutineNow {
        val t = x.now
        if (t >= c.nightCheckAt || t < NIGHT_ENDS) return RoutineNow.NightCheck
        val wk = weekend(x.day)
        val exam = x.kind == DayKind.EXAM || (x.exam && x.kind == DayKind.NORMAL)
        // Exam focus: no classes, no lesson notes and no work; the day is study.
        val off = c.off(wk) + if (exam) setOf(Step.CLASS, Step.NOTES, Step.WORK) else emptySet()
        fun on(s: Step) = s !in off && s !in x.done
        fun go(s: Step, detail: String) = RoutineNow.Do(s, s.label, detail)

        if (x.kind == DayKind.REST) {
            // Only prayer and the family call ask for anything; the rest of the day is free.
            if (Step.PRAY !in x.done) return RoutineNow.Rest(Step.PRAY)
            if (t >= c.eveningFrom && Step.FAMILY !in x.done) return RoutineNow.Rest(Step.FAMILY)
            if (t >= c.nightPrayerFrom && Step.NIGHT_PRAYER !in x.done) return RoutineNow.Rest(Step.NIGHT_PRAYER)
            return RoutineNow.Rest(null)
        }

        if (on(Step.WAKE)) return go(Step.WAKE, "")
        if (on(Step.PRAY)) return go(Step.PRAY, "Morning prayer and Bible reading")

        val classes = if (Step.CLASS in off) emptyList() else x.classes.sortedBy { it.start }
        classes.firstOrNull { !it.answered && t >= it.start - CLASS_EARLY && t < it.end }?.let { l ->
            return RoutineNow.Do(Step.CLASS, l.title, listOf(clock(l.start), l.place).filter { it.isNotBlank() }.joinToString(" · "), l.id)
        }
        val lastEnd = classes.maxOfOrNull { it.end }
        val classesOver = lastEnd == null || t >= lastEnd

        if (t >= c.nightPrayerFrom) {
            if (on(Step.NIGHT_PRAYER)) return go(Step.NIGHT_PRAYER, "Then the night check at ${clock(c.nightCheckAt)}")
            return go(Step.SLEEP, "Night check at ${clock(c.nightCheckAt)}")
        }
        if (lastEnd != null && classesOver && on(Step.NOTES)) return go(Step.NOTES, "15 minutes on today's lessons")

        val eveningAt = maxOf(c.eveningFrom, lastEnd ?: 0)
        if (t >= eveningAt) {
            val order = if (c.familyFirst) listOf(Step.FAMILY, Step.GYM) else listOf(Step.GYM, Step.FAMILY)
            order.firstOrNull { on(it) }?.let { s ->
                return go(s, if (s == Step.GYM) (if (exam) "A short walk or the gym" else "Workout or bodyweight") else "At least ${DayPlan.FAMILY_MINUTES} minutes · every day")
            }
        }

        val studyGoal = studyGoal(x, c)
        val lithuanian = on(Step.LITHUANIAN) && (x.lithuanianMinutes < DayPlan.LITHUANIAN_MINUTES || x.lithuanianRunning)
        val lithuanianDetail = "${hours(x.lithuanianMinutes)} / ${hours(DayPlan.LITHUANIAN_MINUTES)} · Mondly auto-counts"
        if (x.lithuanianRunning && on(Step.LITHUANIAN)) return go(Step.LITHUANIAN, lithuanianDetail)
        if (lithuanian && t >= c.lithuanianFrom) return go(Step.LITHUANIAN, lithuanianDetail)
        if (on(Step.STUDY) && x.studyMinutes < studyGoal) {
            val next = classes.firstOrNull { !it.answered && it.start > t }
            val amount = if (exam) DayPlan.examStudy(x.studyMinutes) else "${hours(x.studyMinutes)} of ${hours(studyGoal)}"
            val topic = x.topic.takeIf { it.isNotBlank() }?.let { " · $it" } ?: ""
            val detail = amount + topic + (next?.let { " · ${it.title} at ${clock(it.start)}" } ?: "")
            return go(Step.STUDY, detail)
        }
        if (lithuanian) return go(Step.LITHUANIAN, lithuanianDetail)
        val workGoal = c.workGoal(x.day)
        if (on(Step.WORK) && x.workMinutes < workGoal) return go(Step.WORK, "${hours(x.workMinutes)} of ${hours(workGoal)}")
        return RoutineNow.Free
    }

    /** The next time today (minutes) when [now] may change without a tap, or null for none before midnight. */
    fun nextChange(x: DayInput, c: RoutineConfig): Int? {
        val times = buildList {
            x.classes.forEach { add(it.start - CLASS_EARLY); add(it.start); add(it.end) }
            add(c.eveningFrom); add(c.nightPrayerFrom); add(c.nightCheckAt); add(c.lithuanianFrom)
        }
        return times.filter { it > x.now && it < 24 * 60 }.minOrNull()
    }
}

/** Reading the phone's own use: wake-up from the first unlock, bedtime from late use. Times are epoch millis. */
object PhoneUse {
    /** The first unlock at or after [after], or null. */
    fun wakeAt(unlocks: List<Long>, after: Long): Long? = unlocks.filter { it >= after }.minOrNull()

    /** Screen-on time from [from] to [to], with on/off pairs clipped to that window. */
    data class Night(val usedMillis: Long, val lastUseEnd: Long?)

    fun night(sessions: List<Pair<Long, Long>>, from: Long, to: Long): Night {
        var used = 0L
        var last: Long? = null
        sessions.forEach { (s, e) ->
            val a = maxOf(s, from)
            val b = minOf(e, to)
            if (b > a) {
                used += b - a
                last = maxOf(last ?: b, b)
            }
        }
        return Night(used, last)
    }

    /** A few seconds for something important don't count: only more than this in total makes bedtime late. */
    const val GRACE_MILLIS = 5 * 60_000L

    fun late(n: Night): Boolean = n.usedMillis > GRACE_MILLIS

    /** Pairs screen-on and screen-off events, in time order, into sessions. An open session ends at [end]. */
    fun sessions(events: List<Pair<Long, Boolean>>, end: Long): List<Pair<Long, Long>> {
        val out = mutableListOf<Pair<Long, Long>>()
        var onAt: Long? = null
        events.sortedBy { it.first }.forEach { (at, on) ->
            if (on) { if (onAt == null) onAt = at }
            else onAt?.let { out += it to at; onAt = null }
        }
        onAt?.let { out += it to end }
        return out
    }
}

/** One-time questions the routine asks, decided here so they are tested. */
object RoutineAsks {
    /** The nearest exam within a week, when exam mode is off and it hasn't been asked about. */
    fun examToAsk(exams: List<Exam>, today: LocalDate, examMode: Boolean, asked: Set<String>): Exam? {
        if (examMode) return null
        return Exams.upcoming(exams, today).firstOrNull { e ->
            Exams.daysLeft(e, today) in 0..7 && key(e) !in asked
        }
    }

    fun key(e: Exam) = "${e.day.toEpochDay()}:${e.name}"

    /** Sunday from 18:00: "Same timetable this week?", once a week. */
    fun askTimetable(today: LocalDate, now: Int, askedWeek: Long): Boolean =
        today.dayOfWeek == DayOfWeek.SUNDAY && now >= 18 * 60 && askedWeek != today.toEpochDay()

    /** A weekday with no lessons, from 09:00: "Free day: start self-study?", once a day, until study starts. */
    fun askSelfStudy(day: LocalDate, now: Int, hasLessons: Boolean, vacation: Boolean, studied: Int, askedDay: Long): Boolean =
        !Routine.weekend(day) && !hasLessons && !vacation && studied == 0 && now in (9 * 60) until (12 * 60) && askedDay != day.toEpochDay()
}
