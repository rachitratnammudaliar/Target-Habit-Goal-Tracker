package com.rachitratnammudaliar.target.notify

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.rachitratnammudaliar.target.MainActivity
import com.rachitratnammudaliar.target.R
import com.rachitratnammudaliar.target.data.AppDatabase

/** "Time is up": one reminder after the minutes chosen, set when the study timer starts and cancelled when it stops. */
object StudyAlert {
    private const val REQUEST = 4243
    private const val NOTE = 4244

    private fun intent(context: Context): PendingIntent =
        PendingIntent.getBroadcast(context, REQUEST, Intent(context, StudyAlertReceiver::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    fun schedule(context: Context, minutes: Int) {
        val am = context.getSystemService(AlarmManager::class.java)
        am.cancel(intent(context))
        if (minutes <= 0) return
        val at = System.currentTimeMillis() + minutes * 60_000L
        if (Alarms.canExact(context)) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, intent(context))
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, intent(context))
    }

    fun cancel(context: Context) {
        context.getSystemService(AlarmManager::class.java).cancel(intent(context))
        NotificationManagerCompat.from(context).cancel(NOTE)
    }

    /** Shown only if the timer is still running when the reminder fires. */
    suspend fun show(context: Context) {
        val db = AppDatabase.get(context)
        val running = db.academic().runningSession() ?: return
        if (!Notifier.allowed(context)) return
        val course = db.academic().courses().firstOrNull { it.id == running.courseId }?.name ?: "Study"
        val minutes = ((System.currentTimeMillis() - running.startMillis) / 60_000L).toInt().coerceAtLeast(1)
        val stop = PendingIntent.getBroadcast(
            context, NOTE, Intent(context, ActionReceiver::class.java).setAction(ActionReceiver.STOP_STUDY),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val open = PendingIntent.getActivity(
            context, NOTE, Intent(context, MainActivity::class.java).putExtra(MainActivity.EXTRA_SCREEN, "courses"),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = NotificationCompat.Builder(context, Notifier.STUDY_DONE)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Time is up: $minutes min of $course")
            .setContentText("Stop the timer to save it, or keep going.")
            .setAutoCancel(true).setContentIntent(open)
            .addAction(0, "Stop", stop)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(NOTE, n)
        } catch (_: SecurityException) {
        }
    }
}
