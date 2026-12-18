package com.rachitratnammudaliar.target.widget

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.rachitratnammudaliar.target.data.Prefs
import com.rachitratnammudaliar.target.domain.DayPlan
import com.rachitratnammudaliar.target.domain.SkipReason
import com.rachitratnammudaliar.target.domain.Step
import com.rachitratnammudaliar.target.notify.Alarms
import com.rachitratnammudaliar.target.routine.DayPlanner
import com.rachitratnammudaliar.target.routine.RoutineRepo
import com.rachitratnammudaliar.target.ui.theme.AppTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The routine widget's ⏭: why you're skipping, so the day counts it the right way.
 * Something important: excused. Not needed: excused, with a useful swap for the free time. No reason: the night check asks.
 * The family call is a daily must, so it only has Later and Something important.
 */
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
        val plain = title.replace(Regex("^\\S+\\s"), "")
        val prefs = Prefs.get(this)
        setContent {
            val theme by prefs.theme.collectAsStateWithLifecycle()
            var swaps by remember { mutableStateOf<List<String>?>(null) }
            AppTheme(theme) {
                val list = swaps
                if (list != null) AlertDialog(
                    onDismissRequest = { finish() },
                    title = { Text("Use the time well?") },
                    text = {
                        Column(Modifier.fillMaxWidth()) {
                            Text("You're home with time free. One of these:", style = MaterialTheme.typography.bodyMedium)
                            list.forEach { s ->
                                TextButton(onClick = {
                                    if (s.startsWith("🇱🇹")) openMondly() else act { if (Prefs.get(it).studyTimerStart == 0L) RoutineRepo.toggleStudy(it) }
                                    if (s.startsWith("🇱🇹")) finish()
                                }) { Text(if (s.startsWith("📚")) "$s (starts the timer)" else s) }
                            }
                        }
                    },
                    confirmButton = {},
                    dismissButton = { TextButton(onClick = { finish() }) { Text("Not now") } },
                ) else AlertDialog(
                    onDismissRequest = { finish() },
                    title = { Text("Skip: $title") },
                    text = {
                        Column(Modifier.fillMaxWidth()) {
                            if (step == Step.FAMILY) Text("The family call is a daily must. Later today, or only if something important came up.", style = MaterialTheme.typography.bodySmall)
                            TextButton(onClick = { act { RoutineRepo.later(it, step, classId) } }) { Text("Later (back in 1 hour)") }
                            TextButton(onClick = { act { RoutineRepo.excuse(it, step, classId, plain, SkipReason.IMPORTANT) } }) { Text("Something important came up") }
                            if (step != Step.FAMILY) {
                                if (classId != null) TextButton(onClick = { act { RoutineRepo.excuse(it, step, classId, plain, SkipReason.CANCELLED) } }) { Text("Class cancelled (doesn't count)") }
                                TextButton(onClick = {
                                    lifecycleScope.launch {
                                        val app = applicationContext
                                        val next = withContext(Dispatchers.IO) {
                                            RoutineRepo.excuse(app, step, classId, plain, SkipReason.NOT_NEEDED)
                                            Alarms.reschedule(app)
                                            val snap = RoutineRepo.load(app)
                                            DayPlan.swaps(snap.input.topic, lithuanianDone = Step.LITHUANIAN in snap.input.done || snap.input.lithuanianMinutes >= DayPlan.LITHUANIAN_MINUTES)
                                        }
                                        refreshWidgets(app)
                                        swaps = next
                                    }
                                }) { Text("Not needed, staying home") }
                                TextButton(onClick = { act { RoutineRepo.skip(it, step, classId, plain) } }) { Text("Skip for now (night check asks)") }
                            }
                            HorizontalDivider()
                            TextButton(onClick = { act { DayPlanner.setRest(it, RoutineRepo.routineDay(), true) } }) { Text("🌿 Make today a rest day") }
                        }
                    },
                    confirmButton = {},
                    dismissButton = { TextButton(onClick = { finish() }) { Text("Cancel") } },
                )
            }
        }
    }

    private fun openMondly() {
        val launch = packageManager.getLaunchIntentForPackage(DayPlan.MONDLY)
            ?: Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=${DayPlan.MONDLY}"))
        runCatching { startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    private suspend fun refreshWidgets(app: android.content.Context) {
        RoutineWidget().redraw(app)
        CapsuleWidget().redraw(app)
        TargetWidget.refresh(app)
    }

    private fun act(block: suspend (android.content.Context) -> Unit) {
        val app = applicationContext
        lifecycleScope.launch {
            withContext(Dispatchers.IO) {
                block(app)
                Alarms.reschedule(app)
            }
            refreshWidgets(app)
            finish()
        }
    }

    companion object {
        const val STEP = "step"
        const val CLASS_ID = "classId"
        const val TITLE = "title"
    }
}
