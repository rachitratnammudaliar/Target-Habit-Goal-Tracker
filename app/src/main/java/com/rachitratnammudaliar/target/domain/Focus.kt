package com.rachitratnammudaliar.target.domain

// Target 3.0: which life area and group a target belongs to, and the starting set of targets.

/** The area (Body, Routine, Study, Career, Faith, People) and the group inside it that a target belongs to. */
data class TargetMeta(val area: Area, val group: String)

object Metas {
    private fun clean(s: String) = s.replace('|', ' ').replace('\n', ' ').trim().take(40)

    fun encode(map: Map<Long, TargetMeta>): String =
        map.entries.sortedBy { it.key }.joinToString("\n") { "${it.key}|${it.value.area.name}|${clean(it.value.group)}" }

    fun decode(text: String): Map<Long, TargetMeta> = text.lines().mapNotNull { line ->
        val p = line.split('|', limit = 3)
        if (p.size < 3) return@mapNotNull null
        val id = p[0].toLongOrNull() ?: return@mapNotNull null
        val area = Area.entries.firstOrNull { it.name == p[1] } ?: return@mapNotNull null
        id to TargetMeta(area, p[2])
    }.toMap()
}

/** One target of the starting set. */
data class Seed(
    val name: String,
    val emoji: String,
    val area: Area,
    val group: String,
    val kind: Kind,
    val goalValue: Double = 1.0,
    val minValue: Double = 0.0,
    val unit: String = "",
    val days: Int = Days.ALL,
    val timeMinutes: Int = 0,
    val step: Double = 1.0,
    val health: HealthSource = HealthSource.NONE,
)

/** The targets agreed for 3.0. Lessons come from the timetable, and Hold the line has its own card. */
object DefaultTargets {
    private const val MON_TO_THU = 15
    private const val FRIDAY = 16

    val all: List<Seed> = listOf(
        // Body
        Seed("12,000 steps or 8 km", "👟", Area.BODY, "Move", Kind.AMOUNT, goalValue = 8.0, unit = "km", step = 1.0, health = HealthSource.MOVEMENT),
        Seed("Gym or bodyweight workout", "💪", Area.BODY, "Train", Kind.CHECK),
        Seed("Healthy food", "🥗", Area.BODY, "Eat", Kind.CHECK),
        // Routine: any time from 07:30 to 08:30 is on time
        Seed("Wake up between 07:30 and 08:30", "⏰", Area.ROUTINE, "Sleep", Kind.BY_TIME, timeMinutes = DailyRules.WAKE_TO),
        Seed("In bed by 23:30", "🌙", Area.ROUTINE, "Sleep", Kind.BY_TIME, timeMinutes = DailyRules.BED_BY),
        // Study: lessons are separate, these are self-study hours
        Seed("Self-study, 4 h (at least 3)", "📚", Area.STUDY, "Self-study", Kind.AMOUNT, goalValue = 4.0, minValue = 3.0, unit = "h", days = MON_TO_THU, step = 0.5),
        Seed("Self-study, Friday 6 h", "📚", Area.STUDY, "Self-study", Kind.AMOUNT, goalValue = 6.0, unit = "h", days = FRIDAY, step = 0.5),
        Seed("Self-study, weekend 2 h", "📚", Area.STUDY, "Self-study", Kind.AMOUNT, goalValue = 2.0, unit = "h", days = Days.WEEKEND, step = 0.5),
        Seed("Review today's notes, 15 min", "📝", Area.STUDY, "Notes", Kind.CHECK, days = Days.WEEKDAYS),
        // Career
        Seed("Work and outreach, 1 h", "💼", Area.CAREER, "Work and outreach", Kind.AMOUNT, goalValue = 1.0, unit = "h", days = Days.WEEKDAYS, step = 0.5),
        Seed("Work and outreach, 2 h", "💼", Area.CAREER, "Work and outreach", Kind.AMOUNT, goalValue = 2.0, unit = "h", days = Days.WEEKEND, step = 0.5),
        // Faith
        Seed("Morning prayer", "🙏", Area.FAITH, "Daily", Kind.CHECK),
        Seed("Night prayer", "🙏", Area.FAITH, "Daily", Kind.CHECK),
        Seed("Bible reading", "📖", Area.FAITH, "Daily", Kind.CHECK),
        // People
        Seed("Mom and Dad, 40 min", "📞", Area.PEOPLE, "Parents", Kind.AMOUNT, goalValue = DailyRules.PARENTS_MINUTES.toDouble(), unit = "min", step = 10.0),
        Seed("Call extra family", "👨‍👩‍👧", Area.PEOPLE, "Family", Kind.CHECK, days = Days.WEEKEND),
        Seed("Call Gayatri auntie", "☎️", Area.PEOPLE, "Family", Kind.CHECK, days = Days.WEEKEND),
    )
}

/** Counts for one area on one day: done out of due, with frozen targets left out. */
data class AreaCount(val done: Int, val due: Int) {
    val fraction: Float get() = if (due == 0) 0f else done.toFloat() / due
}

/**
 * The order a day is meant to run in: wake up first, then Faith, Body, Study, Career and People, and the
 * time target for bed last. Used for "Next up" and for the home screen capsule.
 */
object DaySequence {
    private val areaOrder = listOf(Area.FAITH, Area.BODY, Area.STUDY, Area.CAREER, Area.PEOPLE)
    private const val WAKE = 0
    private const val MIDDLE = 1
    private const val BED = 2

    /** Smaller comes first. [name] starting with "Night" goes just before bed. [timed] is a time-of-day target and [timeMinutes] is its time. */
    fun rank(timed: Boolean, timeMinutes: Int, area: Area?, name: String = ""): Int {
        if (!timed && name.startsWith("Night")) return 1900
        val slot = if (timed) (if (timeMinutes >= 18 * 60) BED else WAKE) else MIDDLE
        val inArea = areaOrder.indexOf(area).let { if (it < 0) areaOrder.size else it }
        return slot * 1000 + (if (slot == MIDDLE) inArea * 10 else timeMinutes / 10)
    }
}
