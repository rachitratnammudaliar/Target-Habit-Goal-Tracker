package com.rachitratnammudaliar.target.lab

import android.app.Activity
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.rachitratnammudaliar.target.widget.CapsuleWidgetReceiver
import com.rachitratnammudaliar.target.widget.RoutineWidgetReceiver
import com.rachitratnammudaliar.target.widget.TargetWidget
import com.rachitratnammudaliar.target.widget.TargetWidgetReceiver

/**
 * Debug builds only. A stand-in home screen: a busy, sunset-coloured background with the Target widgets on it,
 * hosted for real, so the emulator check before a release can see, tap and screenshot them like on a phone.
 * Needs `adb shell appwidget grantbind --package <app>` first.
 */
class WidgetLabActivity : Activity() {
    private lateinit var host: AppWidgetHost

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (intent.getBooleanExtra("lab.seed", false)) seedRealWeek()
        host = AppWidgetHost(this, HOST_ID)
        host.appWidgetIds.forEach { host.deleteAppWidgetId(it) }
        val manager = AppWidgetManager.getInstance(this)
        val root = FrameLayout(this).apply {
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(0xFFF2A65A.toInt(), 0xFFE07B5B.toInt(), 0xFF7A4E7E.toInt(), 0xFF2E5E4E.toInt(), 0xFFE8C77A.toInt()),
            )
        }
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(48), dp(16), dp(16))
        }
        fun add(receiver: Class<*>, w: Int, h: Int) {
            val id = host.allocateAppWidgetId()
            if (!manager.bindAppWidgetIdIfAllowed(id, ComponentName(this, receiver))) {
                column.addView(TextView(this).apply { text = "Not allowed to place ${receiver.simpleName}" })
                return
            }
            val view = host.createView(applicationContext, id, manager.getAppWidgetInfo(id))
            @Suppress("DEPRECATION")
            view.updateAppWidgetSize(Bundle(), w, h, w, h)
            column.addView(view, LinearLayout.LayoutParams(dp(w), dp(h)).apply { bottomMargin = dp(16) })
        }
        add(RoutineWidgetReceiver::class.java, 180, 180)
        add(CapsuleWidgetReceiver::class.java, 180, 80)
        add(TargetWidgetReceiver::class.java, 360, 220)
        root.addView(column)
        setContentView(root)
    }

    /** A week like Rachit's: Maths then Java on Wednesday, Data Management on Thursday, and an exam in five days. */
    private fun seedRealWeek() = kotlinx.coroutines.runBlocking {
        val db = com.rachitratnammudaliar.target.data.AppDatabase.get(applicationContext)
        val a = db.academic()
        if (a.lessons().none { it.title == "Mathematics" }) {
            a.insert(com.rachitratnammudaliar.target.data.Lesson(title = "Mathematics", weekday = 3, startMinutes = 14 * 60 + 30, endMinutes = 17 * 60, place = "PR20 3-53"))
            a.insert(com.rachitratnammudaliar.target.data.Lesson(title = "Programming Java", weekday = 3, startMinutes = 17 * 60 + 5, endMinutes = 19 * 60 + 30, place = "PR22A 4-408"))
            a.insert(com.rachitratnammudaliar.target.data.Lesson(title = "Data Management Technology", weekday = 4, startMinutes = 12 * 60 + 40, endMinutes = 15 * 60 + 15, place = "PR20 3-2"))
        }
        // A course to pick study topics from in exam focus.
        if (a.courses().none { it.name == "Data Management Technology" }) a.insert(com.rachitratnammudaliar.target.data.Course(name = "Data Management Technology"))
        val prefs = com.rachitratnammudaliar.target.data.Prefs.get(applicationContext)
        val m = prefs.modes.value
        if (m.exams.none { it.name == "Professional English" }) {
            prefs.setModes(m.copy(exams = m.exams + com.rachitratnammudaliar.target.domain.Exam("Professional English", java.time.LocalDate.now().plusDays(5))))
        }
    }

    override fun onStart() {
        super.onStart()
        host.startListening()
        TargetWidget.refresh(applicationContext)
    }

    override fun onStop() {
        host.stopListening()
        super.onStop()
    }

    override fun onDestroy() {
        if (isFinishing) host.deleteHost()
        super.onDestroy()
    }

    companion object {
        const val HOST_ID = 4711
    }
}
