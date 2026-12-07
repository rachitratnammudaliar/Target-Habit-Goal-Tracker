package com.rachitratnammudaliar.target.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.rachitratnammudaliar.target.data.Lesson
import com.rachitratnammudaliar.target.domain.Times
import com.rachitratnammudaliar.target.ui.theme.LocalTokens
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.TextStyle
import java.util.Locale

fun weekdayName(d: Int): String = DayOfWeek.of(d).getDisplayName(TextStyle.FULL, Locale.getDefault())

/**
 * "Are you at the lesson?" on Today, for the latest lesson today that has started and has no answer.
 * The one gradient in the app. Yes marks it attended, No missed, Skip leaves it out of the numbers; leaving it keeps it pending.
 */
@Composable
fun LessonCard(academic: AcademicState, today: LocalDate, now: LocalTime, onSkip: (Long) -> Unit = {}, onAnswer: (Long, Boolean) -> Unit) {
    val t = LocalTokens.current
    val minutes = now.hour * 60 + now.minute
    val lesson = academic.lessonsOn(today).filter { it.startMinutes <= minutes && academic.mark(it.id, today) == null }.maxByOrNull { it.startMinutes } ?: return
    val course = academic.course(lesson.courseId)?.name
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(t.lessonGradient)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Are you at the lesson?", style = MaterialTheme.typography.titleLarge, color = t.lessonInk, modifier = Modifier.semantics { heading() })
            Text(
                listOfNotNull(lesson.title, course?.takeIf { it != lesson.title }, "${Times.format(lesson.startMinutes)}–${Times.format(lesson.endMinutes)}", lesson.place.ifBlank { null }).joinToString(" · "),
                style = MaterialTheme.typography.bodyLarge, color = t.lessonInk,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(
                    onClick = { onAnswer(lesson.id, true) },
                    colors = ButtonDefaults.buttonColors(containerColor = t.lessonInk, contentColor = androidx.compose.ui.graphics.Color.White),
                    modifier = Modifier.heightIn(min = 48.dp).weight(1f),
                ) { Text("Yes") }
                OutlinedButton(
                    onClick = { onAnswer(lesson.id, false) },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = t.lessonInk),
                    border = androidx.compose.foundation.BorderStroke(1.5.dp, t.lessonInk),
                    modifier = Modifier.heightIn(min = 48.dp).weight(1f),
                ) { Text("No") }
            }
            TextButton(
                onClick = { onSkip(lesson.id) },
                modifier = Modifier.heightIn(min = 48.dp).fillMaxWidth(),
            ) { Text("Skip this lesson, nothing important", color = t.lessonInk) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimetableScreen(vm: TargetViewModel, academic: AcademicState, onBack: () -> Unit) {
    val t = LocalTokens.current
    var editing by remember { mutableStateOf<Lesson?>(null) }
    val today = LocalDate.now()
    Scaffold(
        containerColor = t.bg,
        topBar = {
            TopAppBar(
                title = { Text("Timetable") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = t.bg),
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { editing = Lesson(title = "", weekday = today.dayOfWeek.value, startMinutes = 9 * 60, endMinutes = 10 * 60 + 30) }, containerColor = t.accent, contentColor = t.onAccent) {
                Icon(Icons.Filled.Add, contentDescription = "Add a lesson")
            }
        },
    ) { padding ->
        val lessons = academic.lessons.filter { !it.archived }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding(), bottom = 96.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                Text(
                    "At each lesson's start you get \"Are you at the lesson?\" with Yes, No and Skip. Yes marks it attended, No missed. " +
                        "Skip is for a lesson where nothing important happens: it counts as neither attended nor missed. " +
                        "No answer stays open: it's never marked missed for you.",
                    style = MaterialTheme.typography.bodyMedium, color = t.muted,
                )
            }
            if (lessons.isEmpty()) item { Text("No lessons yet. Add your weekly timetable with +.", style = MaterialTheme.typography.bodyLarge, color = t.ink, modifier = Modifier.padding(top = 16.dp)) }
            (1..7).forEach { d ->
                val day = lessons.filter { it.weekday == d }.sortedBy { it.startMinutes }
                if (day.isNotEmpty()) {
                    item(key = "d$d") { Text(weekdayName(d), style = MaterialTheme.typography.titleLarge, color = t.ink, modifier = Modifier.padding(top = 12.dp).semantics { heading() }) }
                    items(day, key = { "l" + it.id }) { l ->
                        Card(Modifier.clickable(onClickLabel = "Edit") { editing = l }) {
                            Column(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(16.dp)) {
                                Text(l.title, style = MaterialTheme.typography.titleMedium, color = t.ink)
                                Text(
                                    listOfNotNull("${Times.format(l.startMinutes)}–${Times.format(l.endMinutes)}", academic.course(l.courseId)?.name, l.place.ifBlank { null }).joinToString(" · "),
                                    style = MaterialTheme.typography.bodyMedium, color = t.muted,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
    editing?.let { l ->
        LessonDialog(l, academic, onDismiss = { editing = null }, onSave = { vm.saveLesson(it); editing = null }, onDelete = if (l.id != 0L) ({ vm.deleteLesson(l.id); editing = null }) else null)
    }
}

@Composable
private fun LessonDialog(start: Lesson, academic: AcademicState, onDismiss: () -> Unit, onSave: (Lesson) -> Unit, onDelete: (() -> Unit)?) {
    val context = LocalContext.current
    var title by rememberSaveable { mutableStateOf(start.title) }
    var place by rememberSaveable { mutableStateOf(start.place) }
    var weekday by rememberSaveable { mutableIntStateOf(start.weekday) }
    var from by rememberSaveable { mutableIntStateOf(start.startMinutes) }
    var to by rememberSaveable { mutableIntStateOf(start.endMinutes) }
    var course by rememberSaveable { mutableStateOf(start.courseId) }
    val courseTitle = academic.course(course)?.name
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (start.id == 0L) "New lesson" else "Edit lesson") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(title, { title = it.take(80) }, label = { Text("Lesson") }, placeholder = { Text("Programming lecture") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                if (academic.activeCourses.isNotEmpty()) {
                    Text("Course", style = MaterialTheme.typography.labelLarge)
                    ChipRow(listOf<Long?>(null) + academic.activeCourses.map { it.id }, course, { id -> academic.course(id)?.name ?: "None" }, { course = it; if (title.isBlank()) title = academic.course(it)?.name.orEmpty() })
                }
                Text("Day", style = MaterialTheme.typography.labelLarge)
                ChipRow((1..7).toList(), weekday, { weekdayName(it).take(3) }, { weekday = it })
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { pickTime(context, from) { from = it; if (to <= it) to = (it + 90).coerceAtMost(23 * 60 + 59) } }, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) { Text("From ${Times.format(from)}") }
                    OutlinedButton(onClick = { pickTime(context, to) { to = it } }, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) { Text("To ${Times.format(to)}") }
                }
                OutlinedTextField(place, { place = it.take(60) }, label = { Text("Room (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                if (to <= from) Hint("The end is before the start.", error = true)
                if (courseTitle != null) Hint("Linked to $courseTitle.")
            }
        },
        confirmButton = {
            TextButton(enabled = title.isNotBlank() && to > from, onClick = { onSave(start.copy(title = title.trim(), place = place.trim(), weekday = weekday, startMinutes = from, endMinutes = to, courseId = course)) }) { Text("Save") }
        },
        dismissButton = {
            Row {
                if (onDelete != null) TextButton(onClick = onDelete) { Text("Delete", color = MaterialTheme.colorScheme.error) }
                Spacer(Modifier.size(4.dp))
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
    )
}
