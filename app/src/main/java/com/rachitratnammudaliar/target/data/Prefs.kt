package com.rachitratnammudaliar.target.data

import android.content.Context
import com.rachitratnammudaliar.target.domain.Exams
import com.rachitratnammudaliar.target.domain.Metas
import com.rachitratnammudaliar.target.domain.Slip
import com.rachitratnammudaliar.target.domain.TargetMeta
import com.rachitratnammudaliar.target.domain.Slips
import com.rachitratnammudaliar.target.domain.Modes
import com.rachitratnammudaliar.target.domain.NotifySettings
import com.rachitratnammudaliar.target.domain.Vacations
import com.rachitratnammudaliar.target.ui.theme.ThemeMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.LocalDate

/** Small settings, kept in the app's private SharedPreferences (moved by device-to-device transfer only). */
class Prefs private constructor(context: Context) {
    private val sp = context.applicationContext.getSharedPreferences("target", Context.MODE_PRIVATE)

    private val _theme = MutableStateFlow(ThemeMode.entries.firstOrNull { it.name == sp.getString(THEME, null) } ?: ThemeMode.DARK)
    val theme: StateFlow<ThemeMode> = _theme.asStateFlow()

    fun setTheme(mode: ThemeMode) {
        sp.edit().putString(THEME, mode.name).apply()
        _theme.value = mode
    }

    private val _notify = MutableStateFlow(readNotify())
    /** Notification settings: summary, deadlines, backup reminder, quiet hours, daily cap. */
    val notify: StateFlow<NotifySettings> = _notify.asStateFlow()

    private fun readNotify() = NotifySettings(
        summaryOn = sp.getBoolean("summaryOn", false),
        summaryMinutes = sp.getInt("summaryMinutes", 21 * 60),
        deadlinesOn = sp.getBoolean("deadlinesOn", true),
        backupOn = sp.getBoolean("backupOn", true),
        quietStart = sp.getInt("quietStart", 23 * 60 + 30),
        quietEnd = sp.getInt("quietEnd", 7 * 60),
        dailyCap = sp.getInt("dailyCap", 10),
    )

    fun setNotify(n: NotifySettings) {
        sp.edit().putBoolean("summaryOn", n.summaryOn).putInt("summaryMinutes", n.summaryMinutes).putBoolean("deadlinesOn", n.deadlinesOn)
            .putBoolean("backupOn", n.backupOn).putInt("quietStart", n.quietStart).putInt("quietEnd", n.quietEnd).putInt("dailyCap", n.dailyCap).apply()
        _notify.value = n
    }

    /** The last time a backup was exported (epoch day), or null. */
    var lastExport: LocalDate?
        get() = sp.getLong("lastExport", Long.MIN_VALUE).takeIf { it != Long.MIN_VALUE }?.let { LocalDate.ofEpochDay(it) }
        set(v) { sp.edit().putLong("lastExport", v?.toEpochDay() ?: Long.MIN_VALUE).apply() }

    /** Notifications are handled up to this instant (millis), so none is shown twice. */
    var handledUntil: Long
        get() = sp.getLong("handledUntil", 0)
        set(v) { sp.edit().putLong("handledUntil", v).apply() }

    /** The notifications permission was asked for once (Android 13+); after that, the Reliability check helps. */
    /** The one-time "Start fresh?" question of app 2.5.0 has been answered. */
    var askedFreshStart: Boolean
        get() = sp.getBoolean("askedFreshStart", false)
        set(value) = sp.edit().putBoolean("askedFreshStart", value).apply()

    /** Daily yes/no answers for long-term goals. See Checkins. */
    var goalCheckins: String
        get() = sp.getString("goalCheckins", "") ?: ""
        set(value) = sp.edit().putString("goalCheckins", value).apply()

    /** Study timer: a notification after this many minutes; 0 = none. */
    var studyAlertMinutes: Int
        get() = sp.getInt("studyAlertMinutes", 0)
        set(v) { sp.edit().putInt("studyAlertMinutes", v).apply() }

    /** Goals the person asked not to be checked in on, as ids separated by commas. */
    var checkinOff: String
        get() = sp.getString("checkinOff", "") ?: ""
        set(v) { sp.edit().putString("checkinOff", v).apply() }

    private val _modes = MutableStateFlow(readModes())
    /** Exam prep, vacation and push mode (see Modes). */
    val modes: StateFlow<Modes> = _modes.asStateFlow()

    private fun readModes() = Modes(
        exams = Exams.decode(sp.getString("exams", "").orEmpty()),
        examMode = sp.getBoolean("examMode", false),
        vacationFrom = sp.getLong("vacFrom", 0L).takeIf { it > 0 }?.let { LocalDate.ofEpochDay(it) },
        vacationTo = sp.getLong("vacTo", 0L).takeIf { it > 0 }?.let { LocalDate.ofEpochDay(it) },
        vacationPlan = sp.getString("vacPlan", null)?.let { Vacations.decodePlan(it) } ?: Vacations.DEFAULT_PLAN,
        vacationDoneDay = sp.getLong("vacDoneDay", 0L).takeIf { it > 0 }?.let { LocalDate.ofEpochDay(it) },
        vacationDone = sp.getString("vacDone", "").orEmpty().split(',').mapNotNull { it.toIntOrNull() }.toSet(),
        pushOn = sp.getBoolean("pushOn", false),
        pushMust = sp.getString("pushMust", "").orEmpty().split(',').mapNotNull { it.toLongOrNull() }.toSet(),
        pushFromMinutes = sp.getInt("pushFrom", 17 * 60),
        pushEveryMinutes = sp.getInt("pushEvery", 30),
    )

    fun setModes(m: Modes) {
        sp.edit().putString("exams", Exams.encode(m.exams)).putBoolean("examMode", m.examMode)
            .putLong("vacFrom", m.vacationFrom?.toEpochDay() ?: 0L).putLong("vacTo", m.vacationTo?.toEpochDay() ?: 0L)
            .putString("vacPlan", Vacations.encodePlan(m.vacationPlan))
            .putLong("vacDoneDay", m.vacationDoneDay?.toEpochDay() ?: 0L).putString("vacDone", m.vacationDone.joinToString(","))
            .putBoolean("pushOn", m.pushOn).putString("pushMust", m.pushMust.joinToString(",")).putInt("pushFrom", m.pushFromMinutes).putInt("pushEvery", m.pushEveryMinutes)
            .apply()
        _modes.value = m
    }


    private val _slips = MutableStateFlow(Slips.decode(sp.getString("slips", "").orEmpty()))
    /** Slips of "Hold the line": a day counts as held unless one is logged. */
    val slips: StateFlow<List<Slip>> = _slips.asStateFlow()

    fun setSlips(list: List<Slip>) {
        sp.edit().putString("slips", Slips.encode(list)).apply()
        _slips.value = list
    }

    /** The first day "Hold the line" counts from (epoch day). Set the first time it is opened, so history starts fresh. */
    val holdStart: LocalDate = sp.getLong("holdStart", Long.MIN_VALUE).let { saved ->
        if (saved != Long.MIN_VALUE) LocalDate.ofEpochDay(saved)
        else LocalDate.now().also { sp.edit().putLong("holdStart", it.toEpochDay()).apply() }
    }

    /** Hold the line items the person switched off, as kind names separated by commas. */
    var holdOff: String
        get() = sp.getString("holdOff", "") ?: ""
        set(v) { sp.edit().putString("holdOff", v).apply() }

    private val _examFreezesWork = MutableStateFlow(sp.getBoolean("examFreezesWork", true))
    /** Exam mode freezes work and outreach. On by default; the person can turn it off. */
    val examFreezesWork: StateFlow<Boolean> = _examFreezesWork.asStateFlow()

    fun setExamFreezesWork(on: Boolean) {
        sp.edit().putBoolean("examFreezesWork", on).apply()
        _examFreezesWork.value = on
    }

    private val _metas = MutableStateFlow(Metas.decode(sp.getString("targetMeta", "").orEmpty()))
    /** Which area and group each target belongs to (Target 3.0). */
    val metas: StateFlow<Map<Long, TargetMeta>> = _metas.asStateFlow()

    fun setMetas(map: Map<Long, TargetMeta>) {
        sp.edit().putString("targetMeta", Metas.encode(map)).apply()
        _metas.value = map
    }

    /** The Focus tab opens first. Off only in tests, so they keep opening on Today. */
    var focusHome: Boolean
        get() = sp.getBoolean("focusHome", true)
        set(v) { sp.edit().putBoolean("focusHome", v).apply() }

    /** The quiet ongoing notification with today's progress. */
    var capsuleOn: Boolean
        get() = sp.getBoolean("capsuleOn", false)
        set(v) { sp.edit().putBoolean("capsuleOn", v).apply() }

    /** The 23:00 weekday check-in for Hold the line. */
    var holdCheckinOn: Boolean
        get() = sp.getBoolean("holdCheckinOn", true)
        set(v) { sp.edit().putBoolean("holdCheckinOn", v).apply() }

    /** Targets that vacation mode paused, as ids separated by commas, so ending it early can resume them. */
    var vacationPaused: String
        get() = sp.getString("vacPaused", "") ?: ""
        set(v) { sp.edit().putString("vacPaused", v).apply() }

    /** The Monday of the last week the one rest day from push mode was used (epoch day), or 0. */
    var pushRestWeek: Long
        get() = sp.getLong("pushRestWeek", 0L)
        set(v) { sp.edit().putLong("pushRestWeek", v).apply() }

    private val _routine = MutableStateFlow(com.rachitratnammudaliar.target.domain.RoutineConfigs.decode(sp.getString("routine", "").orEmpty()))
    /** The daily routine behind the home screen widget and the night check (Target 3.2). */
    val routine: StateFlow<com.rachitratnammudaliar.target.domain.RoutineConfig> = _routine.asStateFlow()

    fun setRoutine(c: com.rachitratnammudaliar.target.domain.RoutineConfig) {
        sp.edit().putString("routine", com.rachitratnammudaliar.target.domain.RoutineConfigs.encode(c)).apply()
        _routine.value = c
    }

    /** Routine steps skipped today from the widget, as "epochDay|STEP,STEP|classId,classId". Older days are forgotten. */
    fun skipped(day: LocalDate): Pair<Set<com.rachitratnammudaliar.target.domain.Step>, Set<Long>> {
        val p = sp.getString("routineSkips", "").orEmpty().split('|')
        if (p.size < 3 || p[0].toLongOrNull() != day.toEpochDay()) return emptySet<com.rachitratnammudaliar.target.domain.Step>() to emptySet()
        val steps = p[1].split(',').mapNotNull { n -> com.rachitratnammudaliar.target.domain.Step.entries.firstOrNull { it.name == n } }.toSet()
        return steps to p[2].split(',').mapNotNull { it.toLongOrNull() }.toSet()
    }

    fun skip(day: LocalDate, step: com.rachitratnammudaliar.target.domain.Step, classId: Long?) {
        val (steps, classes) = skipped(day)
        val s = if (classId != null) steps else steps + step
        val c = if (classId != null) classes + classId else classes
        sp.edit().putString("routineSkips", "${day.toEpochDay()}|${s.joinToString(",") { it.name }}|${c.joinToString(",")}").apply()
    }

    private val _widgetLook = MutableStateFlow(com.rachitratnammudaliar.target.domain.WidgetLook.decode(sp.getString("widgetLook", "").orEmpty()))
    /** Widget darkness and what the widgets show (3.3). */
    val widgetLook: StateFlow<com.rachitratnammudaliar.target.domain.WidgetLook> = _widgetLook.asStateFlow()

    fun setWidgetLook(w: com.rachitratnammudaliar.target.domain.WidgetLook) {
        sp.edit().putString("widgetLook", w.encode()).apply()
        _widgetLook.value = w
    }

    private val _homeLook = MutableStateFlow(com.rachitratnammudaliar.target.domain.HomeLook.decode(sp.getString("homeLook", "").orEmpty()))
    /** Focus cards, bottom tabs and the start tab (3.3). */
    val homeLook: StateFlow<com.rachitratnammudaliar.target.domain.HomeLook> = _homeLook.asStateFlow()

    fun setHomeLook(h: com.rachitratnammudaliar.target.domain.HomeLook) {
        sp.edit().putString("homeLook", h.encode()).apply()
        _homeLook.value = h
    }

    /** Routine steps put off from the widget's "Later": key (a step name, or "class:<id>") to the instant it comes back. Today only. */
    fun snoozed(day: LocalDate): Map<String, Long> {
        val p = sp.getString("routineSnooze", "").orEmpty().split('|')
        if (p.size < 2 || p[0].toLongOrNull() != day.toEpochDay()) return emptyMap()
        return p[1].split(',').mapNotNull { e -> e.split('@').takeIf { it.size == 2 }?.let { (k, v) -> v.toLongOrNull()?.let { k to it } } }.toMap()
    }

    fun snooze(day: LocalDate, key: String, until: Long) {
        val m = snoozed(day) + (key to until)
        sp.edit().putString("routineSnooze", "${day.toEpochDay()}|${m.entries.joinToString(",") { "${it.key}@${it.value}" }}").apply()
    }

    // --- Target 3.5: day plans ---

    private fun readPlans() = com.rachitratnammudaliar.target.domain.DayPlans(
        restDays = com.rachitratnammudaliar.target.domain.DayPlan.decodeDays(sp.getString("restDays", "").orEmpty()),
        focusDay = sp.getLong("focusDay", Long.MIN_VALUE).takeIf { it != Long.MIN_VALUE },
        focusIds = sp.getString("focusIds", "").orEmpty().split(',').mapNotNull { it.toLongOrNull() }.toSet(),
        examFrom = sp.getLong("examFrom", Long.MIN_VALUE).takeIf { it != Long.MIN_VALUE }?.let { LocalDate.ofEpochDay(it) },
        examTo = sp.getLong("examTo", Long.MIN_VALUE).takeIf { it != Long.MIN_VALUE }?.let { LocalDate.ofEpochDay(it) },
    )

    private val _plans = MutableStateFlow(readPlans())
    /** Rest days, today's focus picks and the exam focus window. */
    val plans: StateFlow<com.rachitratnammudaliar.target.domain.DayPlans> = _plans.asStateFlow()

    fun setPlans(p: com.rachitratnammudaliar.target.domain.DayPlans) {
        sp.edit()
            .putString("restDays", com.rachitratnammudaliar.target.domain.DayPlan.encodeDays(p.restDays))
            .putLong("focusDay", p.focusDay ?: Long.MIN_VALUE)
            .putString("focusIds", p.focusIds.joinToString(","))
            .putLong("examFrom", p.examFrom?.toEpochDay() ?: Long.MIN_VALUE)
            .putLong("examTo", p.examTo?.toEpochDay() ?: Long.MIN_VALUE)
            .apply()
        _plans.value = p
    }

    /** Why things were skipped, for Insights (last 8 weeks). */
    var skipLog: List<com.rachitratnammudaliar.target.domain.SkipNote>
        get() = com.rachitratnammudaliar.target.domain.DayPlan.decodeSkips(sp.getString("skipLog", "").orEmpty())
        set(v) { sp.edit().putString("skipLog", com.rachitratnammudaliar.target.domain.DayPlan.encodeSkips(v)).apply() }

    fun logSkip(note: com.rachitratnammudaliar.target.domain.SkipNote) {
        skipLog = com.rachitratnammudaliar.target.domain.DayPlan.trimSkips(skipLog + note, note.day)
    }

    /** Targets the day's plan skipped, so taking the plan back only undoes those: "epochDay|key|id,id". */
    fun planSkips(day: LocalDate): Pair<String, Set<Long>> {
        val p = sp.getString("planSkips", "").orEmpty().split('|')
        if (p.size < 3 || p[0].toLongOrNull() != day.toEpochDay()) return "" to emptySet()
        return p[1] to p[2].split(',').mapNotNull { it.toLongOrNull() }.toSet()
    }

    fun setPlanSkips(day: LocalDate, key: String, ids: Set<Long>) {
        sp.edit().putString("planSkips", "${day.toEpochDay()}|$key|${ids.joinToString(",")}").apply()
    }

    /** Mondly minutes already added to the Lithuanian target on a day: "epochDay|minutes". */
    fun mondlyAdded(day: LocalDate): Int {
        val p = sp.getString("mondlyAdded", "").orEmpty().split('|')
        return if (p.size == 2 && p[0].toLongOrNull() == day.toEpochDay()) p[1].toIntOrNull() ?: 0 else 0
    }

    fun setMondlyAdded(day: LocalDate, minutes: Int) {
        sp.edit().putString("mondlyAdded", "${day.toEpochDay()}|$minutes").apply()
    }

    /** The widget's Lithuanian timer (for a book or class), like the study timer; 0 = not running. */
    var lithuanianTimerStart: Long
        get() = sp.getLong("lithTimerStart", 0L)
        set(v) { sp.edit().putLong("lithTimerStart", v).apply() }

    /** 3.5's one-time setup ran: the family call at 20 minutes, Lithuanian, this term's rest days and exams. */
    var setup35: Boolean
        get() = sp.getBoolean("v35", false)
        set(v) { sp.edit().putBoolean("v35", v).apply() }

    /** Exam mode was switched by the exam focus window (on at the start, off after the end), once each. */
    var examWindowState: String
        get() = sp.getString("examWindowState", "").orEmpty()
        set(v) { sp.edit().putString("examWindowState", v).apply() }

    /** The widget's study timer started at this instant (millis); 0 = not running. */
    var studyTimerStart: Long
        get() = sp.getLong("studyTimerStart", 0L)
        set(v) { sp.edit().putLong("studyTimerStart", v).apply() }

    /** One-time questions: the day or week they were last asked (epoch day), and exams already asked about. */
    var askedSelfStudyDay: Long
        get() = sp.getLong("askedSelfStudy", 0L)
        set(v) { sp.edit().putLong("askedSelfStudy", v).apply() }
    var askedTimetableDay: Long
        get() = sp.getLong("askedTimetable", 0L)
        set(v) { sp.edit().putLong("askedTimetable", v).apply() }
    var askedExams: Set<String>
        get() = sp.getString("askedExams", "").orEmpty().lines().filter { it.isNotBlank() }.toSet()
        set(v) { sp.edit().putString("askedExams", v.joinToString("\n")).apply() }
    /** The day the night check notification was shown, and the morning bedtime was checked. */
    var nightCheckShownDay: Long
        get() = sp.getLong("nightCheckShown", 0L)
        set(v) { sp.edit().putLong("nightCheckShown", v).apply() }
    var sleepCheckedDay: Long
        get() = sp.getLong("sleepChecked", 0L)
        set(v) { sp.edit().putLong("sleepChecked", v).apply() }
    /** The battery question on Focus was answered or dismissed. */
    var batteryAsked: Boolean
        get() = sp.getBoolean("batteryAsked", false)
        set(v) { sp.edit().putBoolean("batteryAsked", v).apply() }

    var askedNotifications: Boolean
        get() = sp.getBoolean("askedNotifications", false)
        set(v) { sp.edit().putBoolean("askedNotifications", v).apply() }

    /** When the next alarm is set for (millis), and whether it's exact, for the Reliability check. */
    var nextAlarm: Long
        get() = sp.getLong("nextAlarm", 0)
        set(v) { sp.edit().putLong("nextAlarm", v).apply() }
    var nextAlarmExact: Boolean
        get() = sp.getBoolean("nextAlarmExact", false)
        set(v) { sp.edit().putBoolean("nextAlarmExact", v).apply() }

    /** How many notifications were shown today, for the daily cap. */
    fun sentOn(day: LocalDate): Int = if (sp.getLong("sentDay", -1) == day.toEpochDay()) sp.getInt("sentCount", 0) else 0
    fun countSent(day: LocalDate) {
        sp.edit().putLong("sentDay", day.toEpochDay()).putInt("sentCount", sentOn(day) + 1).apply()
    }

    /** Snoozed notifications: "KIND:refId:epochDay:atMillis", one per line. */
    var snoozes: List<String>
        get() = sp.getString("snoozes", "").orEmpty().lines().filter { it.isNotBlank() }
        set(v) { sp.edit().putString("snoozes", v.joinToString("\n")).apply() }

    /**
     * The day 2.0's rules began: the first day this version was opened. Earlier days keep their 1.x
     * meaning (a day left empty was missed); from this day on nothing is marked missed automatically.
     */
    val rulesFrom: LocalDate = sp.getLong(RULES_FROM, Long.MIN_VALUE).let { saved ->
        if (saved != Long.MIN_VALUE) LocalDate.ofEpochDay(saved)
        else LocalDate.now().also { sp.edit().putLong(RULES_FROM, it.toEpochDay()).apply() }
    }

    companion object {
        private const val THEME = "theme"
        private const val RULES_FROM = "rulesFrom"

        @Volatile private var instance: Prefs? = null
        fun get(context: Context): Prefs = instance ?: synchronized(this) { instance ?: Prefs(context).also { instance = it } }

        /** Tests only: start again from what's saved, with 2.0's rules beginning on [rulesFrom]. */
        @androidx.annotation.VisibleForTesting
        fun resetForTests(context: Context, rulesFrom: LocalDate) {
            context.getSharedPreferences("target", Context.MODE_PRIVATE).edit().clear().putLong(RULES_FROM, rulesFrom.toEpochDay()).putBoolean("askedFreshStart", true).putBoolean("focusHome", false).putBoolean("v35", true).commit()
            instance = null
        }
    }
}
