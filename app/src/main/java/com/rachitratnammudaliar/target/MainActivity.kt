package com.rachitratnammudaliar.target

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.rachitratnammudaliar.target.data.AppDatabase
import com.rachitratnammudaliar.target.data.DemoData
import com.rachitratnammudaliar.target.data.Prefs
import com.rachitratnammudaliar.target.ui.AppRoot
import com.rachitratnammudaliar.target.ui.theme.AppTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Health Connect opens the app to explain why it reads health data: show Settings, which says.
        val rationale = intent?.action == "androidx.health.ACTION_SHOW_PERMISSIONS_RATIONALE" ||
            intent?.action == "android.intent.action.VIEW_PERMISSION_USAGE"
        // Debug builds accept extras to show sample data and open a screen, for screenshots.
        if (BuildConfig.DEBUG && intent.getBooleanExtra("target.demo", false)) {
            lifecycleScope.launch { DemoData.seed(AppDatabase.get(this@MainActivity)) }
        }
        val start = when {
            rationale -> "settings"
            BuildConfig.DEBUG -> intent.getStringExtra("target.screen") ?: "today"
            else -> "today"
        }
        val prefs = Prefs.get(this)
        setContent {
            val theme by prefs.theme.collectAsStateWithLifecycle()
            AppTheme(theme) { AppRoot(startScreen = start) }
        }
    }
}
