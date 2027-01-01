package com.rachitratnammudaliar.target

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.rachitratnammudaliar.target.data.AppDatabase
import com.rachitratnammudaliar.target.data.DemoData
import com.rachitratnammudaliar.target.data.Prefs
import com.rachitratnammudaliar.target.notify.Alarms
import com.rachitratnammudaliar.target.notify.Notifier
import com.rachitratnammudaliar.target.ui.AppRoot
import com.rachitratnammudaliar.target.ui.theme.AppTheme
import com.rachitratnammudaliar.target.widget.TargetWidget
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private var screen by mutableStateOf("today")
    private var opened by mutableStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Notifier.channels(this)
        // Debug builds accept an extra to show sample data, for screenshots.
        if (BuildConfig.DEBUG && intent.getBooleanExtra("target.demo", false)) {
            // Screenshots: no one-time questions, and the Focus areas already set up.
            Prefs.get(this).askedFreshStart = true
            // Store screenshots: no rest days or exam focus from 3.5's one-time setup.
            if (intent.getBooleanExtra("target.noplans", false)) Prefs.get(this).setup35 = true
            val vm = androidx.lifecycle.ViewModelProvider(this)[com.rachitratnammudaliar.target.ui.TargetViewModel::class.java]
            lifecycleScope.launch {
                DemoData.seed(AppDatabase.get(this@MainActivity))
                vm.seedDefaults()
            }
        }
        screen = screenFor(intent)
        Alarms.rescheduleAsync(this)
        val prefs = Prefs.get(this)
        setContent {
            val theme by prefs.theme.collectAsStateWithLifecycle()
            AppTheme(theme) { AppRoot(startScreen = screen) }
        }
    }

    /** Coming back: catch a wake-up from the phone's use straight away, and redraw the routine. */
    override fun onResume() {
        super.onResume()
        com.rachitratnammudaliar.target.routine.RoutineTick.checkAsync(applicationContext)
    }

    /** Leaving the app: put what changed on the home screen widget. */
    override fun onStop() {
        super.onStop()
        TargetWidget.refresh(applicationContext)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        screen = screenFor(intent)
        opened++
    }

    /** Which screen to open: from a notification, Health Connect's "why" link, or (debug) a screenshot run. */
    private fun screenFor(intent: Intent?): String {
        val rationale = intent?.action == "androidx.health.ACTION_SHOW_PERMISSIONS_RATIONALE" ||
            intent?.action == "android.intent.action.VIEW_PERMISSION_USAGE"
        if (rationale) return "settings"
        val asked = intent?.getStringExtra(EXTRA_SCREEN) ?: (if (BuildConfig.DEBUG) intent?.getStringExtra("target.screen") else null)
        return asked?.takeIf { it in SCREENS } ?: "today"
    }

    companion object {
        const val EXTRA_SCREEN = "com.rachitratnammudaliar.target.SCREEN"
        private val SCREENS = setOf("history", "today", "focus", "insights", "week", "courses", "goals", "settings", "reliability", "timetable", "review")
    }
}
