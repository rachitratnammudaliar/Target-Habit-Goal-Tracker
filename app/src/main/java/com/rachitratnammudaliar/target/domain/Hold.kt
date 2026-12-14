package com.rachitratnammudaliar.target.domain

import java.time.DayOfWeek
import java.time.LocalDate

// Target 3.0: the "Hold the line" group, the life areas and the daily rules. Pure logic, tested on the JVM.

/** The six life areas of the radar, and the avoid group. */
enum class Area(val label: String, val color: Long) {
    BODY("Body", 0xFFD98C7E),
    ROUTINE("Routine", 0xFF7FA3C7),
    STUDY("Study", 0xFFA596D6),
    CAREER("Career", 0xFFD9B26B),
    FAITH("Faith", 0xFF86B99A),
    PEOPLE("People", 0xFFD98BA9),
    HOLD("Hold the line", 0xFFD9A15B),
}

/** Things to avoid. A day counts as held unless a slip is logged for it. */
enum class HoldKind(val label: String, val hint: String, val hasAmount: Boolean, val weekdaysOnly: Boolean = false) {
    SPEND("No impulse spending", "Log the amount when you slip", true),
    CLEAN("Stay clean", "A slip counts the whole day as failed", false),
    SCROLL("Doomscrolling", "Instagram, Snapchat, Facebook, Pinterest, Tinder, TikTok", false),
    JUNK("No junk food", "Weekdays only", false, weekdaysOnly = true),
    BED("No phone in bed late", "Phone down when you are in bed", false);

    companion object {
        fun fromName(name: String): HoldKind? = entries.firstOrNull { it.name == name }
    }
}

/** One slip: what, on which day, and for spending the amount in cents. */
data class Slip(val day: LocalDate, val kind: HoldKind, val cents: Long = 0, val note: String = "")

object Slips {
    private fun clean(s: String) = s.replace('|', ' ').replace('\n', ' ').trim().take(80)

    fun encode(list: List<Slip>): String =
        list.sortedBy { it.day }.joinToString("\n") { "${it.day.toEpochDay()}|${it.kind.name}|${it.cents}|${clean(it.note)}" }

    fun decode(text: String): List<Slip> = text.lines().mapNotNull { line ->
        val p = line.split('|', limit = 4)
        if (p.size < 3) return@mapNotNull null
        val day = p[0].toLongOrNull() ?: return@mapNotNull null
        val kind = HoldKind.fromName(p[1]) ?: return@mapNotNull null
        Slip(LocalDate.ofEpochDay(day), kind, p[2].toLongOrNull() ?: 0L, p.getOrElse(3) { "" })
    }.sortedBy { it.day }

    /** "12.50" or "12,5" to cents; null if it is not a positive amount. */
    fun parseCents(text: String): Long? {
        val v = text.trim().replace(',', '.').toDoubleOrNull() ?: return null
        if (v <= 0 || v > 100000) return null
        return Math.round(v * 100)
    }

    fun money(cents: Long): String = "€" + (cents / 100) + "." + (cents % 100).toString().padStart(2, '0')
}

object HoldRules {
    /** Scrolling: held up to this many minutes in total on a weekday, a slip after [WEEKDAY_SLIP]. */
    const val WEEKDAY_OK = 60
    const val WEEKDAY_SLIP = 90
    /** Weekends allow up to this many minutes in total, but less is better. */
    const val WEEKEND_OK = 180

    /** Whether [kind] applies on [day] at all. */
    fun applies(kind: HoldKind, day: LocalDate): Boolean =
        !(kind.weekdaysOnly && (day.dayOfWeek == DayOfWeek.SATURDAY || day.dayOfWeek == DayOfWeek.SUNDAY))

    fun slipped(slips: List<Slip>, kind: HoldKind, day: LocalDate): Boolean = slips.any { it.kind == kind && it.day == day }

    /** Held on [day]: it applies and nothing was logged. */
    fun held(slips: List<Slip>, kind: HoldKind, day: LocalDate): Boolean = applies(kind, day) && !slipped(slips, kind, day)

    /**
     * Days held in a row, counting back from [today] (today counts as held until a slip is logged).
     * Days it does not apply, and days before [start], neither add nor break it.
     */
    fun streak(slips: List<Slip>, kind: HoldKind, today: LocalDate, start: LocalDate): Int {
        var n = 0
        var d = today
        while (!d.isBefore(start)) {
            if (applies(kind, d)) {
                if (slipped(slips, kind, d)) return n
                n++
            }
            d = d.minusDays(1)
        }
        return n
    }

    /** The longest run of held days from [start] to [today]. */
    fun best(slips: List<Slip>, kind: HoldKind, today: LocalDate, start: LocalDate): Int {
        var best = 0
        var run = 0
        var d = start
        while (!d.isAfter(today)) {
            if (applies(kind, d)) {
                if (slipped(slips, kind, d)) run = 0 else { run++; best = maxOf(best, run) }
            }
            d = d.plusDays(1)
        }
        return best
    }

    /** Spent on impulse buying from [from] to [to], both included, in cents. */
    fun wasted(slips: List<Slip>, from: LocalDate, to: LocalDate): Long =
        slips.filter { it.kind == HoldKind.SPEND && !it.day.isBefore(from) && !it.day.isAfter(to) }.sumOf { it.cents }

    fun weekStart(day: LocalDate): LocalDate = day.minusDays((day.dayOfWeek.value - 1).toLong())

    fun wastedThisWeek(slips: List<Slip>, today: LocalDate): Long = wasted(slips, weekStart(today), today)

    fun wastedThisMonth(slips: List<Slip>, today: LocalDate): Long = wasted(slips, today.withDayOfMonth(1), today)

    /** Where scrolling time stands on [day]: fine, over the line, or a slip. */
    enum class Scroll { FINE, WARN, SLIP }

    fun scroll(minutes: Int, day: LocalDate): Scroll {
        val weekend = day.dayOfWeek == DayOfWeek.SATURDAY || day.dayOfWeek == DayOfWeek.SUNDAY
        return when {
            weekend -> if (minutes > WEEKEND_OK) Scroll.SLIP else Scroll.FINE
            minutes > WEEKDAY_SLIP -> Scroll.SLIP
            minutes > WEEKDAY_OK -> Scroll.WARN
            else -> Scroll.FINE
        }
    }

    /** The check-in at 23:00 asks on weekdays only. */
    const val CHECKIN_MINUTES = 23 * 60

    fun asksCheckin(day: LocalDate): Boolean = day.dayOfWeek != DayOfWeek.SATURDAY && day.dayOfWeek != DayOfWeek.SUNDAY

    /** The next day the 23:00 check-in comes: today if it is a weekday and 23:00 has not passed, otherwise the next weekday. */
    fun nextCheckinDay(today: LocalDate, nowMinutes: Int): LocalDate {
        var d = today
        if (!(asksCheckin(d) && nowMinutes < CHECKIN_MINUTES)) d = d.plusDays(1)
        while (!asksCheckin(d)) d = d.plusDays(1)
        return d
    }
}

/** What pauses in vacation or exam mode. A frozen target keeps its streak and is left out of the score. */
object Freeze {
    /** Lessons and their check-ins freeze on vacation. */
    fun lessons(m: Modes, day: LocalDate): Boolean = m.onVacation(day)

    /** Work and outreach freeze while exam mode is on, unless the person turned that off. */
    fun career(m: Modes, examFreezesWork: Boolean): Boolean = m.examMode && examFreezesWork

    fun careerNote(m: Modes, examFreezesWork: Boolean): String? =
        if (career(m, examFreezesWork)) "Frozen in exam mode · streak kept" else null
}

/** The daily amounts the rules ask for. */
object DailyRules {
    const val WAKE_FROM = 7 * 60 + 30
    const val WAKE_TO = 8 * 60 + 30
    const val BED_BY = 23 * 60 + 30
    const val STEPS = 12000
    const val KM = 8.0
    const val PARENTS_MINUTES = 40
    const val NOTES_MINUTES = 15

    /** On time when the wake time is anywhere from 07:30 to 08:30, every day. */
    fun wokeOnTime(minutes: Int): Boolean = minutes in WAKE_FROM..WAKE_TO

    /** Steps or distance, whichever is reached first. */
    fun bodyMoved(steps: Int, km: Double): Boolean = steps >= STEPS || km >= KM

    /** Self-study: the floor and the goal in minutes for [day]. Lessons are separate and not counted. */
    data class Study(val floorMinutes: Int, val goalMinutes: Int)

    fun study(day: LocalDate, hasLessons: Boolean, onVacation: Boolean): Study {
        val weekend = day.dayOfWeek == DayOfWeek.SATURDAY || day.dayOfWeek == DayOfWeek.SUNDAY
        return when {
            weekend -> Study(120, 120)
            onVacation -> Study(360, 360)
            hasLessons -> Study(180, 240)
            else -> Study(360, 360)
        }
    }

    /** Minutes of extra study carried into [today]: everything done above the goal on earlier days, no limit. */
    fun carried(goals: Map<LocalDate, Int>, done: Map<LocalDate, Int>, from: LocalDate, today: LocalDate): Int {
        var extra = 0
        var d = from
        while (d.isBefore(today)) {
            val goal = goals[d] ?: 0
            val got = done[d] ?: 0
            val over = got - goal
            if (over > 0) extra += over else extra = maxOf(0, extra + over)
            d = d.plusDays(1)
        }
        return extra
    }

    /** Work and outreach: 1 hour on weekdays, 2 hours on weekends. */
    fun careerMinutes(day: LocalDate): Int =
        if (day.dayOfWeek == DayOfWeek.SATURDAY || day.dayOfWeek == DayOfWeek.SUNDAY) 120 else 60
}

/** Kauno Kolegija's rounding: up to the next half point, so 9.1 shows 9.5 and 9.6 shows 10. */
object ScoreRound {
    fun up(score: Double): Double {
        if (score.isNaN()) return 0.0
        val v = Math.ceil(score * 2 - 1e-9) / 2
        return v.coerceIn(0.0, 10.0)
    }

    fun text(score: Double): String {
        val v = up(score)
        return if (v == Math.floor(v)) v.toInt().toString() else "%.1f".format(java.util.Locale.US, v)
    }
}

/** The words of the capsule notification and widget: progress first, then the one thing that matters most. */
object CapsuleText {
    /** "3 of 12", then "Exam in 21 days" in exam mode or "Vacation" on vacation. */
    fun title(done: Int, due: Int, m: Modes, today: LocalDate): String {
        val base = if (due == 0) "Nothing due" else "$done of $due"
        val next = if (m.examMode) Exams.upcoming(m.exams, today).firstOrNull() else null
        return when {
            next != null -> base + " · Exam " + Exams.whenText(Exams.daysLeft(next, today))
            m.onVacation(today) -> "$base · Vacation"
            else -> base
        }
    }

    /** The second line: the next exam's name in exam mode, otherwise the first open target. */
    fun detail(m: Modes, today: LocalDate, firstOpen: String?): String {
        val next = if (m.examMode) Exams.upcoming(m.exams, today).firstOrNull() else null
        return when {
            next != null -> next.name
            firstOpen != null -> "Next: $firstOpen"
            else -> "All done for today"
        }
    }
}
