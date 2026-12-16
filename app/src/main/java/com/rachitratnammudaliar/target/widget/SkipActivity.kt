package com.rachitratnammudaliar.target.widget

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.rachitratnammudaliar.target.data.Prefs
import com.rachitratnammudaliar.target.domain.Step
import com.rachitratnammudaliar.target.notify.Alarms
import com.rachitratnammudaliar.target.routine.RoutineRepo
import com.rachitratnammudaliar.target.ui.theme.AppTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The routine widget's ⏭: why you're skipping, so the day counts it the right way. */
class SkipActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val step = Step.entries.firstOrNull { it.name == intent.getStringExtra(STEP) }
        if (step == null) {
            finish()
            return
        }
        val classId = intent.getLongExtra(CLASS_ID, -1L).takeIf { it > 0 }
        val title = intent.getStringExtra(TITLE) ?: step.label
        val prefs = Prefs.get(this)
        setContent {
            val theme by prefs.theme.collectAsStateWithLifecycle()
            AppTheme(theme) {
                AlertDialog(
                    onDismissRequest = { finish() },
                    title = { Text("Skip: $title") },
                    text = {
                        Column(Modifier.fillMaxWidth()) {
                            TextButton(onClick = { act { RoutineRepo.later(it, step, classId) } }) { Text("Later (back in 1 hour)") }
                            TextButton(onClick = { act { RoutineRepo.skip(it, step, classId) } }) { Text("Skip for now (night check asks)") }
                            TextButton(onClick = { act { RoutineRepo.restDay(it, step, classId) } }) {
                                Text(if (classId != null) "Cancelled or skipped (doesn't count)" else "Rest day / not needed today")
                            }
                        }
                    },
                    confirmButton = {},
                    dismissButton = { TextButton(onClick = { finish() }) { Text("Cancel") } },
                )
            }
        }
    }

    private fun act(block: suspend (android.content.Context) -> Unit) {
        val app = applicationContext
        lifecycleScope.launch {
            withContext(Dispatchers.IO) {
                block(app)
                Alarms.reschedule(app)
            }
            TargetWidget.refresh(app)
            finish()
        }
    }

    companion object {
        const val STEP = "step"
        const val CLASS_ID = "classId"
        const val TITLE = "title"
    }
}
