package com.rachitratnammudaliar.target.notify

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.rachitratnammudaliar.target.MainActivity
import com.rachitratnammudaliar.target.R
import com.rachitratnammudaliar.target.data.AppDatabase

/**
 * While the study timer runs, an ongoing notification shows the time (the system counts it, so no
 * background service is needed) with a Stop button. The start time is in the database, so a closed
 * or killed app loses nothing.
 */
object StudyNotice {
    private const val ID = 4242

    suspend fun refresh(context: Context) {
        val db = AppDatabase.get(context)
        val running = db.academic().runningSession()
        val nm = NotificationManagerCompat.from(context)
        if (running == null || !Notifier.allowed(context)) {
            nm.cancel(ID)
            return
        }
        val course = db.academic().courses().firstOrNull { it.id == running.courseId }?.name ?: "Study"
        val stop = PendingIntent.getBroadcast(
            context, ID, Intent(context, ActionReceiver::class.java).setAction(ActionReceiver.STOP_STUDY),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val open = PendingIntent.getActivity(
            context, ID, Intent(context, MainActivity::class.java).putExtra(MainActivity.EXTRA_SCREEN, "courses"),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = NotificationCompat.Builder(context, Notifier.STUDY)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Studying: $course")
            .setContentText("The time is saved to $course when you stop.")
            .setWhen(running.startMillis).setUsesChronometer(true).setShowWhen(true)
            .setOngoing(true).setOnlyAlertOnce(true).setContentIntent(open)
            .addAction(0, "Stop", stop)
            .build()
        try {
            nm.notify(ID, n)
        } catch (_: SecurityException) {
        }
    }
}
