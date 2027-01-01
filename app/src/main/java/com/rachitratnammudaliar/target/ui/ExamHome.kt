package com.rachitratnammudaliar.target.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rachitratnammudaliar.target.data.Habit
import com.rachitratnammudaliar.target.data.kindValue
import com.rachitratnammudaliar.target.domain.DayPlan
import com.rachitratnammudaliar.target.domain.DaySequence
import com.rachitratnammudaliar.target.domain.Kind
import com.rachitratnammudaliar.target.domain.Status
import com.rachitratnammudaliar.target.domain.Step
import com.rachitratnammudaliar.target.ui.theme.LocalTokens
import com.rachitratnammudaliar.target.widget.redraw
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

/**
 * Target 3.6: the home screen in exam focus. Study first (hours, today's topic, one Start/Stop button), then only
 * the basics that count these weeks. Rest day, topics and the night check are in the ⋮ menu.
 */
@Composable
fun ExamHome(vm: TargetViewModel, state: TargetState, today: LocalDate, snackbar: SnackbarHostState, padding: PaddingValues) {
    val t = LocalTokens.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val modes by vm.modes.collectAsStateWithLifecycle()
    val academic by vm.academic.collectAsStateWithLifecycle()
    var menu by remember { mutableStateOf(false) }
    var topics by rememberSaveable { mutableStateOf(false) }
    // The study timer lives in Prefs (the widget uses it too), so look again every 20 seconds and after a tap.
    var tick by remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) { while (true) { delay(20_000); tick++ } }
    val timerStart = remember(tick) { vm.prefs.studyTimerStart }
    val now = remember(tick) { System.currentTimeMillis() }

    val due = state.dueOn(today, today)
    fun status(h: Habit) = state.dayState(h, today, today).status
    val basics = due.filter { status(it) != Status.SKIPPED }
        .sortedBy { DaySequence.rank(it.kindValue() == Kind.BY_TIME, it.timeMinutes, null, it.name) }
    val exam = basics.firstOrNull { it.name == DayPlan.EXAM_TARGET }
    val rows = basics.filter { it.id != exam?.id }
    val examHours = exam?.let { state.dayState(it, today, today).amount } ?: 0.0
    val runningMin = if (timerStart > 0) ((now - timerStart) / 60_000L).toInt().coerceAtLeast(0) else 0
    val studied = Math.round(examHours * 60).toInt() + runningMin
    val goal = DayPlan.EXAM_STUDY
    val doneCount = basics.count { status(it) == Status.DONE }
    val topic = academic.picks(today).firstOrNull { it.doneAt == null }?.let { p ->
        listOfNotNull(academic.course(p.courseId)?.name, p.topic.takeIf { it.isNotBlank() }).joinToString(": ")
    }

    fun tap(h: Habit) {
        vm.tapCircle(h, today, today) { r ->
            scope.launch {
                when (r) {
                    is TapResult.Done -> undoSnackbar(snackbar, "${h.name}: done", r.undo)
                    is TapResult.Undone -> undoSnackbar(snackbar, "${h.name}: undone", r.undo)
                    is TapResult.StillDone -> snackbar.showSnackbar("${h.name} is done from the amount. Change it in Full day & history.")
                }
            }
        }
    }

    fun toggleTimer() {
        scope.launch {
            withContext(Dispatchers.IO) {
                com.rachitratnammudaliar.target.routine.RoutineRepo.toggleStudy(context.applicationContext)
                runCatching {
                    com.rachitratnammudaliar.target.widget.RoutineWidget().redraw(context.applicationContext)
                    com.rachitratnammudaliar.target.widget.CapsuleWidget().redraw(context.applicationContext)
                    com.rachitratnammudaliar.target.widget.TargetWidget.refresh(context.applicationContext)
                }
            }
            tick++
        }
    }

    LazyColumn(
        Modifier.fillMaxSize().padding(padding),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item(key = "head") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(today.format(java.time.format.DateTimeFormatter.ofPattern("EEE d MMM", java.util.Locale.ENGLISH)), style = MaterialTheme.typography.labelLarge, color = t.muted)
                    Text(
                        DayPlan.countdown(modes.exams, today)?.let { "📝 $it" } ?: "Exam focus",
                        style = MaterialTheme.typography.titleLarge.copy(fontFamily = FontFamily.Serif), color = t.ink,
                        modifier = Modifier.semantics { heading() },
                    )
                }
                Box {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, contentDescription = "More") }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(text = { Text(if (topics) "Hide topics" else "Today's topics") }, onClick = { menu = false; topics = !topics })
                        DropdownMenuItem(text = { Text("🌙 Night check") }, onClick = {
                            menu = false
                            context.startActivity(android.content.Intent(context, com.rachitratnammudaliar.target.routine.NightCheckActivity::class.java))
                        })
                        DropdownMenuItem(text = { Text("🌿 Make today a rest day") }, onClick = { menu = false; vm.setRestToday(true) })
                    }
                }
            }
        }

        item(key = "study") {
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(t.accent.copy(alpha = 0.22f)).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text("📚 Study today", style = MaterialTheme.typography.titleMedium, color = t.ink, modifier = Modifier.weight(1f))
                    Text(
                        "${studyMinutesText(studied)} / ${goal / 60} h",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = t.ink,
                    )
                }
                LinearProgressIndicator(
                    progress = { (studied.toFloat() / goal).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp)),
                    color = t.accent, trackColor = t.line, gapSize = 0.dp, drawStopIndicator = {},
                )
                Text(
                    when {
                        studied >= DayPlan.EXAM_STUDY_BONUS -> "10 hours: bonus day 🎉"
                        studied >= goal -> "8 hours done. Anything more is a bonus."
                        else -> "${studyMinutesText(goal - studied)} to go"
                    },
                    style = MaterialTheme.typography.bodyMedium, color = t.ink.copy(alpha = 0.85f),
                )
                Text(
                    topic?.let { "Topic: $it" } ?: "Choose today’s topic",
                    style = MaterialTheme.typography.bodyMedium, color = t.ink,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(role = Role.Button, onClickLabel = "Choose study topics") { topics = !topics }.padding(vertical = 10.dp),
                )
                Button(onClick = ::toggleTimer, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
                    Text(if (timerStart > 0) "⏸ Stop · ${studyMinutesText(runningMin)}" else "▶ Start studying", style = MaterialTheme.typography.titleMedium)
                }
            }
        }

        if (topics) item(key = "topics") { StudyPickCard(vm, academic, today, today) }

        item(key = "basics-title") {
            Text("Today · $doneCount of ${basics.size}", style = MaterialTheme.typography.titleMedium, color = t.ink, modifier = Modifier.padding(top = 4.dp))
        }
        items(rows, key = { it.id }) { h -> BasicRow(h, status(h), detail(h, state, today)) { tap(h) } }
        item(key = "paused") {
            Text(
                "Exam weeks: only these count. Gym, steps, Lithuanian, work and the rest are paused (no streak breaks) and come back after the last exam.",
                style = MaterialTheme.typography.bodySmall, color = t.muted,
            )
        }
        item(key = "night") {
            val hour = java.time.LocalTime.now()
            if (hour.hour >= 23 || hour.hour < 4 || (hour.hour == 22 && hour.minute >= 30)) OutlinedButton(
                onClick = { context.startActivity(android.content.Intent(context, com.rachitratnammudaliar.target.routine.NightCheckActivity::class.java)) },
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
            ) { Text("🌙 Night check") }
        }
        item(key = "space") { Spacer(Modifier.height(72.dp)) }
    }
}

private fun detail(h: Habit, state: TargetState, today: LocalDate): String {
    val s = state.dayState(h, today, today)
    return when (Step.ofTarget(h.name)) {
        Step.WAKE -> if (s.status == Status.DONE) "Done" else "Ticks itself when you first unlock after 07:00"
        Step.SLEEP -> "Ticks itself from your last phone use"
        Step.FAMILY -> s.amount?.takeIf { it > 0 }?.let { "${Math.round(it)} of ${Math.round(h.goalValue)} min" } ?: "At least ${Math.round(h.goalValue)} min"
        else -> if (s.status == Status.DONE) "Done" else "Tap the circle when done"
    }
}

@Composable
private fun BasicRow(h: Habit, status: Status, detail: String, onTap: () -> Unit) {
    val t = LocalTokens.current
    val done = status == Status.DONE
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(t.card).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text("${h.emoji} ${h.name}", style = MaterialTheme.typography.bodyLarge, color = if (done) t.muted else t.ink)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = t.muted)
        }
        Spacer(Modifier.width(12.dp))
        Box(
            Modifier.size(48.dp).clip(CircleShape)
                .then(if (done) Modifier.background(t.accent) else Modifier.border(2.dp, t.line, CircleShape))
                .clickable(role = Role.Checkbox, onClick = onTap)
                .semantics { contentDescription = if (done) "Undo done for ${h.name}" else "Mark ${h.name} done" },
            contentAlignment = Alignment.Center,
        ) { if (done) Icon(Icons.Filled.Check, contentDescription = null) }
    }
}
