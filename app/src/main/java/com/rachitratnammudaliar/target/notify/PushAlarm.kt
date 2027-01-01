package com.rachitratnammudaliar.target.notify

import android.app.AlarmManager
import com.rachitratnammudaliar.target.domain.DayPlan
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.rachitratnammudaliar.target.MainActivity
import com.rachitratnammudaliar.target.R
import com.rachitratnammudaliar.target.data.AppDatabase
import com.rachitratnammudaliar.target.data.DayActions
import com.rachitratnammudaliar.target.data.Habit
import com.rachitratnammudaliar.target.data.Prefs
import com.rachitratnammudaliar.target.data.goal
import com.rachitratnammudaliar.target.data.toLog
import com.rachitratnammudaliar.target.domain.DayRules
import com.rachitratnammudaliar.target.domain.Planner
import com.rachitratnammudaliar.target.domain.PushRules
import com.rachitratnammudaliar.target.domain.Status
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/**
 * Push mode: until every must-do target of the day is done, a firm notification comes every few minutes
 * from the chosen time, outside quiet hours. One alarm at a time, set again after each nag, whenever settings
 * change and after a restart (the main alarm calls [schedule]).
 */
object PushAlarm {
    private const val REQUEST = 4245
    private const val NOTE = 4246

    private fun intent(context: Context): PendingIntent =
        PendingIntent.getBroadcast(context, REQUEST, Intent(context, PushReceiver::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    /** Sets the next nag, or cancels when push mode is off or nothing is chosen. */
    fun schedule(context: Context) {
        val am = context.getSystemService(AlarmManager::class.java)
        am.cancel(intent(context))
        val prefs = Prefs.get(context)
        val m = prefs.modes.value
        if (!m.pushOn || m.pushMust.isEmpty()) return
        val now = LocalTime.now()
        val (day, minutes) = PushRules.next(LocalDate.now(), now.hour * 60 + now.minute, m, prefs.notify.value)
        val at = Planner.instant(day, minutes, ZoneId.systemDefault()).toEpochMilli()
        if (Alarms.canExact(context)) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, intent(context))
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, intent(context))
    }

    fun cancelNote(context: Context) = NotificationManagerCompat.from(context).cancel(NOTE)

    /** Must-do targets that are due today and not done, skipped or paused. */
    private suspend fun openMustDos(context: Context, today: LocalDate): List<Habit> {
        val db = AppDatabase.get(context)
        val prefs = Prefs.get(context)
        val must = prefs.modes.value.pushMust
        val plans = prefs.plans.value
        val kind = DayPlan.kind(plans, today)
        val logs = db.dao().logs().groupBy { it.targetId }
        return db.dao().targets().filter { !it.archived && it.id in must && !DayPlan.setAside(kind, it.id, it.name, plans.focusIds) }.filter { t ->
            val l = logs[t.id].orEmpty().filter { it.epochDay == today.toEpochDay() }.map { it.toLog() }
            DayRules.state(t.goal(), l, today, today, prefs.rulesFrom).status == Status.PENDING
        }
    }

    suspend fun show(context: Context) {
        val prefs = Prefs.get(context)
        val today = LocalDate.now()
        val now = LocalTime.now()
        val minutes = now.hour * 60 + now.minute
        val pending = openMustDos(context, today)
        if (pending.isEmpty() || !PushRules.mayNag(minutes, prefs.modes.value, prefs.notify.value) || !Notifier.allowed(context)) {
            if (pending.isEmpty()) cancelNote(context)
            schedule(context)
            return
        }
        val first = pending.first()
        fun broadcast(action: String, code: Int) = PendingIntent.getBroadcast(
            context, code,
            Intent(context, ActionReceiver::class.java).setAction(action).putExtra(ActionReceiver.REF, first.id),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val open = PendingIntent.getActivity(
            context, NOTE, Intent(context, MainActivity::class.java).putExtra(MainActivity.EXTRA_SCREEN, "today"),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val names = pending.joinToString(", ") { "${it.emoji} ${it.name}" }
        val n = NotificationCompat.Builder(context, Notifier.PUSH)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(if (pending.size == 1) "Not done yet: $names" else "${pending.size} must-dos left: $names")
            .setContentText(PushRules.message(minutes))
            .setStyle(NotificationCompat.BigTextStyle().bigText(PushRules.message(minutes)))
            .setCategory(NotificationCompat.CATEGORY_REMINDER).setPriority(NotificationCompat.PRIORITY_HIGH)
            .setOnlyAlertOnce(false).setAutoCancel(true).setContentIntent(open)
            .addAction(0, "Done: ${first.name}", broadcast(ActionReceiver.PUSH_DONE, REQUEST + 1))
            .addAction(0, "Rest day (1 a week)", broadcast(ActionReceiver.PUSH_REST, REQUEST + 2))
            .build()
        try {
            NotificationManagerCompat.from(context).notify(NOTE, n)
        } catch (_: SecurityException) {
        }
        schedule(context)
    }

    /** One rest day a week: today's open must-dos are skipped, which never breaks a streak. A second one the same week is refused. */
    suspend fun restDay(context: Context) {
        val prefs = Prefs.get(context)
        val today = LocalDate.now()
        val monday = today.minusDays((today.dayOfWeek.value - 1).toLong()).toEpochDay()
        if (prefs.pushRestWeek == monday) {
            if (Notifier.allowed(context)) {
                val n = NotificationCompat.Builder(context, Notifier.PUSH).setSmallIcon(R.drawable.ic_notification)
                    .setContentTitle("No rest day left this week").setContentText("You used it already. Do the target now.").setAutoCancel(true).build()
                try {
                    NotificationManagerCompat.from(context).notify(NOTE, n)
                } catch (_: SecurityException) {
                }
            }
            return
        }
        val db = AppDatabase.get(context)
        openMustDos(context, today).forEach { DayActions.mark(db, it.id, today, Status.SKIPPED) }
        prefs.pushRestWeek = monday
        cancelNote(context)
        schedule(context)
    }
}
