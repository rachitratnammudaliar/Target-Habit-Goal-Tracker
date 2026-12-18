package com.rachitratnammudaliar.target.routine

import android.app.AlarmManager
import android.app.PendingIntent
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.rachitratnammudaliar.target.MainActivity
import com.rachitratnammudaliar.target.R
import com.rachitratnammudaliar.target.data.AppDatabase
import com.rachitratnammudaliar.target.data.DayActions
import com.rachitratnammudaliar.target.data.Prefs
import com.rachitratnammudaliar.target.data.kindValue
import com.rachitratnammudaliar.target.domain.Kind
import com.rachitratnammudaliar.target.domain.PhoneUse
import com.rachitratnammudaliar.target.domain.Planner
import com.rachitratnammudaliar.target.domain.Routine
import com.rachitratnammudaliar.target.domain.RoutineAsks
import com.rachitratnammudaliar.target.domain.RoutineNow
import com.rachitratnammudaliar.target.domain.Status
import com.rachitratnammudaliar.target.domain.Step
import com.rachitratnammudaliar.target.notify.Alarms
import com.rachitratnammudaliar.target.notify.Notifier
import com.rachitratnammudaliar.target.notify.Usage
import com.rachitratnammudaliar.target.ui.TargetState
import com.rachitratnammudaliar.target.widget.TargetWidget
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * The routine's clock: wakes at the next moment the widget should change (a class, the evening, the night
 * check) and at least every 30 minutes in the day. Each time it ticks wake-up and bedtime from phone use,
 * asks the routine's one-time questions, shows the night check, and redraws the widgets.
 */
object RoutineTick {
    private const val REQUEST = 5301
    const val NIGHT_NOTE = 5302
    private const val SLEEP_NOTE = 5303
    private const val STUDY_NOTE = 5304
    private const val TIMETABLE_NOTE = 5305
    private const val EXAM_NOTE = 5306
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private fun pending(context: Context) =
        PendingIntent.getBroadcast(context, REQUEST, Intent(context, RoutineTickReceiver::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    /** Checks now (app opened, a tap) without waiting for the alarm. */
    fun checkAsync(context: Context) {
        val app = context.applicationContext
        scope.launch { runCatching { tick(app) } }
    }

    suspend fun schedule(context: Context) {
        val zone = ZoneId.systemDefault()
        val snap = RoutineRepo.load(context)
        val nowMin = RoutineRepo.minutesNow()
        val today = LocalDate.now()
        val cfg = snap.config
        val candidates = mutableListOf<Instant>()
        Routine.nextChange(snap.input.copy(now = nowMin), cfg)?.takeIf { snap.input.day == today }?.let { candidates += Planner.instant(today, it, zone) }
        // Tomorrow's wake-up check, and today's if it hasn't come yet.
        candidates += Planner.instant(today.plusDays(1), cfg.wakeAfter, zone)
        if (nowMin < cfg.wakeAfter) candidates += Planner.instant(today, cfg.wakeAfter, zone)
        if (nowMin < 9 * 60) candidates += Planner.instant(today, 9 * 60, zone)
        if (nowMin < 18 * 60) candidates += Planner.instant(today, 18 * 60, zone)
        // A step put off with "Later" comes back on time.
        Prefs.get(context).snoozed(snap.input.day).values.filter { it > System.currentTimeMillis() }.minOrNull()?.let { candidates += Instant.ofEpochMilli(it + 1000) }
        // Keep the widget fresh in the day (the study timer, a wake-up not seen yet).
        if (nowMin in cfg.wakeAfter until cfg.nightCheckAt) candidates += Instant.now().plusSeconds(30 * 60)
        val at = candidates.filter { it.isAfter(Instant.now()) }.minOrNull()?.toEpochMilli() ?: return
        val am = context.getSystemService(AlarmManager::class.java)
        am.cancel(pending(context))
        if (Alarms.canExact(context)) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending(context))
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending(context))
    }

    suspend fun tick(context: Context) {
        runCatching { checkWake(context) }
        runCatching { checkSleep(context) }
        runCatching { asks(context) }
        runCatching { nightCheck(context) }
        TargetWidget.refresh(context)
        schedule(context)
    }

    // --- Phone use ---

    private fun events(context: Context, from: Long, to: Long, types: Set<Int>): List<Pair<Long, Int>> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P || !Usage.allowed(context) || to <= from) return emptyList()
        val manager = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager ?: return emptyList()
        val list = mutableListOf<Pair<Long, Int>>()
        val q = manager.queryEvents(from, to)
        val e = UsageEvents.Event()
        while (q.hasNextEvent()) {
            q.getNextEvent(e)
            if (e.eventType in types) list += e.timeStamp to e.eventType
        }
        return list
    }

    private const val SCREEN_ON = 15
    private const val SCREEN_OFF = 16
    private const val UNLOCKED = 18

    /** Wake-up: the first unlock after the wake-up time (07:00), saved as the wake-up target's time. */
    suspend fun checkWake(context: Context) {
        val prefs = Prefs.get(context)
        val cfg = prefs.routine.value
        val today = LocalDate.now()
        val nowMin = RoutineRepo.minutesNow()
        if (nowMin < cfg.wakeAfter || nowMin >= 16 * 60) return
        val snap = RoutineRepo.load(context)
        if (snap.input.day != today) return
        val db = AppDatabase.get(context)
        val state = TargetState(db.dao().targets(), db.dao().logs(), prefs.rulesFrom)
        val wake = snap.targets[Step.WAKE].orEmpty().filter { it.kindValue() == Kind.BY_TIME && state.dayState(it, today, today).status == Status.PENDING }
        if (wake.isEmpty()) return
        val zone = ZoneId.systemDefault()
        val from = Planner.instant(today, cfg.wakeAfter, zone).toEpochMilli()
        val found = events(context, from, System.currentTimeMillis(), setOf(UNLOCKED, SCREEN_ON))
        val at = PhoneUse.wakeAt(found.filter { it.second == UNLOCKED }.map { it.first }, from)
            ?: PhoneUse.wakeAt(found.map { it.first }, from) ?: return
        val time = Instant.ofEpochMilli(at).atZone(zone).toLocalTime()
        wake.forEach { DayActions.logTime(db, it, today, time.hour * 60 + time.minute) }
    }

    /** Bedtime, checked in the morning: phone use after bedtime adding up to more than 5 minutes makes it late. */
    suspend fun checkSleep(context: Context) {
        val prefs = Prefs.get(context)
        val cfg = prefs.routine.value
        val today = LocalDate.now()
        if (RoutineRepo.minutesNow() < cfg.wakeAfter || prefs.sleepCheckedDay == today.toEpochDay()) return
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P || !Usage.allowed(context)) return
        val yesterday = today.minusDays(1)
        val db = AppDatabase.get(context)
        val state = TargetState(db.dao().targets(), db.dao().logs(), prefs.rulesFrom)
        val bed = state.dueOn(yesterday, today).filter { Step.ofTarget(it.name) == Step.SLEEP && it.kindValue() == Kind.BY_TIME && state.dayState(it, yesterday, today).status == Status.PENDING }
        prefs.sleepCheckedDay = today.toEpochDay()
        if (bed.isEmpty()) return
        val zone = ZoneId.systemDefault()
        bed.forEach { t ->
            val bedAt = Planner.instant(yesterday, t.timeMinutes, zone).toEpochMilli()
            val end = Planner.instant(today, 5 * 60, zone).toEpochMilli()
            val raw = events(context, bedAt - 6 * 3_600_000L, end, setOf(SCREEN_ON, SCREEN_OFF)).map { it.first to (it.second == SCREEN_ON) }
            val night = PhoneUse.night(PhoneUse.sessions(raw, end), bedAt, end)
            if (PhoneUse.late(night) && night.lastUseEnd != null) {
                val last = Instant.ofEpochMilli(night.lastUseEnd!!).atZone(zone)
                DayActions.logTime(db, t, last.toLocalDate(), last.hour * 60 + last.minute)
                note(
                    context, SLEEP_NOTE, "Bedtime was late",
                    "Your phone was in use until ${last.toLocalTime().format(DateTimeFormatter.ofPattern("HH:mm"))}. If that's wrong, fix it in Target.",
                    open(context, "today"),
                )
            } else {
                DayActions.logTime(db, t, yesterday, t.timeMinutes % (24 * 60))
            }
        }
    }

    // --- Questions and the night check ---

    private suspend fun asks(context: Context) {
        val prefs = Prefs.get(context)
        val today = LocalDate.now()
        val nowMin = RoutineRepo.minutesNow()
        val snap = RoutineRepo.load(context)
        if (snap.input.day != today) return
        if (RoutineAsks.askSelfStudy(today, nowMin, snap.input.classes.isNotEmpty(), snap.input.vacation, snap.input.studyMinutes, prefs.askedSelfStudyDay)) {
            prefs.askedSelfStudyDay = today.toEpochDay()
            note(
                context, STUDY_NOTE, "📚 No lessons today: self-study day",
                "Goal: ${Routine.hours(snap.studyGoal)}. Start the timer when you begin.", open(context, "today"),
                "Start studying" to action(context, RoutineActionReceiver.START_STUDY, STUDY_NOTE),
            )
        }
        if (RoutineAsks.askTimetable(today, nowMin, prefs.askedTimetableDay)) {
            prefs.askedTimetableDay = today.toEpochDay()
            note(
                context, TIMETABLE_NOTE, "Same timetable this week?",
                "Class times change some weeks. Check it so the widget shows the right classes.", open(context, "timetable"),
                "Yes, same" to action(context, RoutineActionReceiver.DISMISS, TIMETABLE_NOTE),
                "Edit" to open(context, "timetable"),
            )
        }
        val modes = prefs.modes.value
        RoutineAsks.examToAsk(modes.exams, today, modes.examMode, prefs.askedExams)?.let { exam ->
            prefs.askedExams = prefs.askedExams + RoutineAsks.key(exam)
            val dayText = exam.day.format(DateTimeFormatter.ofPattern("EEE d MMM"))
            note(
                context, EXAM_NOTE, "Switch to exam prep?",
                "${exam.name} is on $dayText. Exam prep puts revision first and raises your study goal.", open(context, "today"),
                "Yes, switch" to action(context, RoutineActionReceiver.EXAM_ON, EXAM_NOTE),
                "Not now" to action(context, RoutineActionReceiver.DISMISS, EXAM_NOTE),
            )
        }
    }

    internal suspend fun nightCheck(context: Context) {
        val prefs = Prefs.get(context)
        val snap = RoutineRepo.load(context)
        if (snap.now != RoutineNow.NightCheck) return
        val day = snap.input.day.toEpochDay()
        if (prefs.nightCheckShownDay == day || snap.openCount == 0) return
        prefs.nightCheckShownDay = day
        val openIt = PendingIntent.getActivity(
            context, NIGHT_NOTE, Intent(context, NightCheckActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val rest = snap.input.kind == com.rachitratnammudaliar.target.domain.DayKind.REST
        note(
            context, NIGHT_NOTE, "🌙 Night check · ${snap.openCount} left",
            if (rest) "Rest day: did you pray and call home? A few seconds." else "Swipe through what you haven't marked today. About a minute.", openIt,
        )
    }

    // --- Notifications ---

    private fun open(context: Context, screen: String): PendingIntent = PendingIntent.getActivity(
        context, ("routine$screen").hashCode(),
        Intent(context, MainActivity::class.java).putExtra(MainActivity.EXTRA_SCREEN, screen).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun action(context: Context, act: String, note: Int): PendingIntent = PendingIntent.getBroadcast(
        context, (act + note).hashCode(),
        Intent(context, RoutineActionReceiver::class.java).setAction(act).putExtra(RoutineActionReceiver.NOTE, note),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun note(context: Context, id: Int, title: String, text: String, tap: PendingIntent, vararg actions: Pair<String, PendingIntent>) {
        if (!Notifier.allowed(context)) return
        val b = NotificationCompat.Builder(context, Notifier.ROUTINE)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title).setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setAutoCancel(true).setContentIntent(tap)
        actions.forEach { (label, pi) -> b.addAction(0, label, pi) }
        try {
            NotificationManagerCompat.from(context).notify(id, b.build())
        } catch (_: SecurityException) {
        }
    }

    fun cancel(context: Context, id: Int) = NotificationManagerCompat.from(context).cancel(id)
}

class RoutineTickReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                RoutineTick.tick(context.applicationContext)
            } finally {
                pending.finish()
            }
        }
    }
}

/** Buttons on the routine's notifications. */
class RoutineActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        val app = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            try {
                when (intent.action) {
                    START_STUDY -> if (Prefs.get(app).studyTimerStart == 0L) RoutineRepo.toggleStudy(app)
                    EXAM_ON -> Prefs.get(app).let { it.setModes(it.modes.value.copy(examMode = true)) }
                }
                RoutineTick.cancel(app, intent.getIntExtra(NOTE, 0))
                TargetWidget.refresh(app)
                Alarms.reschedule(app)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val START_STUDY = "com.rachitratnammudaliar.target.routine.START_STUDY"
        const val EXAM_ON = "com.rachitratnammudaliar.target.routine.EXAM_ON"
        const val DISMISS = "com.rachitratnammudaliar.target.routine.DISMISS"
        const val NOTE = "note"
    }
}
