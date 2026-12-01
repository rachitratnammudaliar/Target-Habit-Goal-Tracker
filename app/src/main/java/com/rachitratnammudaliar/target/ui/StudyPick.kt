package com.rachitratnammudaliar.target.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.rachitratnammudaliar.target.backup.Backup
import com.rachitratnammudaliar.target.domain.AssessmentStatus
import com.rachitratnammudaliar.target.ui.theme.LocalTokens
import java.time.LocalDate

/** "45 min" or "1 h 05 min". */
fun studyMinutesText(minutes: Int): String =
    if (minutes < 60) "$minutes min" else "${minutes / 60} h ${"%02d".format(minutes % 60)} min"

/** One subject and one topic to study on [day]: pick it, run the timer, tick it done. */
@Composable
fun StudyPickCard(vm: TargetViewModel, academic: AcademicState, day: LocalDate, today: LocalDate) {
    val t = LocalTokens.current
    val pick = academic.pick(day)
    val course = pick?.let { academic.course(it.courseId) }
    var editing by rememberSaveable { mutableStateOf(false) }
    val done = pick?.doneAt != null
    val running = academic.running
    val timerHere = running != null && course != null && running.courseId == course.id
    val studied = if (course != null) academic.studiedMinutes(course.id, day, System.currentTimeMillis()) else 0

    Card {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Study focus", style = MaterialTheme.typography.titleLarge, color = t.ink, modifier = Modifier.semantics { heading() })
            if (pick == null || course == null) {
                if (academic.activeCourses.isEmpty()) {
                    Text("Add a course in the Courses tab, then pick what to study.", style = MaterialTheme.typography.bodyMedium, color = t.muted)
                } else {
                    Text(
                        "One subject and one topic for ${when (day) { today -> "today"; today.plusDays(1) -> "tomorrow"; else -> "this day" }}.",
                        style = MaterialTheme.typography.bodyMedium, color = t.muted,
                    )
                    Button(onClick = { editing = true }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Choose subject and topic") }
                }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = done, enabled = !day.isAfter(today), onCheckedChange = { vm.tickPick(day) },
                        modifier = Modifier.semantics { contentDescription = if (done) "Study focus done. Tap to undo." else "Mark study focus done" },
                    )
                    Column(Modifier.weight(1f)) {
                        Text(
                            pick.topic, style = MaterialTheme.typography.titleMedium, color = if (done) t.muted else t.ink,
                            textDecoration = if (done) TextDecoration.LineThrough else null,
                        )
                        Text(course.name, style = MaterialTheme.typography.bodyMedium, color = t.muted)
                    }
                }
                val status = when {
                    timerHere -> "Timer running" + if (studied > 0) " · ${studyMinutesText(studied)} today" else ""
                    studied > 0 -> "Studied ${studyMinutesText(studied)}"
                    else -> null
                }
                if (status != null) Text(status, style = MaterialTheme.typography.bodyMedium, color = t.muted)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (!done && day == today) {
                        if (timerHere) OutlinedButton(onClick = { vm.stopStudy() }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Stop timer") }
                        else Button(onClick = { vm.startStudy(course.id) }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Start timer") }
                    }
                    TextButton(onClick = { editing = true }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Change") }
                }
            }
        }
    }

    if (editing) PickDialog(vm, academic, day, initialCourse = pick?.courseId, initialTopic = pick?.topic.orEmpty(), hasPick = pick != null, onClose = { editing = false })
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PickDialog(
    vm: TargetViewModel, academic: AcademicState, day: LocalDate,
    initialCourse: Long?, initialTopic: String, hasPick: Boolean, onClose: () -> Unit,
) {
    val courses = academic.activeCourses
    var courseId by rememberSaveable { mutableLongStateOf(initialCourse?.takeIf { id -> courses.any { it.id == id } } ?: courses.firstOrNull()?.id ?: 0L) }
    var topic by rememberSaveable { mutableStateOf(initialTopic) }
    // Topics already in the grading table that aren't done yet, e.g. "Operators, Expressions".
    val ideas = academic.table(courseId)
        .filter { AssessmentStatus.fromName(it.status) == AssessmentStatus.NOT_STARTED }
        .map { it.details.ifBlank { it.name }.trim() }
        .filter { it.isNotEmpty() }.distinct().take(6)

    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Study focus") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Subject", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    courses.forEach { c -> FilterChip(selected = c.id == courseId, onClick = { courseId = c.id }, label = { Text(c.name) }) }
                }
                OutlinedTextField(
                    topic, { topic = it.take(Backup.MAX_TOPIC) }, label = { Text("Topic") },
                    placeholder = { Text("Binary trees, past exam, chapter 3") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                )
                if (ideas.isNotEmpty()) {
                    Text("From this course's table", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ideas.forEach { i -> FilterChip(selected = topic == i, onClick = { topic = i.take(Backup.MAX_TOPIC) }, label = { Text(i) }) }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = courseId != 0L && topic.isNotBlank(),
                onClick = { vm.setPick(day, courseId, topic); onClose() },
            ) { Text("Save") }
        },
        dismissButton = {
            Row {
                if (hasPick) TextButton(onClick = { vm.clearPick(day); onClose() }) { Text("Remove") }
                TextButton(onClick = onClose) { Text("Cancel") }
            }
        },
    )
}
