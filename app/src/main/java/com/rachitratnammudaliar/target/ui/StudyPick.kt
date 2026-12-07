package com.rachitratnammudaliar.target.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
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

/**
 * What to study on [day]: any number of subjects, and any number of topics under each. Tick a topic when it is done.
 * The study timer sits here too: start it for a subject, and optionally get a reminder after some minutes.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StudyPickCard(vm: TargetViewModel, academic: AcademicState, day: LocalDate, today: LocalDate) {
    val t = LocalTokens.current
    val picks = academic.picks(day)
    var adding by rememberSaveable { mutableStateOf(false) }
    var addingTo by rememberSaveable { mutableLongStateOf(0L) }
    val running = academic.running
    val alert by vm.studyAlert.collectAsState()
    val bySubject = picks.groupBy { it.courseId }.entries.mapNotNull { (id, list) -> academic.course(id)?.let { it to list } }

    Card {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Study focus", style = MaterialTheme.typography.titleLarge, color = t.ink, modifier = Modifier.semantics { heading() })
            if (academic.activeCourses.isEmpty()) {
                Text("Add a course in the Courses tab, then pick what to study.", style = MaterialTheme.typography.bodyMedium, color = t.muted)
            } else if (bySubject.isEmpty()) {
                Text(
                    "Pick subjects and topics for ${when (day) { today -> "today"; today.plusDays(1) -> "tomorrow"; else -> "this day" }}. Add as many as you like.",
                    style = MaterialTheme.typography.bodyMedium, color = t.muted,
                )
            }
            bySubject.forEach { (course, list) ->
                val studied = academic.studiedMinutes(course.id, day, System.currentTimeMillis())
                Text(course.name + if (studied > 0) " · studied ${studyMinutesText(studied)}" else "", style = MaterialTheme.typography.titleMedium, color = t.ink, modifier = Modifier.padding(top = 4.dp))
                list.forEach { pick ->
                    val done = pick.doneAt != null
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = done, enabled = !day.isAfter(today), onCheckedChange = { vm.tickPick(pick.id) },
                            modifier = Modifier.semantics { contentDescription = if (done) "${pick.topic} done. Tap to undo." else "Mark ${pick.topic} done" },
                        )
                        Text(
                            pick.topic, style = MaterialTheme.typography.bodyLarge, color = if (done) t.muted else t.ink,
                            textDecoration = if (done) TextDecoration.LineThrough else null, modifier = Modifier.weight(1f),
                        )
                        IconButton(onClick = { vm.removePick(pick.id) }) { Icon(Icons.Filled.Close, contentDescription = "Remove ${pick.topic}") }
                    }
                }
                TextButton(onClick = { addingTo = course.id; adding = true }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Add a topic to ${course.name}") }
            }
            if (academic.activeCourses.isNotEmpty()) {
                OutlinedButton(onClick = { addingTo = 0L; adding = true }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(if (bySubject.isEmpty()) "Choose subject and topic" else "Add another subject")
                }
            }
            if (day == today && academic.activeCourses.isNotEmpty()) {
                Text("Study timer", style = MaterialTheme.typography.titleMedium, color = t.ink, modifier = Modifier.padding(top = 8.dp))
                if (running != null) {
                    val name = academic.course(running.courseId)?.name ?: "Study"
                    Text("Running for $name · ${studyMinutesText(((System.currentTimeMillis() - running.startMillis) / 60_000L).toInt())}", style = MaterialTheme.typography.bodyMedium, color = t.muted)
                    OutlinedButton(onClick = { vm.stopStudy() }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Stop timer") }
                } else {
                    Text("Start it for a subject:", style = MaterialTheme.typography.bodyMedium, color = t.muted)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        academic.activeCourses.forEach { c -> FilterChip(selected = false, onClick = { vm.startStudy(c.id) }, label = { Text("Start: ${c.name}") }) }
                    }
                }
                Text("Remind me after", style = MaterialTheme.typography.labelLarge, color = t.muted)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(0 to "No reminder", 25 to "25 min", 45 to "45 min", 60 to "60 min").forEach { (m, label) ->
                        FilterChip(selected = alert == m, onClick = { vm.setStudyAlert(m) }, label = { Text(label) })
                    }
                }
            }
        }
    }

    if (adding) PickDialog(vm, academic, day, fixedCourse = addingTo.takeIf { it != 0L }, onClose = { adding = false })
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PickDialog(vm: TargetViewModel, academic: AcademicState, day: LocalDate, fixedCourse: Long?, onClose: () -> Unit) {
    val courses = academic.activeCourses
    var courseId by rememberSaveable { mutableLongStateOf(fixedCourse ?: courses.firstOrNull()?.id ?: 0L) }
    var topic by rememberSaveable { mutableStateOf("") }
    // Topics already in the grading table that aren't done yet, e.g. "Operators, Expressions".
    val ideas = academic.table(courseId)
        .filter { AssessmentStatus.fromName(it.status) == AssessmentStatus.NOT_STARTED }
        .map { it.details.ifBlank { it.name }.trim() }
        .filter { it.isNotEmpty() }.distinct().take(6)

    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(if (fixedCourse != null) "Add a topic to ${academic.course(fixedCourse)?.name.orEmpty()}" else "Study focus") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (fixedCourse == null) {
                    Text("Subject", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        courses.forEach { c -> FilterChip(selected = c.id == courseId, onClick = { courseId = c.id }, label = { Text(c.name) }) }
                    }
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
                onClick = { vm.addPick(day, courseId, topic); onClose() },
            ) { Text("Add") }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Cancel") } },
    )
}
