package com.rachitratnammudaliar.target.notify

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.rachitratnammudaliar.target.data.AppDatabase
import com.rachitratnammudaliar.target.data.DayActions
import com.rachitratnammudaliar.target.data.Prefs
import com.rachitratnammudaliar.target.domain.Event
import com.rachitratnammudaliar.target.domain.EventKind
import com.rachitratnammudaliar.target.domain.Status
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

private fun BroadcastReceiver.work(block: suspend () -> Unit) {
    val pending = goAsync()
    CoroutineScope(Dispatchers.IO).launch {
        try {
            block()
        } finally {
            pending.finish()
        }
    }
}

/** The alarm went off: show everything due since last time, then set the next alarm. */
class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = work {
        val prefs = Prefs.get(context)
        val now = Instant.now()
        val from = Instant.ofEpochMilli(prefs.handledUntil.coerceAtLeast(now.toEpochMilli() - 15 * 60_000L))
        val today = LocalDate.now()
        val due = Alarms.plan(context, from.minusMillis(1), days = 2).filter { !it.second.isAfter(now.plusSeconds(30)) }
        due.forEach { (e, _) -> Notifier.show(context, e, today, LocalTime.now()) }
        val shown = due.map { Alarms.snoozeLine(it.first, it.second) }.toSet()
        prefs.snoozes = prefs.snoozes.filter { it !in shown && (Alarms.parseSnooze(it)?.second?.isAfter(now) ?: false) }
        prefs.handledUntil = now.plusSeconds(30).toEpochMilli()
        Alarms.reschedule(context)
    }
}

/**
 * Restart, app update, clock or time zone change, or exact-alarm permission change: plan again from
 * wall-clock times in the current zone. Nothing missed while the phone was off is shown late.
 */
class RescheduleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = work {
        Prefs.get(context).handledUntil = System.currentTimeMillis()
        Alarms.reschedule(context)
    }
}

/** The study timer reminder went off: say so if the timer is still running. */
class StudyAlertReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = work { StudyAlert.show(context) }
}

/** The push mode nag went off: nag if a must-do target is still open, then plan the next one. */
class PushReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = work { PushAlarm.show(context) }
}

/** The 23:00 Hold the line check-in went off. */
class HoldCheckinReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = work { HoldCheckin.show(context) }
}

/** Buttons on notifications: Done, Yes, No, Skip, Snooze. */
class ActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = work {
        if (intent.action == HOLD_HELD) {
            HoldCheckin.cancelNote(context)
            return@work
        }
        if (intent.action == PUSH_REST) {
            PushAlarm.restDay(context)
            return@work
        }
        if (intent.action == PUSH_DONE) {
            val id = intent.getLongExtra(REF, -1)
            DayActions.mark(AppDatabase.get(context), id, LocalDate.now(), Status.DONE)
            PushAlarm.cancelNote(context)
            PushAlarm.schedule(context)
            return@work
        }
        if (intent.action == STOP_STUDY) {
            val a = AppDatabase.get(context).academic()
            a.runningSession()?.let { a.update(it.copy(endMillis = System.currentTimeMillis())) }
            StudyNotice.refresh(context)
            return@work
        }
        val kind = runCatching { EventKind.valueOf(intent.getStringExtra(KIND).orEmpty()) }.getOrNull() ?: return@work
        val e = Event(kind, intent.getLongExtra(REF, -1), LocalDate.ofEpochDay(intent.getLongExtra(DAY, LocalDate.now().toEpochDay())), -1)
        val db = AppDatabase.get(context)
        when (intent.action) {
            DONE -> DayActions.mark(db, e.refId, e.day, Status.DONE)
            YES -> DayActions.answerLesson(db, e.refId, e.day, true)
            NO -> DayActions.answerLesson(db, e.refId, e.day, false)
            SKIP -> DayActions.skipLesson(db, e.refId, e.day)
            SNOOZE -> {
                val prefs = Prefs.get(context)
                prefs.snoozes = prefs.snoozes + Alarms.snoozeLine(e, Instant.now().plusSeconds(15 * 60))
            }
        }
        Notifier.cancel(context, e)
        Alarms.reschedule(context)
    }

    companion object {
        const val DONE = "com.rachitratnammudaliar.target.DONE"
        const val YES = "com.rachitratnammudaliar.target.YES"
        const val NO = "com.rachitratnammudaliar.target.NO"
        const val SKIP = "com.rachitratnammudaliar.target.SKIP"
        const val SNOOZE = "com.rachitratnammudaliar.target.SNOOZE"
        const val STOP_STUDY = "com.rachitratnammudaliar.target.STOP_STUDY"
        const val HOLD_HELD = "com.rachitratnammudaliar.target.HOLD_HELD"
        const val PUSH_REST = "com.rachitratnammudaliar.target.PUSH_REST"
        const val PUSH_DONE = "com.rachitratnammudaliar.target.PUSH_DONE"
        const val KIND = "kind"
        const val REF = "ref"
        const val DAY = "day"
    }
}
