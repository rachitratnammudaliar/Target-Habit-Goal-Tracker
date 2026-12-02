package com.rachitratnammudaliar.target.widget

import android.app.TimePickerDialog
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.rachitratnammudaliar.target.data.AppDatabase
import com.rachitratnammudaliar.target.data.DayActions
import com.rachitratnammudaliar.target.data.Prefs
import com.rachitratnammudaliar.target.domain.Event
import com.rachitratnammudaliar.target.domain.EventKind
import com.rachitratnammudaliar.target.notify.Alarms
import com.rachitratnammudaliar.target.notify.Notifier
import com.rachitratnammudaliar.target.ui.theme.AppTheme
import androidx.glance.appwidget.updateAll
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.LocalTime

/** "Done at": choose when a time target was done, opened from the "At…" button on a widget tile. */
class DoneAtActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val id = intent.getLongExtra("targetId", -1L)
        if (id < 0) {
            finish()
            return
        }
        val prefs = Prefs.get(this)
        setContent {
            val theme by prefs.theme.collectAsStateWithLifecycle()
            var name by remember { mutableStateOf("") }
            LaunchedEffect(id) {
                name = withContext(Dispatchers.IO) { AppDatabase.get(applicationContext).dao().target(id)?.name.orEmpty() }
            }
            AppTheme(theme) {
                AlertDialog(
                    onDismissRequest = { finish() },
                    title = { Text(if (name.isBlank()) "Done at" else "$name: done at") },
                    text = {
                        Column(Modifier.fillMaxWidth()) {
                            TextButton(onClick = { agoAndFinish(id, 0) }) { Text("Now") }
                            TextButton(onClick = { agoAndFinish(id, 15) }) { Text("15 minutes ago") }
                            TextButton(onClick = { agoAndFinish(id, 30) }) { Text("30 minutes ago") }
                            TextButton(onClick = { agoAndFinish(id, 60) }) { Text("1 hour ago") }
                            TextButton(onClick = { pickTime(id) }) { Text("Pick a time…") }
                        }
                    },
                    confirmButton = {},
                    dismissButton = { TextButton(onClick = { finish() }) { Text("Cancel") } },
                )
            }
        }
    }

    private fun agoAndFinish(id: Long, minutesAgo: Int) {
        val now = LocalTime.now().let { it.hour * 60 + it.minute }
        val (minutes, yesterday) = WidgetText.ago(now, minutesAgo)
        save(id, if (yesterday) LocalDate.now().minusDays(1) else LocalDate.now(), minutes)
    }

    private fun pickTime(id: Long) {
        val now = LocalTime.now()
        TimePickerDialog(this, { _, h, m -> save(id, LocalDate.now(), h * 60 + m) }, now.hour, now.minute, true)
            .apply { setOnCancelListener { finish() } }
            .show()
    }

    private fun save(id: Long, day: LocalDate, minutes: Int) {
        val app = applicationContext
        lifecycleScope.launch {
            withContext(Dispatchers.IO) {
                val db = AppDatabase.get(app)
                val target = db.dao().target(id) ?: return@withContext
                DayActions.logTime(db, target, day, minutes)
                Notifier.cancel(app, Event(EventKind.TARGET, id, LocalDate.now(), -1))
                Alarms.reschedule(app)
                TargetWidget().updateAll(app)
            }
            finish()
        }
    }
}
