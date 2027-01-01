package com.rachitratnammudaliar.target.notify

import android.Manifest
import com.rachitratnammudaliar.target.domain.DayPlan
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.rachitratnammudaliar.target.MainActivity
import com.rachitratnammudaliar.target.R
import com.rachitratnammudaliar.target.data.AppDatabase
import com.rachitratnammudaliar.target.data.Prefs
import com.rachitratnammudaliar.target.data.goal
import com.rachitratnammudaliar.target.data.toLog
import com.rachitratnammudaliar.target.domain.DayRules
import com.rachitratnammudaliar.target.domain.Event
import com.rachitratnammudaliar.target.domain.EventKind
import com.rachitratnammudaliar.target.domain.Goals
import com.rachitratnammudaliar.target.domain.Planner
import com.rachitratnammudaliar.target.domain.Status
import com.rachitratnammudaliar.target.domain.Times
import java.time.LocalDate
import java.time.LocalTime

/** Builds and shows notifications. Every check is made again when it fires, so nothing stale is shown. */
object Notifier {
    const val TARGETS = "targets"
    const val LESSONS = "lessons"
    const val DEADLINES = "deadlines"
    const val SUMMARY = "summary"
    const val BACKUP = "backup"
    const val STUDY = "study"
    const val STUDY_DONE = "study_done"
    const val PUSH = "push"
    const val HOLD = "hold"
    const val CAPSULE = "capsule"
    const val ROUTINE = "routine"

    fun channels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(NotificationManager::class.java)
        listOf(
            NotificationChannel(TARGETS, "Targets at their time", NotificationManager.IMPORTANCE_DEFAULT),
            NotificationChannel(LESSONS, "Are you at the lesson?", NotificationManager.IMPORTANCE_HIGH),
            NotificationChannel(DEADLINES, "Deadlines a day before", NotificationManager.IMPORTANCE_DEFAULT),
            NotificationChannel(SUMMARY, "Evening summary", NotificationManager.IMPORTANCE_LOW),
            NotificationChannel(BACKUP, "Monthly backup reminder", NotificationManager.IMPORTANCE_LOW),
            NotificationChannel(STUDY, "Study timer", NotificationManager.IMPORTANCE_LOW),
            NotificationChannel(STUDY_DONE, "Study time is up", NotificationManager.IMPORTANCE_DEFAULT),
            NotificationChannel(PUSH, "Push mode: must-do targets", NotificationManager.IMPORTANCE_HIGH),
            NotificationChannel(HOLD, "Hold the line check-in", NotificationManager.IMPORTANCE_HIGH),
            NotificationChannel(CAPSULE, "Capsule: today at a glance", NotificationManager.IMPORTANCE_LOW),
            NotificationChannel(ROUTINE, "Routine: night check and questions", NotificationManager.IMPORTANCE_DEFAULT),
        ).forEach { nm.createNotificationChannel(it) }
    }

    fun allowed(context: Context): Boolean =
        (Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) &&
            NotificationManagerCompat.from(context).areNotificationsEnabled()

    fun id(e: Event): Int = (e.kind.ordinal * 1_000_003 + e.refId.toInt() * 31 + e.day.toEpochDay().toInt()).let { if (it == 0) 1 else it }

    private fun open(context: Context, screen: String = "today"): PendingIntent =
        PendingIntent.getActivity(
            context, screen.hashCode(),
            Intent(context, MainActivity::class.java).putExtra(MainActivity.EXTRA_SCREEN, screen).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

    private fun action(context: Context, act: String, e: Event): PendingIntent =
        PendingIntent.getBroadcast(
            context, (act + id(e)).hashCode(),
            Intent(context, ActionReceiver::class.java).setAction(act)
                .putExtra(ActionReceiver.KIND, e.kind.name).putExtra(ActionReceiver.REF, e.refId).putExtra(ActionReceiver.DAY, e.day.toEpochDay()),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

    /** Builds the notification for [e], or null if it no longer applies (already done, answered, deleted). */
    suspend fun build(context: Context, e: Event, today: LocalDate): NotificationCompat.Builder? {
        val db = AppDatabase.get(context)
        val prefs = Prefs.get(context)
        fun base(channel: String) = NotificationCompat.Builder(context, channel).setSmallIcon(R.drawable.ic_notification).setAutoCancel(true).setContentIntent(open(context))
        return when (e.kind) {
            EventKind.TARGET -> {
                val t = db.dao().target(e.refId)?.takeIf { !it.archived } ?: return null
                val plans = prefs.plans.value
                if (DayPlan.setAside(DayPlan.kind(plans, e.day), t.id, t.name, plans.focusIds)) return null
                val logs = db.dao().logs().filter { it.targetId == t.id && it.epochDay == e.day.toEpochDay() }.map { it.toLog() }
                if (DayRules.state(t.goal(), logs, e.day, today, prefs.rulesFrom).status != Status.PENDING) return null
                base(TARGETS).setContentTitle("${t.emoji} ${t.name}")
                    .setContentText(Goals.goalText(t.goal(), t.unit).let { if (t.timed) "$it · ${Times.format(Goals.targetTime(t.goal(), logs, e.day))}" else it })
                    .addAction(0, "Done", action(context, ActionReceiver.DONE, e))
                    .addAction(0, "Snooze 15 min", action(context, ActionReceiver.SNOOZE, e))
            }
            EventKind.LESSON -> {
                val l = db.academic().lesson(e.refId)?.takeIf { !it.archived } ?: return null
                // An alarm set before exam focus, a rest day or a vacation began must not ask about a class.
                if (com.rachitratnammudaliar.target.domain.DayPlan.noClasses(prefs.modes.value, prefs.plans.value, e.day)) return null
                if (db.academic().lessonMarks().any { it.lessonId == l.id && it.epochDay == e.day.toEpochDay() }) return null
                base(LESSONS).setContentTitle("Are you at the lesson?")
                    .setContentText(listOf(l.title, Times.format(l.startMinutes), l.place).filter { it.isNotBlank() }.joinToString(" · "))
                    .setCategory(NotificationCompat.CATEGORY_REMINDER)
                    .addAction(0, "Yes", action(context, ActionReceiver.YES, e))
                    .addAction(0, "No", action(context, ActionReceiver.NO, e))
                    .addAction(0, "Skip", action(context, ActionReceiver.SKIP, e))
                    .addAction(0, "Snooze 15 min", action(context, ActionReceiver.SNOOZE, e))
            }
            EventKind.DEADLINE -> {
                val a = db.academic().assessments().firstOrNull { it.id == e.refId } ?: return null
                if (a.status != "NOT_STARTED") return null
                val course = db.academic().courses().firstOrNull { it.id == a.courseId }?.name.orEmpty()
                base(DEADLINES).setContentTitle("Due tomorrow: ${a.name}").setContentText(listOf(a.details, course).filter { it.isNotBlank() }.joinToString(" · ").ifBlank { "Deadline tomorrow" })
                    .setContentIntent(open(context, "courses"))
            }
            EventKind.SUMMARY -> {
                val state = db.dao().targets().filter { !it.archived }
                val plans = prefs.plans.value
                if (DayPlan.setAside(DayPlan.kind(plans, e.day), t.id, t.name, plans.focusIds)) return null
                val logs = db.dao().logs().groupBy { it.targetId }
                val goals = state.map { it.goal() to logs[it.id].orEmpty().map { l -> l.toLog() }.groupBy { l -> l.date } }
                val score = DayRules.dayScore(goals, e.day, today, prefs.rulesFrom)
                if (score.due == 0) return null
                base(SUMMARY).setContentTitle(if (score.perfect) "Perfect day" else "Today: ${score.done} of ${score.due} done")
                    .setContentText(if (score.perfect) "Every target is done." else "${score.due - score.done} still open. Mark them before bed, or tomorrow from To mark.")
            }
            EventKind.BACKUP -> {
                val last = prefs.lastExport
                if (last != null && last.isAfter(today.minusDays(25))) return null
                base(BACKUP).setContentTitle("Time for a backup").setContentText("Export a backup file in Settings, so your data is safe if this phone is lost.")
                    .setContentIntent(open(context, "settings"))
            }
        }
    }

    /** Shows [e] if allowed (quiet hours, the daily cap). Returns whether it was shown. */
    suspend fun show(context: Context, e: Event, today: LocalDate, now: LocalTime): Boolean {
        if (!allowed(context)) return false
        val prefs = Prefs.get(context)
        if (Planner.decide(now.hour * 60 + now.minute, prefs.sentOn(today), prefs.notify.value) != Planner.Decision.SEND) return false
        val b = build(context, e, today) ?: return false
        return try {
            NotificationManagerCompat.from(context).notify(id(e), b.build())
            prefs.countSent(today)
            true
        } catch (_: SecurityException) {
            false
        }
    }

    fun cancel(context: Context, e: Event) = NotificationManagerCompat.from(context).cancel(id(e))
}
