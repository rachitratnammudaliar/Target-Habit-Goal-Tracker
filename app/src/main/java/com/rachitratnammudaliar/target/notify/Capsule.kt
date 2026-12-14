package com.rachitratnammudaliar.target.notify

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.rachitratnammudaliar.target.MainActivity
import com.rachitratnammudaliar.target.R
import com.rachitratnammudaliar.target.data.Prefs
import com.rachitratnammudaliar.target.domain.CapsuleText
import com.rachitratnammudaliar.target.widget.TargetWidget
import java.time.LocalDate

/**
 * A quiet ongoing notification: how many targets are done today, and the next exam or the next open target.
 * It is redrawn when the app is left, when a target is ticked from the widget and whenever alarms are planned.
 */
object Capsule {
    private const val ID = 4249

    suspend fun refresh(context: Context) {
        val nm = NotificationManagerCompat.from(context)
        val prefs = Prefs.get(context)
        if (!prefs.capsuleOn || !Notifier.allowed(context)) {
            nm.cancel(ID)
            return
        }
        val today = LocalDate.now()
        val data = TargetWidget.load(context)
        val modes = prefs.modes.value
        val firstOpen = data.tiles.firstOrNull { !it.done }?.title
        val tap = PendingIntent.getActivity(
            context, ID, Intent(context, MainActivity::class.java).putExtra(MainActivity.EXTRA_SCREEN, "today").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = NotificationCompat.Builder(context, Notifier.CAPSULE)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(CapsuleText.title(data.done, data.due, modes, today))
            .setContentText(CapsuleText.detail(modes, today, firstOpen))
            .setOngoing(true).setOnlyAlertOnce(true).setSilent(true).setShowWhen(false)
            .setCategory(NotificationCompat.CATEGORY_STATUS).setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(tap)
            .build()
        try {
            nm.notify(ID, n)
        } catch (_: SecurityException) {
        }
    }
}
