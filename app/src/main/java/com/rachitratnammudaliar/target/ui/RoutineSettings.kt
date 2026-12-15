package com.rachitratnammudaliar.target.ui

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rachitratnammudaliar.target.domain.Routine
import com.rachitratnammudaliar.target.domain.RoutineConfig
import com.rachitratnammudaliar.target.domain.Step
import com.rachitratnammudaliar.target.notify.Alarms
import com.rachitratnammudaliar.target.notify.Usage
import com.rachitratnammudaliar.target.routine.NightCheckActivity
import com.rachitratnammudaliar.target.widget.TargetWidget

/** Settings for the daily routine: which steps, the evening order, the times and the study goals. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RoutineSettings(vm: TargetViewModel) {
    val context = LocalContext.current
    val c by vm.prefs.routine.collectAsStateWithLifecycle()
    fun set(n: RoutineConfig) {
        vm.prefs.setRoutine(n)
        TargetWidget.refresh(context)
        Alarms.rescheduleAsync(context)
    }

    SectionLabel("Daily routine")
    Hint("The routine widget shows what to do now and moves through your day. Add it from your home screen: Widgets → Target → Target: routine.")

    @Composable
    fun steps(title: String, off: Set<Step>, onChange: (Set<Step>) -> Unit) {
        Text(title, style = MaterialTheme.typography.bodyMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Step.SWITCHABLE.forEach { s ->
                FilterChip(selected = s !in off, onClick = { onChange(if (s in off) off - s else off + s) }, label = { Text("${s.emoji} ${s.label}") })
            }
        }
    }
    steps("Weekdays", c.weekdayOff) { set(c.copy(weekdayOff = it)) }
    steps("Weekends", c.weekendOff) { set(c.copy(weekendOff = it)) }

    Text("In the evening", style = MaterialTheme.typography.bodyMedium)
    ChipRow(listOf(false, true), c.familyFirst, { if (it) "Family, then gym" else "Gym, then family" }, { set(c.copy(familyFirst = it)) })

    @Composable
    fun time(label: String, minutes: Int, onPick: (Int) -> Unit) {
        OutlinedButton(onClick = { pickTime(context, minutes) { onPick(it) } }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
            Text("$label ${Routine.clock(minutes)}")
        }
    }
    time("Wake-up from the first unlock after", c.wakeAfter) { set(c.copy(wakeAfter = it)) }
    time("Evening starts at", c.eveningFrom) { set(c.copy(eveningFrom = it)) }
    time("Night prayer from", c.nightPrayerFrom) { set(c.copy(nightPrayerFrom = it)) }
    time("Night check at", c.nightCheckAt) { set(c.copy(nightCheckAt = it)) }

    Text("Study goals", style = MaterialTheme.typography.bodyMedium)
    @Composable
    fun goal(label: String, minutes: Int, onChange: (Int) -> Unit) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(label, modifier = Modifier.weight(1f))
            OutlinedButton(onClick = { onChange((minutes - 30).coerceAtLeast(0)) }) { Text("−") }
            Text(Routine.hours(minutes), modifier = Modifier.width(64.dp), textAlign = TextAlign.Center)
            OutlinedButton(onClick = { onChange((minutes + 30).coerceAtMost(16 * 60)) }) { Text("+") }
        }
    }
    goal("Lesson days", c.studyLessonDay) { set(c.copy(studyLessonDay = it)) }
    goal("Weekdays without lessons", c.studyFreeDay) { set(c.copy(studyFreeDay = it)) }
    goal("Weekends", c.studyWeekend) { set(c.copy(studyWeekend = it)) }
    goal("Vacation", c.studyVacation) { set(c.copy(studyVacation = it)) }
    goal("Exam prep", c.studyExam) { set(c.copy(studyExam = it)) }
    Text("Work and outreach", style = MaterialTheme.typography.bodyMedium)
    goal("Weekdays", c.workWeekday) { set(c.copy(workWeekday = it)) }
    goal("Weekends", c.workWeekend) { set(c.copy(workWeekend = it)) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (!Usage.allowed(context)) {
            Hint("Wake-up and bedtime are read from your phone's use. Allow Usage Access for Target to switch this on. Nothing leaves your phone.")
            OutlinedButton(onClick = { runCatching { context.startActivity(Usage.settingsIntent()) } }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Allow Usage Access") }
        }
        OutlinedButton(onClick = { context.startActivity(Intent(context, NightCheckActivity::class.java)) }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Open the night check now") }
    }
}
