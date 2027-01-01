package com.rachitratnammudaliar.target.domain

import java.time.LocalDate
import kotlin.math.roundToInt

/* ============================ Goals ============================ */

/** What a goal measures. All progress is computed from courses, targets, lessons and study time. */
enum class GoalType(val label: String, val daily: Boolean, val needsCourse: Boolean = false, val needsTarget: Boolean = false, val hasThreshold: Boolean = true) {
    SEMESTER_AVERAGE("Semester average", daily = false),
    ALL_COURSES_FLOOR("Every course at or above its floor", daily = false, hasThreshold = false),
    COURSE_GRADE("Course grade", daily = false, needsCourse = true),
    TARGET_HIT_RATE("Target hit rate", daily = false, needsTarget = true),
    STUDY_HOURS_WEEK("Study hours this week", daily = false),
    STUDY_YEAR("Study hours this year", daily = false),
    LESSON_ATTENDANCE("Lessons attended", daily = false),
    PERFECT_DAY("Every target done today", daily = true, hasThreshold = false),
    STUDY_TODAY("Study today", daily = true),
    LESSONS_TODAY("Every lesson today attended", daily = true, hasThreshold = false),
    TARGET_TODAY("A target done today", daily = true, needsTarget = true, hasThreshold = false);

    companion object {
        fun fromName(n: String) = entries.firstOrNull { it.name == n }
    }
}

/**
 * A goal as the rules see it. [threshold] units: grades in hundredths (8 = 800), rates in basis points
 * (80% = 8000), hours in hundredths (10 h = 1000). [courseId] optionally narrows study goals to a course.
 */
data class GoalDef(val type: GoalType, val threshold: Int, val courseId: Long? = null, val targetId: Long? = null, val start: LocalDate, val end: LocalDate? = null)

data class CourseGrade(val id: Long, val name: String, val grade: Frac?, val floor: Int, val provisional: Boolean, val complete: Boolean)

/** Everything goal progress can look at, already worked out. */
class GoalInputs(
    val today: LocalDate,
    val courses: List<CourseGrade>,
    val hitRate: (targetId: Long, from: LocalDate, to: LocalDate) -> Goals.Rate,
    val targetStatus: (targetId: Long, day: LocalDate) -> Status,
    val todayScore: DayRules.DayScore,
    /** Minutes studied from [from] to [to] (both included), for one course or all with null. */
    val studyMinutes: (courseId: Long?, from: LocalDate, to: LocalDate) -> Long,
    /** Lesson answers today: DONE, MISSED or null (no answer), one per lesson. */
    val lessonsToday: List<String?>,
    /** Lessons attended and lessons answered from [from] to [to]. */
    val attendance: (from: LocalDate, to: LocalDate) -> Pair<Int, Int>,
)

data class GoalProgress(
    /** 0 to 1, for the bar. */
    val fraction: Float,
    /** "8.42 of 8", "6.5 of 10 h", "4 of 5 done". */
    val text: String,
    val met: Boolean,
    /** Some number behind it is provisional or not final yet. */
    val provisional: Boolean = false,
    /** A calm extra line, e.g. which course is below its floor. */
    val note: String? = null,
    /** Above the goal so far, but the grades are not final, so it is not "reached" yet. */
    val onTrack: Boolean = false,
)

object GoalRules {
    private fun hours(minutes: Long) = Amounts.format(Amounts.round(minutes / 60.0))
    private fun pct(r: Goals.Rate) = r.percent?.let { "$it%" } ?: "no days yet"

    fun progress(g: GoalDef, x: GoalInputs): GoalProgress {
        val from = maxOf(g.start, x.today.minusDays(3650))
        val to = minOf(g.end ?: x.today, x.today)
        return when (g.type) {
            GoalType.SEMESTER_AVERAGE -> {
                val graded = x.courses.filter { it.grade != null }
                val avg = Grades.semesterAverage(graded.map { it.grade!! })
                    ?: return GoalProgress(0f, "No grades yet", false)
                val goal = Frac(g.threshold.toLong(), 100L)
                // "Reached" only when every course is final; above the goal before that is "on track".
                val allFinal = graded.size == x.courses.size && graded.all { it.complete }
                GoalProgress(
                    fraction = (avg.toBigDecimal(4, java.math.RoundingMode.HALF_UP).toFloat() / (g.threshold / 100f)).coerceIn(0f, 1f),
                    text = "${Grades.show(avg)} of ${Grades.scoreText(g.threshold)}",
                    met = avg >= goal && allFinal,
                    onTrack = avg >= goal && !allFinal,
                    provisional = graded.any { it.provisional || !it.complete } || graded.size < x.courses.size,
                    note = if (graded.size < x.courses.size) "${x.courses.size - graded.size} course(s) have no grade yet" else null,
                )
            }
            GoalType.ALL_COURSES_FLOOR -> {
                val graded = x.courses.filter { it.grade != null }
                if (graded.isEmpty()) return GoalProgress(0f, "No grades yet", false)
                val ok = graded.count { it.grade!! >= Frac(it.floor.toLong(), 100L) }
                val below = graded.filter { it.grade!! < Frac(it.floor.toLong(), 100L) }
                GoalProgress(
                    ok.toFloat() / x.courses.size, "$ok of ${x.courses.size} courses at their floor", below.isEmpty() && graded.size == x.courses.size,
                    provisional = graded.any { it.provisional || !it.complete },
                    note = below.takeIf { it.isNotEmpty() }?.joinToString(", ") { "${it.name} ${Grades.show(it.grade!!)}" }?.let { "Below the floor: $it" },
                )
            }
            GoalType.COURSE_GRADE -> {
                val c = x.courses.firstOrNull { it.id == g.courseId } ?: return GoalProgress(0f, "Course removed", false)
                val grade = c.grade ?: return GoalProgress(0f, "No grade yet in ${c.name}", false)
                GoalProgress(
                    (grade.toBigDecimal(4, java.math.RoundingMode.HALF_UP).toFloat() / (g.threshold / 100f)).coerceIn(0f, 1f),
                    "${Grades.show(grade)} of ${Grades.scoreText(g.threshold)}", grade >= Frac(g.threshold.toLong(), 100L) && c.complete,
                    provisional = c.provisional || !c.complete,
                    onTrack = grade >= Frac(g.threshold.toLong(), 100L) && !c.complete,
                )
            }
            GoalType.TARGET_HIT_RATE -> {
                val id = g.targetId ?: return GoalProgress(0f, "Target removed", false)
                val r = x.hitRate(id, from, to)
                val f = r.fraction?.toFloat() ?: 0f
                GoalProgress((f / (g.threshold / 10000f)).coerceIn(0f, 1f), "${pct(r)} of ${g.threshold / 100}%", r.fraction != null && f * 10000 >= g.threshold - 0.5f)
            }
            GoalType.STUDY_YEAR, GoalType.STUDY_HOURS_WEEK, GoalType.STUDY_TODAY -> {
                val today = x.today
                val first = when (g.type) {
                    GoalType.STUDY_YEAR -> today.withDayOfYear(1)
                    GoalType.STUDY_HOURS_WEEK -> Goals.weekStart(today)
                    else -> today
                }
                val last = when (g.type) {
                    GoalType.STUDY_YEAR -> today.withDayOfYear(today.lengthOfYear())
                    GoalType.STUDY_HOURS_WEEK -> first.plusDays(6)
                    else -> today
                }
                val minutes = x.studyMinutes(g.courseId, first, today)
                val goalMin = g.threshold * 60L / 100
                val days = (last.toEpochDay() - today.toEpochDay() + 1).toInt()
                val remaining = goalMin - minutes
                val pace = DailyGuide.pace(remaining, days)
                GoalProgress(
                    if (goalMin == 0L) 1f else (minutes.toFloat() / goalMin).coerceIn(0f, 1f),
                    "${hours(minutes)} of ${Grades.scoreText(g.threshold)} h", remaining <= 0,
                    note = if (remaining <= 0) null else "Course timer · $pace min per day from today",
                )
            }
            GoalType.LESSON_ATTENDANCE -> {
                val (went, answered) = x.attendance(from, to)
                if (answered == 0) return GoalProgress(0f, "No lessons answered yet", false)
                val rate = went * 10000 / answered
                GoalProgress((rate.toFloat() / g.threshold).coerceIn(0f, 1f), "${(went * 100.0 / answered).roundToInt()}% of ${g.threshold / 100}% ($went of $answered)", rate >= g.threshold)
            }
            GoalType.PERFECT_DAY -> {
                val s = x.todayScore
                if (s.due == 0) GoalProgress(1f, "Nothing due today", true)
                else GoalProgress(s.fraction, "${s.done} of ${s.due} done", s.perfect)
            }
            GoalType.LESSONS_TODAY -> {
                val all = x.lessonsToday.filter { it != "SKIPPED" }
                if (all.isEmpty()) return GoalProgress(1f, "No lessons today", true)
                val went = all.count { it == "DONE" }
                GoalProgress(went.toFloat() / all.size, "$went of ${all.size} attended", went == all.size, note = all.count { it == null }.takeIf { it > 0 }?.let { "$it not answered yet" })
            }
            GoalType.TARGET_TODAY -> {
                val id = g.targetId ?: return GoalProgress(0f, "Target removed", false)
                val st = x.targetStatus(id, x.today)
                GoalProgress(if (st == Status.DONE) 1f else if (st == Status.PARTLY) 0.5f else 0f, st.label, st == Status.DONE || st == Status.OFF)
            }
        }
    }
}

/* ============================ Week ============================ */

object WeekStats {
    /** Done out of counted across all targets for the week starting [monday] (up to [today]). */
    fun weekRate(goals: List<Pair<Goal, Map<LocalDate, List<Log>>>>, monday: LocalDate, today: LocalDate, rulesFrom: LocalDate): Goals.Rate {
        var done = 0
        var counted = 0
        goals.forEach { (g, byDay) ->
            val r = DayRules.hitRate(g, byDay, monday, monday.plusDays(6), today, rulesFrom)
            done += r.done
            counted += r.counted
        }
        return Goals.Rate(done, counted)
    }

    /** The last [n] weeks' rates, oldest first, ending with the week of [today]. */
    fun lastWeeks(goals: List<Pair<Goal, Map<LocalDate, List<Log>>>>, today: LocalDate, rulesFrom: LocalDate, n: Int = 6): List<Pair<LocalDate, Goals.Rate>> =
        (n - 1 downTo 0).map { Goals.weekStart(today).minusWeeks(it.toLong()) }.map { it to weekRate(goals, it, today, rulesFrom) }

    /** Minutes of a study session that fall on each local day, so a session past midnight splits. */
    fun minutesByDay(startMillis: Long, endMillis: Long, zone: java.time.ZoneId): Map<LocalDate, Long> {
        if (endMillis <= startMillis) return emptyMap()
        val out = linkedMapOf<LocalDate, Long>()
        var t = java.time.Instant.ofEpochMilli(startMillis)
        val end = java.time.Instant.ofEpochMilli(endMillis)
        while (t.isBefore(end)) {
            val day = t.atZone(zone).toLocalDate()
            val next = minOf(day.plusDays(1).atStartOfDay(zone).toInstant(), end)
            out[day] = (out[day] ?: 0L) + java.time.Duration.between(t, next).toMillis()
            t = next
        }
        return out.mapValues { (it.value + 30_000) / 60_000 }
    }
}

/* ============================ Sunday review ============================ */

data class TargetWeek(val name: String, val thisWeek: Goals.Rate, val lastWeek: Goals.Rate, val kind: Kind, val hasMinimum: Boolean, val timed: Boolean)
data class CourseWeek(val name: String, val minutesThisWeek: Long, val minutesLastWeek: Long)
data class DeadlineSoon(val name: String, val course: String, val day: LocalDate, val started: Boolean)

data class ReviewInput(
    val weekStart: LocalDate,
    val targets: List<TargetWeek>,
    val perfectDays: Int,
    val courses: List<CourseWeek>,
    val lessonsAttended: Int,
    val lessonsMissed: Int,
    val deadlinesNextWeek: List<DeadlineSoon>,
    val redFlags: List<String>,
)

data class Review(val worked: List<String>, val slipped: List<String>, val suggestion: String)

/** The Sunday review: only your own data, plain sentences, one suggested change. */
object Reviewer {
    private fun pct(r: Goals.Rate) = r.percent ?: 0
    private fun h(m: Long) = Amounts.format(Amounts.round(m / 60.0)) + " h"

    fun review(x: ReviewInput): Review {
        val worked = mutableListOf<String>()
        val slipped = mutableListOf<String>()
        val counted = x.targets.filter { it.thisWeek.counted > 0 }

        counted.filter { pct(it.thisWeek) >= 80 }.sortedByDescending { pct(it.thisWeek) }.take(3)
            .forEach { worked += "${it.name}: ${it.thisWeek.done} of ${it.thisWeek.counted} days" }
        counted.filter { it.lastWeek.counted > 0 && pct(it.thisWeek) >= pct(it.lastWeek) + 20 && pct(it.thisWeek) < 80 }
            .forEach { worked += "${it.name} went up from ${pct(it.lastWeek)}% to ${pct(it.thisWeek)}%" }
        if (x.perfectDays > 0) worked += if (x.perfectDays == 1) "1 perfect day" else "${x.perfectDays} perfect days"
        x.courses.filter { it.minutesThisWeek > 0 }.sortedByDescending { it.minutesThisWeek }.take(2)
            .forEach { worked += "${h(it.minutesThisWeek)} of study for ${it.name}" }
        if (x.lessonsAttended > 0 && x.lessonsMissed == 0) worked += "Every lesson you answered, you were there (${x.lessonsAttended})"

        val weak = counted.filter { pct(it.thisWeek) < 50 }.sortedBy { pct(it.thisWeek) }
        weak.take(3).forEach { slipped += "${it.name}: ${it.thisWeek.done} of ${it.thisWeek.counted} days" }
        if (x.lessonsMissed > 0) slipped += if (x.lessonsMissed == 1) "1 lesson missed" else "${x.lessonsMissed} lessons missed"
        x.courses.filter { it.minutesLastWeek >= 120 && it.minutesThisWeek * 10 < it.minutesLastWeek * 7 }
            .forEach { slipped += "Study for ${it.name} fell from ${h(it.minutesLastWeek)} to ${h(it.minutesThisWeek)}" }
        x.redFlags.forEach { slipped += "Flagged: $it" }

        val suggestion = when {
            x.deadlinesNextWeek.any { !it.started } -> x.deadlinesNextWeek.filter { !it.started }.minBy { it.day }.let {
                "Start ${it.name} (${it.course}) early in the week: it's due ${it.day.dayOfWeek.name.lowercase().replaceFirstChar { c -> c.uppercase() }}."
            }
            weak.isNotEmpty() -> weak.first().let {
                when {
                    it.kind == Kind.AMOUNT && !it.hasMinimum -> "Give ${it.name} a minimum version, so a busy day still counts as partly done."
                    it.kind == Kind.AMOUNT -> "Aim for the minimum of ${it.name} on busy days, and the full amount on the others."
                    it.timed -> "Move ${it.name} 30 minutes later for next week and see if it sticks."
                    else -> "Schedule ${it.name} on fewer days next week, on the days it actually happened."
                }
            }
            x.lessonsMissed >= 2 -> "Look at the lessons you missed and plan how to get there next week."
            x.courses.any { it.minutesLastWeek >= 120 && it.minutesThisWeek * 10 < it.minutesLastWeek * 7 } ->
                x.courses.first { it.minutesLastWeek >= 120 && it.minutesThisWeek * 10 < it.minutesLastWeek * 7 }.let { "Block two study sessions for ${it.name} next week." }
            counted.isEmpty() && x.courses.all { it.minutesThisWeek == 0L } -> "Mark this week's days, so next Sunday's review has something to go on."
            else -> "Keep the same plan: it worked this week."
        }
        if (worked.isEmpty()) worked += "Nothing stood out yet. That's fine: it's one week."
        if (slipped.isEmpty()) slipped += "Nothing slipped."
        return Review(worked, slipped, suggestion)
    }
}
