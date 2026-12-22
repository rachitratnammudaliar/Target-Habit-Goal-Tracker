package com.rachitratnammudaliar.target.notify

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.rachitratnammudaliar.target.data.AppDatabase
import com.rachitratnammudaliar.target.data.Prefs
import com.rachitratnammudaliar.target.data.goal
import com.rachitratnammudaliar.target.data.pausedOn
import com.rachitratnammudaliar.target.domain.DeadlineSlot
import com.rachitratnammudaliar.target.domain.Event
import com.rachitratnammudaliar.target.domain.EventKind
import com.rachitratnammudaliar.target.domain.Goals
import com.rachitratnammudaliar.target.domain.LessonSlot
import com.rachitratnammudaliar.target.domain.Planner
import com.rachitratnammudaliar.target.domain.TargetSlot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * One alarm at a time: for the next thing to notify about. When it fires, everything due is shown and
 * the next alarm is set. It's recomputed whenever targets, lessons, deadlines or settings change, after
 * a restart, and after the time or time zone changes, from wall-clock times in the current zone.
 */
object Alarms {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun rescheduleAsync(context: Context) {
        val app = context.applicationContext
        scope.launch { runCatching { reschedule(app) } }
    }

    /** Everything planned from [after] on, snoozes included. */
    suspend fun plan(context: Context, after: Instant, zone: ZoneId = ZoneId.systemDefault(), days: Long = 8): List<Pair<Event, Instant>> {
        val db = AppDatabase.get(context)
        val prefs = Prefs.get(context)
        val targets = db.dao().targets().filter { !it.archived && it.notify && it.timed }.map { t ->
            val goal = t.goal()
            TargetSlot(t.id, if (goal.weekly) 0 else t.days, LocalDate.ofEpochDay(t.startDay), { d -> Goals.targetTime(goal, emptyList(), d) }, { d -> t.pausedOn(d) }, t.everyDays)
        }
        val lessons = db.academic().lessons().filter { !it.archived }.map { LessonSlot(it.id, it.weekday, it.startMinutes) }
        val today = after.atZone(zone).toLocalDate()
        val deadlines = db.academic().assessments().filter { it.deadlineDay != null && it.status == "NOT_STARTED" && it.deadlineDay >= today.toEpochDay() }
            .map { DeadlineSlot(it.id, LocalDate.ofEpochDay(it.deadlineDay!!)) }
        val modes = prefs.modes.value
        val planned = Planner.upcoming(after, zone, targets, lessons, deadlines, prefs.notify.value, days) { d -> !com.rachitratnammudaliar.target.domain.DayPlan.noClasses(modes, prefs.plans.value, d) }
        val snoozed = prefs.snoozes.mapNotNull { parseSnooze(it) }.filter { it.second.isAfter(after) }
        return (planned + snoozed).sortedBy { it.second }
    }

    fun snoozeLine(e: Event, at: Instant) = "${e.kind.name}:${e.refId}:${e.day.toEpochDay()}:${at.toEpochMilli()}"

    fun parseSnooze(line: String): Pair<Event, Instant>? = runCatching {
        val (k, id, day, at) = line.split(":")
        Event(EventKind.valueOf(k), id.toLong(), LocalDate.ofEpochDay(day.toLong()), -1) to Instant.ofEpochMilli(at.toLong())
    }.getOrNull()

    suspend fun reschedule(context: Context) {
        val prefs = Prefs.get(context)
        PushAlarm.schedule(context)
        HoldCheckin.schedule(context)
        runCatching { com.rachitratnammudaliar.target.routine.RoutineTick.schedule(context) }
        runCatching { Capsule.refresh(context) }
        val now = Instant.now()
        if (prefs.handledUntil == 0L || prefs.handledUntil > now.toEpochMilli() + 60_000) prefs.handledUntil = now.toEpochMilli()
        val next = plan(context, Instant.ofEpochMilli(maxOf(prefs.handledUntil, now.toEpochMilli() - 1))).firstOrNull()
        val am = context.getSystemService(AlarmManager::class.java)
        val pi = PendingIntent.getBroadcast(context, 1, Intent(context, AlarmReceiver::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        am.cancel(pi)
        if (next == null) {
            prefs.nextAlarm = 0
            return
        }
        val at = next.second.toEpochMilli()
        val exact = canExact(context)
        if (exact) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi) else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        prefs.nextAlarm = at
        prefs.nextAlarmExact = exact
    }

    /** Android 12+ needs permission for exact alarms; without it alarms may come a few minutes late. */
    fun canExact(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S || context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()
}
