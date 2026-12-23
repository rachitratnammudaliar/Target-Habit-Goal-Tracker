package com.rachitratnammudaliar.target.notify

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.rachitratnammudaliar.target.MainActivity
import com.rachitratnammudaliar.target.R
import com.rachitratnammudaliar.target.data.Prefs
import com.rachitratnammudaliar.target.domain.HoldRules
import com.rachitratnammudaliar.target.domain.Planner
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/**
 * The 23:00 check-in on weekdays: "Held the line?" with Held the line and I slipped. A day counts as held unless a slip
 * is logged, so Held the line only closes the notification; I slipped opens Today where the slip is logged.
 * One alarm at a time, set again after each one and after a restart (the main alarm calls [schedule]).
 */
object HoldCheckin {
    private const val REQUEST = 4247
    private const val NOTE = 4248

    private fun intent(context: Context): PendingIntent =
        PendingIntent.getBroadcast(context, REQUEST, Intent(context, HoldCheckinReceiver::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    fun schedule(context: Context) {
        val am = context.getSystemService(AlarmManager::class.java)
        am.cancel(intent(context))
        if (!Prefs.get(context).holdCheckinOn) return
        val now = LocalTime.now()
        val day = HoldRules.nextCheckinDay(LocalDate.now(), now.hour * 60 + now.minute)
        val at = Planner.instant(day, HoldRules.CHECKIN_MINUTES, ZoneId.systemDefault()).toEpochMilli()
        if (Alarms.canExact(context)) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, intent(context))
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, intent(context))
    }

    fun cancelNote(context: Context) = NotificationManagerCompat.from(context).cancel(NOTE)

    fun show(context: Context) {
        val prefs = Prefs.get(context)
        // Exam focus keeps only the basics: no Hold the line check-in until it ends.
        if (prefs.plans.value.inExam(LocalDate.now())) return
        if (prefs.holdCheckinOn && HoldRules.asksCheckin(LocalDate.now()) && Notifier.allowed(context)) {
            val held = PendingIntent.getBroadcast(
                context, REQUEST + 1, Intent(context, ActionReceiver::class.java).setAction(ActionReceiver.HOLD_HELD),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            val open = PendingIntent.getActivity(
                context, NOTE, Intent(context, MainActivity::class.java).putExtra(MainActivity.EXTRA_SCREEN, "today").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            val text = "Spending, scrolling, junk food, staying clean. If you slipped, say so now. Honest days make real streaks."
            val n = NotificationCompat.Builder(context, Notifier.HOLD)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle("Did you hold the line today?")
                .setContentText(text)
                .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                .setCategory(NotificationCompat.CATEGORY_REMINDER).setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true).setContentIntent(open)
                .addAction(0, "Held the line", held)
                .addAction(0, "I slipped", open)
                .build()
            try {
                NotificationManagerCompat.from(context).notify(NOTE, n)
            } catch (_: SecurityException) {
            }
        }
        schedule(context)
    }
}
