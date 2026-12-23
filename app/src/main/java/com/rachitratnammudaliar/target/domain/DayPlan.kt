package com.rachitratnammudaliar.target.domain

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

// Target 3.5: rest days, focus days, exam focus and skip reasons. Pure logic, tested on the JVM.

/** What kind of day it is. A rest day wins over focus, and focus wins over exam focus. */
enum class DayKind { NORMAL, REST, FOCUS, EXAM }

/** Why a step or class was skipped. Only [NONE] is a skip without a reason. */
enum class SkipReason(val label: String) {
    IMPORTANT("Something important came up"),
    NOT_NEEDED("Not needed, staying home"),
    CANCELLED("Class cancelled"),
    NONE("Skipped for now"),
}

data class SkipNote(val day: LocalDate, val what: String, val reason: SkipReason)

/** Everything the day plans remember. */
data class DayPlans(
    val restDays: Set<Long> = emptySet(),
    /** Custom focus: on [focusDay], only the targets in [focusIds] count (and the family call, always). */
    val focusDay: Long? = null,
    val focusIds: Set<Long> = emptySet(),
    /** Exam focus from this day to [examTo], both included. */
    val examFrom: LocalDate? = null,
    val examTo: LocalDate? = null,
) {
    fun rest(day: LocalDate) = day.toEpochDay() in restDays
    fun inExam(day: LocalDate): Boolean {
        val from = examFrom ?: return false
        val to = examTo ?: return false
        return !day.isBefore(from) && !day.isAfter(to)
    }
    fun focus(day: LocalDate) = focusDay == day.toEpochDay() && focusIds.isNotEmpty()
}

object DayPlan {
    /**
     * No classes that day: vacation, a rest day, exam focus or exam mode. Everything that asks about lessons
     * (notifications, the night check, the Today card, the routine widget) uses this one rule.
     */
    fun noClasses(modes: Modes, plans: DayPlans, day: LocalDate): Boolean {
        val kind = kind(plans, day)
        return modes.onVacation(day) || plans.inExam(day) || kind == DayKind.REST || (modes.examMode && kind == DayKind.NORMAL)
    }

    const val FOCUS_MAX = 3
    /** Bumped when what a day plan sets aside changes, so a day planned by an older version is planned again. */
    const val RULES_VERSION = 36
    /** What still counts in exam focus. Everything else pauses (skipped, so no streak breaks) until it ends. */
    val EXAM_BASICS = setOf(Step.WAKE, Step.PRAY, Step.NIGHT_PRAYER, Step.SLEEP)
    /** Exam focus: 8 hours is a good day, 10 hours is the bonus. */
    const val EXAM_STUDY = 8 * 60
    const val EXAM_STUDY_BONUS = 10 * 60
    const val LITHUANIAN_MINUTES = 30
    const val FAMILY_MINUTES = 20

    const val REST_TITLE = "🌿 Rest day"
    const val REST_TEXT = "Have fun. Pray and worship the Almighty 🙏"

    /** The exam target, created when exam focus starts and stopped when it ends. */
    const val EXAM_TARGET = "Self-study, exam focus 8 h"
    const val LITHUANIAN_TARGET = "Lithuanian (Mondly), 30 min"
    const val FAMILY_TARGET = "Mom and Dad, 20 min"

    /** Mondly's Android package; any package with "mondly" in it counts too. */
    const val MONDLY = "com.atistudios.mondly.languages"

    fun kind(p: DayPlans, day: LocalDate): DayKind = when {
        p.rest(day) -> DayKind.REST
        p.focus(day) -> DayKind.FOCUS
        p.inExam(day) -> DayKind.EXAM
        else -> DayKind.NORMAL
    }

    /** The family call counts every day, whatever the plan. */
    fun must(step: Step?) = step == Step.FAMILY

    /**
     * Whether a target due on a day is set aside by the day's plan: it is skipped, so it never counts against the day,
     * but ticking it still counts as a bonus.
     * Rest day: everything but prayer and the family call. Focus: everything but the picked targets and the family call.
     * Exam focus: everything but the basics. The everyday self-study targets go too, because the exam target replaces them.
     */
    fun setAside(kind: DayKind, id: Long, name: String, focusIds: Set<Long>): Boolean {
        val step = Step.ofTarget(name)
        if (must(step)) return false
        val examStudy = name == EXAM_TARGET
        return when (kind) {
            DayKind.REST -> step != Step.PRAY && step != Step.NIGHT_PRAYER
            DayKind.FOCUS -> id !in focusIds
            // Exam focus: only the basics count (wake, prayer, the exam study target, sleep; the family call is a must).
            DayKind.EXAM -> !examStudy && step !in EXAM_BASICS
            DayKind.NORMAL -> examStudy
        }
    }

    // --- Storage ---

    fun encodeDays(days: Set<Long>): String = days.sorted().joinToString(",")
    fun decodeDays(text: String): Set<Long> = text.split(',').mapNotNull { it.trim().toLongOrNull() }.toSet()

    fun encodeSkips(list: List<SkipNote>): String =
        list.joinToString("\n") { "${it.day.toEpochDay()}|${it.reason.name}|${it.what.replace('|', ' ').replace('\n', ' ').take(60)}" }

    fun decodeSkips(text: String): List<SkipNote> = text.lines().mapNotNull { line ->
        val p = line.split('|', limit = 3)
        if (p.size < 3) return@mapNotNull null
        val day = p[0].toLongOrNull() ?: return@mapNotNull null
        val reason = SkipReason.entries.firstOrNull { it.name == p[1] } ?: return@mapNotNull null
        SkipNote(LocalDate.ofEpochDay(day), p[2], reason)
    }

    /** Keeps the skip log small: the last 8 weeks. */
    fun trimSkips(list: List<SkipNote>, today: LocalDate): List<SkipNote> = list.filter { !it.day.isBefore(today.minusWeeks(8)) }

    /** Skips this week (Monday to today), by reason, for Insights. */
    fun weekSkips(list: List<SkipNote>, today: LocalDate): Map<SkipReason, Int> {
        val monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        return list.filter { !it.day.isBefore(monday) && !it.day.isAfter(today) }.groupingBy { it.reason }.eachCount()
    }

    // --- Words ---

    /** "Not needed, staying home": a useful swap for the free time. */
    fun swaps(topic: String?, lithuanianDone: Boolean): List<String> = buildList {
        if (!lithuanianDone) add("🇱🇹 30 min Mondly")
        add(if (topic.isNullOrBlank()) "📚 Study 30 min" else "📚 Revise $topic")
    }

    /** "DMT in 17 days", for the widget and the home screen. */
    fun countdown(exams: List<Exam>, today: LocalDate): String? {
        val next = Exams.upcoming(exams, today).firstOrNull() ?: return null
        return "${next.name} ${Exams.whenText(Exams.daysLeft(next, today))}"
    }

    /** The widget's short form: "📝 DMT 14d", "📝 Java today". */
    fun countdownShort(exams: List<Exam>, today: LocalDate): String? {
        val next = Exams.upcoming(exams, today).firstOrNull() ?: return null
        val name = next.name.removeSuffix(" exam").removeSuffix(" Exam").trim()
        val left = Exams.daysLeft(next, today)
        val whenText = when (left) { 0L -> "today"; 1L -> "tomorrow"; else -> "${left}d" }
        return "$name $whenText"
    }

    /** Exam-focus study words: "3h 10m of 8h", then "8h ✓ · bonus to 10h", then "10h 🏆". */
    fun examStudy(minutes: Int): String = when {
        minutes >= EXAM_STUDY_BONUS -> "${Routine.hours(minutes)} 🏆"
        minutes >= EXAM_STUDY -> "${Routine.hours(minutes)} ✓ · bonus to ${Routine.hours(EXAM_STUDY_BONUS)}"
        else -> "${Routine.hours(minutes)} of ${Routine.hours(EXAM_STUDY)}"
    }

    /** The exams agreed for this term (Edupage, group Pse-6). Two finals with the same lecturer are not named yet. */
    val TERM_EXAMS = listOf(
        Exam("DMT exam", LocalDate.of(2027, 1, 4)),
        Exam("ADS or SSE exam", LocalDate.of(2027, 1, 6)),
        Exam("ADS or SSE exam", LocalDate.of(2027, 1, 8)),
        Exam("Java exam", LocalDate.of(2027, 1, 12)),
        Exam("Maths exam", LocalDate.of(2027, 1, 14)),
        Exam("English exam", LocalDate.of(2027, 1, 18)),
    )
    val TERM_REST = setOf(LocalDate.of(2026, 12, 18).toEpochDay(), LocalDate.of(2026, 12, 19).toEpochDay())
    val TERM_EXAM_FROM: LocalDate = LocalDate.of(2026, 12, 20)
    val TERM_EXAM_TO: LocalDate = LocalDate.of(2027, 1, 18)

    /** Minutes in Mondly from usage totals by package (milliseconds). */
    fun mondlyMinutes(foregroundByPackage: Map<String, Long>): Int =
        (foregroundByPackage.filterKeys { it == MONDLY || it.contains("mondly", ignoreCase = true) }.values.sum() / 60_000L).toInt()

    /** How many minutes to add from Mondly now: only what came since the last time, never negative. */
    fun mondlyToAdd(totalToday: Int, alreadyAdded: Int): Int = (totalToday - alreadyAdded).coerceAtLeast(0)
}
