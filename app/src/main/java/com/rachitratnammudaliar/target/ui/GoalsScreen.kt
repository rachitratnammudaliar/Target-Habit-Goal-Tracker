package com.rachitratnammudaliar.target.ui

import androidx.compose.material.icons.filled.Close
import com.rachitratnammudaliar.target.domain.Checkins
import com.rachitratnammudaliar.target.domain.Checkin
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Button
import androidx.compose.runtime.collectAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.rachitratnammudaliar.target.data.GoalEntity
import com.rachitratnammudaliar.target.data.goal
import com.rachitratnammudaliar.target.domain.CourseGrade
import com.rachitratnammudaliar.target.domain.DayRules
import com.rachitratnammudaliar.target.domain.GoalDef
import com.rachitratnammudaliar.target.domain.GoalInputs
import com.rachitratnammudaliar.target.domain.GoalProgress
import com.rachitratnammudaliar.target.domain.GoalRules
import com.rachitratnammudaliar.target.domain.GoalType
import com.rachitratnammudaliar.target.domain.Grades
import com.rachitratnammudaliar.target.ui.theme.LocalTokens
import java.time.LocalDate

/** Everything goal progress reads, worked out from the app's own data. */
fun goalInputs(state: TargetState, academic: AcademicState, today: LocalDate): GoalInputs = GoalInputs(
    today = today,
    courses = academic.activeCourses.map { c ->
        val s = academic.summary(c)
        CourseGrade(c.id, c.name, s.grade, c.floor, s.provisional, s.complete)
    },
    hitRate = { id, from, to -> state.target(id)?.let { DayRules.hitRate(it.goal(), state.logsByDay(id), from, to, today, state.rulesFrom) } ?: com.rachitratnammudaliar.target.domain.Goals.Rate(0, 0) },
    targetStatus = { id, day -> state.target(id)?.let { state.dayState(it, day, today).status } ?: com.rachitratnammudaliar.target.domain.Status.OFF },
    todayScore = state.dayScore(today, today),
    studyMinutes = { course, from, to -> studyMinutes(academic, course, from, to) },
    lessonsToday = academic.lessonsOn(today).map { academic.mark(it.id, today) },
    attendance = { from, to ->
        val marks = academic.marks.filter { it.epochDay in from.toEpochDay()..to.toEpochDay() && it.status != "SKIPPED" }
        marks.count { it.status == "DONE" } to marks.size
    },
)

fun GoalEntity.def(): GoalDef? = GoalType.fromName(type)?.let { GoalDef(it, threshold, courseId, targetId, LocalDate.ofEpochDay(startDay), endDay?.let { d -> LocalDate.ofEpochDay(d) }) }

@Composable
fun GoalsScreen(vm: TargetViewModel, state: TargetState, academic: AcademicState, today: LocalDate, padding: PaddingValues) {
    val t = LocalTokens.current
    val inputs = goalInputs(state, academic, today)
    val goals = academic.goals.filter { !it.archived }.mapNotNull { g -> g.def()?.let { g to GoalRules.progress(it, inputs) } }
    var editing by remember { mutableStateOf<GoalEntity?>(null) }
    val checkins by vm.checkins.collectAsState()
    val off by vm.checkinOff.collectAsState()
    LazyColumn(
        Modifier.fillMaxSize().background(t.bg),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding() + 8.dp, bottom = padding.calculateBottomPadding() + 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            val reached = goals.count { it.second.met }
            val closest = goals.filterNot { it.second.met }.maxByOrNull { it.second.fraction }
            Dashboard("Goals reached", "$reached of ${goals.size}",
                closest?.let { "Next milestone · ${it.first.title}" }
                    ?: if (goals.isEmpty()) "Add a goal to start tracking." else "You’ve reached every goal.") {
                TextButton(onClick = { editing = GoalEntity(title = "", horizon = "LONG", type = GoalType.STUDY_YEAR.name, threshold = 36500, startDay = today.toEpochDay()) },
                    modifier = Modifier.heightIn(min = 48.dp)) { Text("Set a yearly study goal") }
            }
        }
        listOf(false to "Long-term", true to "Today").forEach { (daily, title) ->
            // Long-term: the goal closest to being reached comes first.
            val list = goals.filter { GoalType.fromName(it.first.type)?.daily == daily }.let { l -> if (daily) l else l.sortedWith(compareBy({ it.second.met }, { -it.second.fraction })) }
            item(key = title) { Text(title, style = MaterialTheme.typography.titleLarge, color = t.ink, modifier = Modifier.padding(top = 8.dp).semantics { heading() }) }
            if (list.isEmpty()) item(key = "$title-empty") {
                Text(if (daily) "No daily goals. Try: every target done today." else "No long-term goals. Try: semester average 8 or higher.", style = MaterialTheme.typography.bodyMedium, color = t.muted)
            }
            items(list, key = { "g" + it.first.id }) { (g, p) ->
                GoalCard(g, p, today, checkins, asks = g.id !in off && Checkins.asks(GoalType.fromName(g.type), state.active.firstOrNull { it.id == g.targetId }?.kind), closest = !daily && !p.met && list.firstOrNull { !it.second.met }?.first?.id == g.id, onAnswer = { did, note -> vm.answerCheckin(g.id, today, did, note) }) { editing = g }
            }
        }
        item {
            TextButton(onClick = { editing = GoalEntity(title = "", horizon = "LONG", type = GoalType.SEMESTER_AVERAGE.name, threshold = 800, startDay = today.toEpochDay()) }, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Add a goal")
            }
        }
    }
    editing?.let { g -> GoalDialog(g, state, academic, onDismiss = { editing = null }, onSave = { vm.saveGoal(it); editing = null }, onDelete = if (g.id != 0L) ({ vm.deleteGoal(g.id); editing = null }) else null) }
}

@Composable
private fun GoalCard(g: GoalEntity, p: GoalProgress, today: LocalDate, checkins: List<Checkin>, asks: Boolean, closest: Boolean, onAnswer: (Boolean, String) -> Unit, onClick: () -> Unit) {
    val t = LocalTokens.current
    val long = g.horizon != "DAILY"
    val daysLeft = Checkins.daysLeft(g.endDay?.let { LocalDate.ofEpochDay(it) }, today)
    val streak = Checkins.streak(checkins, g.id, today)
    val todays = Checkins.on(checkins, g.id, today)
    Card(Modifier.clickable(onClickLabel = "Edit") { onClick() }) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (closest) Text("Next milestone", style = MaterialTheme.typography.labelLarge, color = t.accent)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(g.title, style = MaterialTheme.typography.titleMedium, color = t.ink, modifier = Modifier.weight(1f))
                if (p.met) Pill("Reached", t.done) else if (p.onTrack) Pill("On track", t.accent)
            }
            if (long) Checkins.countdownText(daysLeft)?.let { Text(it, style = MaterialTheme.typography.headlineSmall, color = if (daysLeft != null && daysLeft < 0) t.partly else t.ink) }
            Canvas(Modifier.fillMaxWidth().height(10.dp).semantics { contentDescription = "${(p.fraction * 100).toInt()} percent" }) {
                val r = CornerRadius(size.height / 2, size.height / 2)
                drawRoundRect(t.line, cornerRadius = r)
                if (p.fraction > 0f) drawRoundRect(if (p.met) t.done else t.accent, size = Size(size.width * p.fraction, size.height), cornerRadius = r)
            }
            Text(p.text + if (p.provisional) " · provisional" else "", style = MaterialTheme.typography.bodyLarge, color = t.ink)
            p.note?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = t.muted) }
            if (long) {
                Text(Checkins.motivation(p.fraction, streak, p.met, daysLeft, todays?.did), style = MaterialTheme.typography.bodyMedium, color = t.muted)
                if (asks) CheckinRow(todays, streak, onAnswer)
            }
        }
    }
}

/** "Did you do something today for this goal?": Yes or No, and a small note after Yes. */
@Composable
fun CheckinRow(todays: Checkin?, streak: Int, onAnswer: (Boolean, String) -> Unit) {
    val t = LocalTokens.current
    var asking by rememberSaveable { mutableStateOf(false) }
    var note by rememberSaveable { mutableStateOf("") }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (todays == null) {
            Text("Did you do something today for this?", style = MaterialTheme.typography.titleSmall, color = t.ink)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { note = ""; asking = true }, modifier = Modifier.heightIn(min = 48.dp).weight(1f)) { Text("Yes") }
                OutlinedButton(onClick = { onAnswer(false, "") }, modifier = Modifier.heightIn(min = 48.dp).weight(1f)) { Text("Not today") }
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (todays.did) "Today: yes" + if (todays.note.isNotBlank()) " · ${todays.note}" else "" else "Today: not yet",
                    style = MaterialTheme.typography.bodyLarge, color = if (todays.did) t.done else t.muted, modifier = Modifier.weight(1f),
                )
                TextButton(onClick = { note = todays.note; asking = true }) { Text("Change") }
            }
        }
        if (streak > 1) Text("$streak days in a row", style = MaterialTheme.typography.bodySmall, color = t.muted)
    }
    if (asking) AlertDialog(
        onDismissRequest = { asking = false },
        title = { Text("What did you do?") },
        text = { OutlinedTextField(note, { note = it.take(120) }, label = { Text("A little about it (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth()) },
        confirmButton = { TextButton(onClick = { asking = false; onAnswer(true, note) }) { Text("Save") } },
        dismissButton = { TextButton(onClick = { asking = false; onAnswer(false, "") }) { Text("Not today") } },
    )
}

/** On Today: every long-term goal that has not been answered today, so the question is asked once a day. */
@Composable
fun CheckinCard(vm: TargetViewModel, academic: AcademicState, today: LocalDate) {
    val t = LocalTokens.current
    val checkins by vm.checkins.collectAsState()
    val off by vm.checkinOff.collectAsState()
    val targets = vm.state.collectAsState().value?.active.orEmpty()
    val open = academic.goals.filter { g ->
        !g.archived && g.horizon != "DAILY" && g.id !in off && Checkins.on(checkins, g.id, today) == null &&
            Checkins.asks(GoalType.fromName(g.type), targets.firstOrNull { it.id == g.targetId }?.kind)
    }
    if (open.isEmpty()) return
    Card {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text("Long-term check-in", style = MaterialTheme.typography.titleLarge, color = t.ink, modifier = Modifier.semantics { heading() })
            open.forEach { g ->
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(g.title, style = MaterialTheme.typography.titleMedium, color = t.ink)
                    Checkins.countdownText(Checkins.daysLeft(g.endDay?.let { LocalDate.ofEpochDay(it) }, today))?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = t.muted) }
                    CheckinRow(null, Checkins.streak(checkins, g.id, today)) { did, note -> vm.answerCheckin(g.id, today, did, note) }
                    TextButton(onClick = { vm.stopAsking(g.id) }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Stop asking about this goal") }
                }
            }
        }
    }
}

private fun defaultTitle(type: GoalType, threshold: Int, course: String?, target: String?): String = when (type) {
    GoalType.SEMESTER_AVERAGE -> "Semester average ${Grades.scoreText(threshold)} or higher"
    GoalType.ALL_COURSES_FLOOR -> "Every course at or above its floor"
    GoalType.COURSE_GRADE -> "${course ?: "Course"}: ${Grades.scoreText(threshold)} or higher"
    GoalType.TARGET_HIT_RATE -> "${target ?: "Target"}: ${threshold / 100}% of days"
    GoalType.STUDY_YEAR -> "${Grades.scoreText(threshold)} h of study this year" + (course?.let { " for $it" } ?: "")
    GoalType.STUDY_HOURS_WEEK -> "${Grades.scoreText(threshold)} h of study a week" + (course?.let { " for $it" } ?: "")
    GoalType.LESSON_ATTENDANCE -> "Attend ${threshold / 100}% of lessons"
    GoalType.PERFECT_DAY -> "Every target done today"
    GoalType.STUDY_TODAY -> "Study ${Grades.scoreText(threshold)} h today" + (course?.let { " for $it" } ?: "")
    GoalType.LESSONS_TODAY -> "Every lesson today attended"
    GoalType.TARGET_TODAY -> "${target ?: "Target"} done today"
}

/** Threshold shown in the units the type uses: grades and hours as "8", rates as "80". */
private fun thresholdText(type: GoalType, v: Int): String = when (type) {
    GoalType.TARGET_HIT_RATE, GoalType.LESSON_ATTENDANCE -> "${v / 100}"
    else -> Grades.scoreText(v)
}

private fun parseThreshold(type: GoalType, text: String): Int? = when (type) {
    GoalType.TARGET_HIT_RATE, GoalType.LESSON_ATTENDANCE -> text.trim().toIntOrNull()?.takeIf { it in 1..100 }?.times(100)
    GoalType.STUDY_YEAR -> text.trim().toIntOrNull()?.takeIf { it in 1..8784 }?.times(100)
    GoalType.STUDY_HOURS_WEEK, GoalType.STUDY_TODAY -> Grades.parseWeight(text)?.takeIf { it > 0 }
    else -> Grades.parseScore(text)?.takeIf { it > 0 }
}

@Composable
private fun GoalDialog(start: GoalEntity, state: TargetState, academic: AcademicState, onDismiss: () -> Unit, onSave: (GoalEntity) -> Unit, onDelete: (() -> Unit)?) {
    var type by rememberSaveable { mutableStateOf(GoalType.fromName(start.type) ?: GoalType.SEMESTER_AVERAGE) }
    var value by rememberSaveable { mutableStateOf(thresholdText(type, start.threshold)) }
    var course by rememberSaveable { mutableStateOf(start.courseId) }
    var target by rememberSaveable { mutableStateOf(start.targetId) }
    var title by rememberSaveable { mutableStateOf(start.title) }
    var end by rememberSaveable { mutableStateOf(start.endDay) }
    val context = androidx.compose.ui.platform.LocalContext.current
    val threshold = if (type.hasThreshold) parseThreshold(type, value) else 0
    val auto = defaultTitle(type, threshold ?: 0, academic.course(course)?.name, state.target(target ?: -1)?.name)
    val ok = threshold != null && (!type.needsCourse || course != null) && (!type.needsTarget || target != null)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (start.id == 0L) "New goal" else "Edit goal") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Long-term", style = MaterialTheme.typography.labelLarge)
                ChipRow(GoalType.entries.filter { !it.daily }, type, { it.label }, { type = it; value = thresholdText(it, defaultThreshold(it)) })
                Text("Today", style = MaterialTheme.typography.labelLarge)
                ChipRow(GoalType.entries.filter { it.daily }, type, { it.label }, { type = it; value = thresholdText(it, defaultThreshold(it)) })
                if (type.hasThreshold) OutlinedTextField(
                    value, { value = it.take(6) },
                    label = { Text(when (type) { GoalType.TARGET_HIT_RATE, GoalType.LESSON_ATTENDANCE -> "Percent"; GoalType.STUDY_YEAR -> "Whole hours this year"; GoalType.STUDY_HOURS_WEEK, GoalType.STUDY_TODAY -> "Hours"; else -> "Grade out of 10" }) },
                    isError = threshold == null, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth(),
                )
                if (type.needsCourse || type == GoalType.STUDY_YEAR || type == GoalType.STUDY_HOURS_WEEK || type == GoalType.STUDY_TODAY) {
                    Text(if (type.needsCourse) "Course" else "Course (optional)", style = MaterialTheme.typography.labelLarge)
                    ChipRow((if (type.needsCourse) emptyList() else listOf<Long?>(null)) + academic.activeCourses.map { it.id }, course, { academic.course(it)?.name ?: "All courses" }, { course = it })
                    if (type.needsCourse && academic.activeCourses.isEmpty()) Hint("Add a course first.", error = true)
                }
                if (type.needsTarget) {
                    Text("Target", style = MaterialTheme.typography.labelLarge)
                    ChipRow(state.active.map { it.id }, target, { id -> state.target(id)?.name ?: "" }, { target = it })
                    if (state.active.isEmpty()) Hint("Add a target first.", error = true)
                }
                if (type == GoalType.STUDY_YEAR) Hint("Counts course timer sessions from 1 January through 31 December. The routine widget tracks habits separately.")
                if (!type.daily && type != GoalType.STUDY_YEAR) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { pickDate(context, end?.let { LocalDate.ofEpochDay(it) } ?: LocalDate.now().plusDays(90), min = LocalDate.now()) { end = it.toEpochDay() } }, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text(end?.let { "Reach it by " + LocalDate.ofEpochDay(it).format(java.time.format.DateTimeFormatter.ofPattern("d MMM yyyy")) } ?: "Set a date to reach it by")
                    }
                    if (end != null) IconButton(onClick = { end = null }) { Icon(androidx.compose.material.icons.Icons.Filled.Close, contentDescription = "Remove the date") }
                }
                OutlinedTextField(title, { title = it.take(80) }, label = { Text("Name (optional)") }, placeholder = { Text(auto) }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            TextButton(enabled = ok, onClick = {
                onSave(start.copy(type = type.name, horizon = if (type.daily) "DAILY" else "LONG", threshold = threshold ?: 0, title = title.trim().ifBlank { auto },
                    courseId = if (type.needsCourse || type == GoalType.STUDY_YEAR || type == GoalType.STUDY_HOURS_WEEK || type == GoalType.STUDY_TODAY) course else null,
                    targetId = if (type.needsTarget) target else null,
                    endDay = if (type.daily || type == GoalType.STUDY_YEAR) null else end))
            }) { Text("Save") }
        },
        dismissButton = {
            Row {
                if (onDelete != null) TextButton(onClick = onDelete) { Text("Delete", color = MaterialTheme.colorScheme.error) }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
    )
}

private fun defaultThreshold(type: GoalType): Int = when (type) {
    GoalType.SEMESTER_AVERAGE, GoalType.COURSE_GRADE -> 800
    GoalType.TARGET_HIT_RATE -> 8000
    GoalType.LESSON_ATTENDANCE -> 9000
    GoalType.STUDY_YEAR -> 36500
    GoalType.STUDY_HOURS_WEEK -> 1000
    GoalType.STUDY_TODAY -> 200
    else -> 0
}

/** The Add sheet: what to add, each with a line saying what it is. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddSheet(onDismiss: () -> Unit, onTarget: () -> Unit, onCourse: () -> Unit, onPaste: () -> Unit, onLesson: () -> Unit, onGoal: () -> Unit) {
    val t = LocalTokens.current
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = t.card) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Add", style = MaterialTheme.typography.titleLarge, color = t.ink, modifier = Modifier.padding(bottom = 8.dp).semantics { heading() })
            AddOption("Target", "Wake up by 7:00, Run 10 km, 8,000 steps", onTarget)
            AddOption("Course from Moodle", "Paste the Evaluation System; the grading table is built for you", onPaste)
            AddOption("Course by hand", "Name, target and floor; add rows after", onCourse)
            AddOption("Lesson", "A weekly lesson, with \"Are you at the lesson?\" at its start", onLesson)
            AddOption("Goal", "Semester average 8+, every target done today…", onGoal)
        }
    }
}

@Composable
private fun AddOption(title: String, text: String, onClick: () -> Unit) {
    val t = LocalTokens.current
    Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).clickable(role = Role.Button) { onClick() }.padding(horizontal = 8.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.size(10.dp)) { drawCircle(t.accent) }
        Spacer(Modifier.width(16.dp))
        Column {
            Text(title, style = MaterialTheme.typography.titleMedium, color = t.ink)
            Text(text, style = MaterialTheme.typography.bodyMedium, color = t.muted)
        }
    }
}
