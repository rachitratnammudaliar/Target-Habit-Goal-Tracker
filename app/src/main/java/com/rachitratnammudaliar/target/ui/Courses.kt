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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.rachitratnammudaliar.target.data.Assessment
import com.rachitratnammudaliar.target.data.Course
import com.rachitratnammudaliar.target.data.Flag
import com.rachitratnammudaliar.target.domain.AssessmentStatus
import com.rachitratnammudaliar.target.domain.CourseSummary
import com.rachitratnammudaliar.target.domain.Grades
import com.rachitratnammudaliar.target.domain.Need
import com.rachitratnammudaliar.target.domain.PasteImport
import com.rachitratnammudaliar.target.domain.WeekStats
import com.rachitratnammudaliar.target.ui.theme.LocalTokens
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val deadlineFormat = DateTimeFormatter.ofPattern("EEE d MMM")

/** "7.09 average on the remaining 60%", calmly, for each kind of [Need]. */
fun needText(n: Need?, remainingWeight: Int): String = when (n) {
    null -> "Weights must total 100% first"
    is Need.Required -> "${Grades.showNeeded(n.score)} average on the remaining ${Grades.weightText(remainingWeight)}"
    Need.Secured -> "Already secured, whatever comes next"
    is Need.Impossible -> "Not reachable now. The best you can still get is ${Grades.showBest(n.best)}"
    is Need.Final -> "Final ${Grades.show(n.grade)}" + if (n.met) ", reached" else ", not reached"
}

/** The exam score needed, when the exam is all that's left. */
fun examNeedText(n: Need?): String = when (n) {
    null -> "Weights must total 100% first"
    is Need.Required -> "${Grades.showNeeded(n.score)} on the exam"
    Need.Secured -> "Secured: any exam score is enough"
    is Need.Impossible -> "Not reachable. The best now is ${Grades.showBest(n.best)}"
    is Need.Final -> "Final ${Grades.show(n.grade)}"
}

fun gradeLine(s: CourseSummary): String = when {
    s.complete -> "Final ${Grades.show(s.earned)}"
    s.average != null -> "${Grades.show(s.average)} so far"
    else -> "No grades yet"
} + if (s.provisional) " · provisional" else ""

/** Minutes studied per course from [from] to [to], from finished and running sessions. */
fun studyMinutes(academic: AcademicState, courseId: Long?, from: LocalDate, to: LocalDate, now: Long = System.currentTimeMillis()): Long {
    val zone = ZoneId.systemDefault()
    return academic.study.filter { courseId == null || it.courseId == courseId }.sumOf { s ->
        WeekStats.minutesByDay(s.startMillis, s.endMillis ?: now, zone).filterKeys { !it.isBefore(from) && !it.isAfter(to) }.values.sum()
    }
}

fun hoursText(minutes: Long): String = if (minutes < 60) "$minutes min" else "${minutes / 60} h ${minutes % 60} min".replace(" 0 min", "")

@Composable
fun CoursesScreen(vm: TargetViewModel, academic: AcademicState, today: LocalDate, padding: PaddingValues, onOpen: (Long) -> Unit, onPaste: () -> Unit, onTimetable: () -> Unit, onNew: () -> Unit) {
    val t = LocalTokens.current
    val courses = academic.activeCourses
    val summaries = courses.map { it to academic.summary(it) }
    val graded = summaries.mapNotNull { it.second.grade }
    val avg = Grades.semesterAverage(graded)
    LazyColumn(
        Modifier.fillMaxSize().background(t.bg),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding() + 8.dp, bottom = padding.calculateBottomPadding() + 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Text("Study", style = MaterialTheme.typography.headlineMedium, color = t.ink, modifier = Modifier.semantics { heading() })
        }
        item(key = "study-plan") {
            var expanded by rememberSaveable { mutableStateOf(false) }
            TextButton(onClick = { expanded = !expanded }, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(if (expanded) "Hide study plan" else "Topics & study timer")
            }
            if (expanded) StudyPickCard(vm, academic, today, today)
        }
        item {
            Card {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Semester overall (so far)", style = MaterialTheme.typography.labelLarge, color = t.muted)
                        Text(avg?.let { Grades.show(it) + " / 10" } ?: "–", style = MaterialTheme.typography.displayMedium, color = avg?.let { scoreColor((it.toBigDecimal(2, java.math.RoundingMode.HALF_UP).movePointRight(2)).toInt()) } ?: t.ink)
                        val provisional = summaries.any { it.second.provisional || (!it.second.complete && it.second.grade != null) }
                        Text(
                            when {
                                avg == null -> "Add grades to see it."
                                graded.size < courses.size -> "From ${graded.size} of ${courses.size} courses" + if (provisional) ", provisional" else ""
                                provisional -> "Provisional: some grades aren't final"
                                else -> "Plain average of ${courses.size} courses"
                            },
                            style = MaterialTheme.typography.bodyMedium, color = t.muted,
                        )
                    }
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onPaste, modifier = Modifier.heightIn(min = 48.dp).weight(1f)) { Text("Paste from Moodle") }
                OutlinedButton(onClick = onTimetable, modifier = Modifier.heightIn(min = 48.dp).weight(1f)) { Text("Timetable") }
            }
        }
        if (courses.isEmpty()) item {
            Card {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("No courses yet", style = MaterialTheme.typography.titleMedium, color = t.ink)
                    Text("Paste a course's Evaluation System from Moodle and the grading table is built for you, or add one by hand.", style = MaterialTheme.typography.bodyMedium, color = t.muted)
                    TextButton(onClick = onNew) { Text("Add a course by hand") }
                }
            }
        }
        items(summaries, key = { it.first.id }) { (c, s) ->
            val recheck = academic.assessments.count { it.courseId == c.id && Flag.fromName(it.flag) == Flag.RED }
            Card(Modifier.clickable(onClickLabel = "Open the table") { onOpen(c.id) }) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(c.name, style = MaterialTheme.typography.titleLarge, color = t.ink)
                            if (s.examFocus) Text("Exam focus", style = MaterialTheme.typography.labelMedium, color = t.accent)
                            if (recheck > 0) Text("$recheck to recheck", style = MaterialTheme.typography.labelMedium, color = t.missed)
                        }
                        val hundredths = s.grade?.toBigDecimal(2, java.math.RoundingMode.HALF_UP)?.movePointRight(2)?.toInt()
                        Text(s.grade?.let { Grades.show(it) + " / 10" } ?: "–", style = MaterialTheme.typography.headlineSmall, color = scoreColor(hundredths))
                    }
                    Text(gradeLine(s), style = MaterialTheme.typography.bodyMedium, color = t.muted)
                    if (!s.weightsOk) Text("Weights total ${Grades.weightText(s.totalWeight)}: open it to fix", style = MaterialTheme.typography.bodyMedium, color = t.partly)
                    val week = studyMinutes(academic, c.id, com.rachitratnammudaliar.target.domain.Goals.weekStart(today), today)
                    if (week > 0) Text("Studied ${hoursText(week)} this week", style = MaterialTheme.typography.bodySmall, color = t.muted)
                }
            }
        }
    }
}

@Composable
fun Pill(text: String, color: androidx.compose.ui.graphics.Color) {
    Text(
        text, style = MaterialTheme.typography.labelMedium, color = color,
        modifier = Modifier.clip(RoundedCornerShape(50)).border(1.dp, color, RoundedCornerShape(50)).padding(horizontal = 10.dp, vertical = 4.dp),
    )
}

/** On Today: each course's needed average for 10 and for its floor, or the exam score in focus mode. */
@Composable
fun CourseTodayCard(academic: AcademicState, onOpen: (Long) -> Unit) {
    val t = LocalTokens.current
    val rows = academic.activeCourses.map { it to academic.summary(it) }.filter { !it.second.complete && it.second.items.isNotEmpty() }
    if (rows.isEmpty()) return
    Card {
        Column(Modifier.padding(vertical = 8.dp)) {
            Text("Courses", style = MaterialTheme.typography.titleLarge, color = t.ink, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp).semantics { heading() })
            rows.take(4).forEach { (c, s) ->
                Column(Modifier.fillMaxWidth().clickable(onClickLabel = "Open ${c.name}") { onOpen(c.id) }.heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 8.dp)) {
                    Text(c.name + if (s.examFocus) " · exam focus" else "", style = MaterialTheme.typography.titleMedium, color = t.ink)
                    if (s.examFocus) {
                        Text("Exam for 10: ${examNeedText(s.forTen)}", style = MaterialTheme.typography.bodyMedium, color = t.muted)
                        Text("Exam for ${Grades.scoreText(c.floor)}: ${examNeedText(s.forFloor)}", style = MaterialTheme.typography.bodyMedium, color = t.muted)
                    } else {
                        Text("For 10: ${needText(s.forTen, s.remainingWeight)}", style = MaterialTheme.typography.bodyMedium, color = t.muted)
                        Text("For ${Grades.scoreText(c.floor)}: ${needText(s.forFloor, s.remainingWeight)}", style = MaterialTheme.typography.bodyMedium, color = t.muted)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CourseScreen(vm: TargetViewModel, academic: AcademicState, id: Long, onBack: () -> Unit, onPaste: () -> Unit) {
    val t = LocalTokens.current
    val course = academic.course(id)
    if (course == null) {
        LaunchedEffect(Unit) { onBack() }
        return
    }
    val rows = academic.table(id)
    val s = academic.summary(course)
    var editRow by remember { mutableStateOf<Assessment?>(null) }
    var editCourse by remember { mutableStateOf(false) }
    var showWorking by rememberSaveable { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var addTime by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = t.bg,
        topBar = {
            TopAppBar(
                title = { Text(course.name) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") } },
                actions = { IconButton(onClick = { editCourse = true }) { Icon(Icons.Filled.Edit, contentDescription = "Edit course, target and floor") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = t.bg),
            )
        },
    ) { padding ->
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding(), bottom = 48.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Card {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(gradeLine(s), style = MaterialTheme.typography.headlineMedium, color = t.ink)
                        Text(
                            "Earned ${Grades.show(s.earned)} of 10 from ${Grades.weightText(s.gradedWeight)} graded · target ${Grades.scoreText(course.target)} · floor ${Grades.scoreText(course.floor)}",
                            style = MaterialTheme.typography.bodyMedium, color = t.muted,
                        )
                    }
                }
            }
            if (!s.weightsOk && rows.isNotEmpty()) item {
                Card(Modifier.border(1.dp, t.partly, RoundedCornerShape(20.dp))) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Weights total ${Grades.weightText(s.totalWeight)}", style = MaterialTheme.typography.titleMedium, color = t.ink)
                        Text("They must total 100% before the needed scores can be worked out. Edit a row, or scale them all to 100% keeping their proportions.", style = MaterialTheme.typography.bodyMedium, color = t.muted)
                        Button(onClick = {
                            val scaled = Grades.scaleTo100(rows.map { it.weight })
                            vm.setWeights(rows.mapIndexed { i, r -> r.copy(weight = scaled[i]) })
                        }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Scale to 100%") }
                    }
                }
            }
            if (s.examFocus) item {
                Card(Modifier.border(2.dp, t.accent, RoundedCornerShape(20.dp))) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Focus on the final exam", style = MaterialTheme.typography.titleLarge, color = t.ink, modifier = Modifier.semantics { heading() })
                        Text("Everything else is graded. The exam is ${Grades.weightText(s.remainingWeight)} of the grade.", style = MaterialTheme.typography.bodyMedium, color = t.muted)
                        NeedRow("For your floor, ${Grades.scoreText(course.floor)}", examNeedText(s.forFloor))
                        if (course.target != Grades.TEN) NeedRow("For your target, ${Grades.scoreText(course.target)}", examNeedText(s.forTarget))
                    }
                }
            } else if (!s.complete && rows.isNotEmpty()) item {
                Card {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("What you need", style = MaterialTheme.typography.titleLarge, color = t.ink, modifier = Modifier.semantics { heading() })
                        NeedRow("For your floor, ${Grades.scoreText(course.floor)}", needText(s.forFloor, s.remainingWeight))
                        if (course.target != Grades.TEN) NeedRow("For your target, ${Grades.scoreText(course.target)}", needText(s.forTarget, s.remainingWeight))
                    }
                }
            }
            if (rows.isNotEmpty()) item {
                Card {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = { showWorking = !showWorking }, modifier = Modifier.heightIn(min = 48.dp)) { Text(if (showWorking) "Hide the working" else "Show the working") }
                        if (showWorking) {
                            Text(Grades.formula(s, course.floor), style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace), color = t.ink)
                            Text("earned = Σ score × weight ÷ 100\nneeded = (goal − earned) ÷ (remaining weight ÷ 100)", style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace), color = t.muted)
                            Text("Needed scores are rounded up, so reaching the number shown is always enough.", style = MaterialTheme.typography.bodySmall, color = t.muted)
                        }
                    }
                }
            }
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Grading table", style = MaterialTheme.typography.titleLarge, color = t.ink, modifier = Modifier.weight(1f).semantics { heading() })
                    Text(Grades.weightText(s.totalWeight), style = MaterialTheme.typography.titleMedium, color = if (s.weightsOk) t.muted else t.partly)
                }
            }
            items(rows, key = { "a" + it.id }) { a -> AssessmentRow(a, onRecheck = { vm.saveAssessment(a.copy(flag = if (Flag.fromName(a.flag) == Flag.RED) Flag.NONE.name else Flag.RED.name)) }) { editRow = a } }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { editRow = Assessment(courseId = id, name = "", weight = 0) }, modifier = Modifier.heightIn(min = 48.dp).weight(1f)) { Text("Add a row") }
                    OutlinedButton(onClick = onPaste, modifier = Modifier.heightIn(min = 48.dp).weight(1f)) { Text("Paste rows") }
                }
            }
            item { StudyCard(vm, academic, course) { addTime = true } }
            item {
                TextButton(onClick = { confirmDelete = true }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Delete this course", color = t.missed) }
            }
        }
    }

    editRow?.let { a -> AssessmentDialog(a, onDismiss = { editRow = null }, onSave = { vm.saveAssessment(it); editRow = null }, onDelete = if (a.id != 0L) ({ vm.deleteAssessment(a.id); editRow = null }) else null) }
    if (editCourse) CourseDialog(course, onDismiss = { editCourse = false }, onSave = { vm.saveCourse(it); editCourse = false })
    if (addTime) AddTimeDialog(onDismiss = { addTime = false }, onAdd = { day, m -> vm.addStudy(course.id, day, m); addTime = false })
    if (confirmDelete) AlertDialog(
        onDismissRequest = { confirmDelete = false },
        title = { Text("Delete ${course.name}?") },
        text = { Text("Its grading table and study time are deleted. Lessons stay in the timetable without a course. This can't be undone.") },
        confirmButton = { TextButton(onClick = { confirmDelete = false; vm.deleteCourse(course.id); onBack() }) { Text("Delete", color = t.missed) } },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
    )
}

@Composable
private fun NeedRow(label: String, text: String) {
    val t = LocalTokens.current
    Column(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = t.muted)
        Text(text, style = MaterialTheme.typography.titleMedium, color = t.ink)
    }
}

/** Green at 9.5 and above (it rounds to 10), the accent from 9.0, amber below that, plain with no score. */
@Composable
fun scoreColor(hundredths: Int?): androidx.compose.ui.graphics.Color {
    val t = LocalTokens.current
    return when {
        hundredths == null -> t.ink
        hundredths >= 950 -> t.done
        hundredths >= 900 -> t.accent
        else -> t.partly
    }
}

@Composable
private fun AssessmentRow(a: Assessment, onRecheck: () -> Unit, onClick: () -> Unit) {
    val t = LocalTokens.current
    val status = AssessmentStatus.fromName(a.status)
    val flag = Flag.fromName(a.flag)
    Card(Modifier.clickable(onClickLabel = "Edit ${a.name}") { onClick() }) {
        Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(a.name, style = MaterialTheme.typography.titleMedium, color = t.ink)
                    if (a.isExam) { Spacer(Modifier.width(8.dp)); Pill("Exam", t.muted) }
                    if (flag != Flag.NONE) {
                        Spacer(Modifier.width(8.dp))
                        Pill(if (flag == Flag.GREEN) "Checked" else "Recheck marks", if (flag == Flag.GREEN) t.done else t.missed)
                    }
                }
                if (a.details.isNotBlank()) Text(a.details, style = MaterialTheme.typography.bodyMedium, color = t.muted)
                Text(
                    listOfNotNull(Grades.weightText(a.weight), status.label, a.deadlineDay?.let { "due " + LocalDate.ofEpochDay(it).format(deadlineFormat) }).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall, color = t.muted,
                )
                if (flag != Flag.NONE && a.flagNote.isNotBlank()) Text(a.flagNote, style = MaterialTheme.typography.bodySmall, color = if (flag == Flag.GREEN) t.done else t.missed)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(a.score?.takeIf { status == AssessmentStatus.GRADED }?.let { Grades.scoreText(it) } ?: "–", style = MaterialTheme.typography.headlineSmall, color = scoreColor(a.score?.takeIf { status == AssessmentStatus.GRADED }))
                TextButton(onClick = onRecheck) { Text(if (flag == Flag.RED) "Rechecked" else "Recheck", style = MaterialTheme.typography.labelMedium) }
                if (a.provisional && a.score != null) Text("provisional", style = MaterialTheme.typography.labelSmall, color = t.partly)
            }
        }
    }
}

@Composable
private fun AssessmentDialog(start: Assessment, onDismiss: () -> Unit, onSave: (Assessment) -> Unit, onDelete: (() -> Unit)?) {
    val context = LocalContext.current
    var name by rememberSaveable { mutableStateOf(start.name) }
    var details by rememberSaveable { mutableStateOf(start.details) }
    var weight by rememberSaveable { mutableStateOf(if (start.weight > 0) Grades.scoreText(start.weight) else "") }
    var status by rememberSaveable { mutableStateOf(start.status) }
    var score by rememberSaveable { mutableStateOf(start.score?.let { Grades.scoreText(it) } ?: "") }
    var provisional by rememberSaveable { mutableStateOf(start.provisional) }
    var exam by rememberSaveable { mutableStateOf(start.isExam) }
    var deadline by rememberSaveable { mutableStateOf(start.deadlineDay) }
    var flag by rememberSaveable { mutableStateOf(start.flag) }
    var note by rememberSaveable { mutableStateOf(start.flagNote) }
    val w = Grades.parseWeight(weight)
    val sc = if (score.isBlank()) null else Grades.parseScore(score)
    val scoreBad = score.isNotBlank() && sc == null
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (start.id == 0L) "New row" else "Edit ${start.name}") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(name, { name = it.take(60) }, label = { Text("Name") }, placeholder = { Text("As1, LW1, Exam") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(details, { details = it.take(120) }, label = { Text("Topic (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(
                    weight, { weight = it.filter { c -> c.isDigit() || c == '.' || c == ',' }.take(6) }, label = { Text("Weight %") },
                    isError = weight.isNotBlank() && w == null, supportingText = { Text("0 to 100, up to two decimals") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth(),
                )
                Text("Status", style = MaterialTheme.typography.labelLarge)
                ChipRow(AssessmentStatus.entries.map { it.name }, status, { AssessmentStatus.fromName(it).label }, { status = it })
                OutlinedTextField(
                    score, { score = it.filter { c -> c.isDigit() || c == '.' || c == ',' }.take(5); if (it.isNotBlank()) status = AssessmentStatus.GRADED.name },
                    label = { Text("Score out of 10") }, isError = scoreBad, supportingText = { Text(if (scoreBad) "0 to 10, up to two decimals" else "Entering a score marks it graded") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth(),
                )
                SwitchRow("Provisional", "Not final yet; averages say so", provisional) { provisional = it }
                SwitchRow("Final exam", "Turns on exam focus once everything else is graded", exam) { exam = it }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { pickDate(context, deadline?.let { LocalDate.ofEpochDay(it) } ?: LocalDate.now().plusDays(7)) { deadline = it.toEpochDay() } }, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text(deadline?.let { "Due " + LocalDate.ofEpochDay(it).format(deadlineFormat) } ?: "Add a deadline")
                    }
                    if (deadline != null) IconButton(onClick = { deadline = null }) { Icon(Icons.Filled.Close, contentDescription = "Remove the deadline") }
                }
                Text("Marked for review", style = MaterialTheme.typography.labelLarge)
                ChipRow(Flag.entries.map { it.name }, flag, { when (it) { "GREEN" -> "Checked, fine"; "RED" -> "Recheck marks"; else -> "None" } }, { flag = it })
                if (flag != Flag.NONE.name) OutlinedTextField(note, { note = it.take(300) }, label = { Text("Note") }, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank() && w != null && !scoreBad, onClick = {
                val st = if (sc != null) AssessmentStatus.GRADED.name else if (status == AssessmentStatus.GRADED.name) AssessmentStatus.DONE.name else status
                onSave(start.copy(name = name.trim(), details = details.trim(), weight = w!!, status = st, score = sc, provisional = provisional && sc != null, isExam = exam, deadlineDay = deadline, flag = flag, flagNote = if (flag == Flag.NONE.name) "" else note.trim()))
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

@Composable
fun CourseDialog(start: Course, onDismiss: () -> Unit, onSave: (Course) -> Unit) {
    var name by rememberSaveable { mutableStateOf(start.name) }
    var semester by rememberSaveable { mutableStateOf(start.semester) }
    var target by rememberSaveable { mutableStateOf(Grades.scoreText(start.target)) }
    var floor by rememberSaveable { mutableStateOf(Grades.scoreText(start.floor)) }
    val tg = Grades.parseScore(target)
    val fl = Grades.parseScore(floor)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (start.id == 0L) "New course" else "Edit course") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(name, { name = it.take(80) }, label = { Text("Course") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(semester, { semester = it.take(40) }, label = { Text("Semester (optional)") }, placeholder = { Text("Autumn 2026") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(target, { target = it.take(5) }, label = { Text("Target") }, isError = tg == null, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f))
                    OutlinedTextField(floor, { floor = it.take(5) }, label = { Text("Floor") }, isError = fl == null, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f))
                }
                Hint("Target is the grade you aim for (default 10). Floor is the lowest you'd accept (default 8).")
            }
        },
        confirmButton = { TextButton(enabled = name.isNotBlank() && tg != null && fl != null, onClick = { onSave(start.copy(name = name.trim(), semester = semester.trim(), target = tg!!, floor = fl!!)) }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun StudyCard(vm: TargetViewModel, academic: AcademicState, course: Course, onAddTime: () -> Unit) {
    val t = LocalTokens.current
    val running = academic.running
    val mine = running?.courseId == course.id
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(mine) { while (mine) { now = System.currentTimeMillis(); delay(1000) } }
    val today = LocalDate.now()
    val week = studyMinutes(academic, course.id, com.rachitratnammudaliar.target.domain.Goals.weekStart(today), today, now)
    val total = studyMinutes(academic, course.id, LocalDate.MIN.plusDays(1), today, now)
    Card {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Study timer", style = MaterialTheme.typography.titleLarge, color = t.ink, modifier = Modifier.semantics { heading() })
            if (mine) {
                val sec = (now - running!!.startMillis) / 1000
                Text("%d:%02d:%02d".format(sec / 3600, sec % 3600 / 60, sec % 60), style = MaterialTheme.typography.displaySmall, color = t.accent, modifier = Modifier.semantics { contentDescription = "Running, ${sec / 60} minutes" })
            }
            Text("This week ${hoursText(week)} · in total ${hoursText(total)}", style = MaterialTheme.typography.bodyMedium, color = t.muted)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (mine) Button(onClick = { vm.stopStudy() }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Stop") }
                else Button(onClick = { vm.startStudy(course.id) }, modifier = Modifier.heightIn(min = 48.dp)) { Text(if (running != null) "Switch to this course" else "Start") }
                OutlinedButton(onClick = onAddTime, modifier = Modifier.heightIn(min = 48.dp)) { Text("Add time by hand") }
            }
            if (running != null && !mine) Text("Running for ${academic.course(running.courseId)?.name}.", style = MaterialTheme.typography.bodySmall, color = t.muted)
        }
    }
}

@Composable
private fun AddTimeDialog(onDismiss: () -> Unit, onAdd: (LocalDate, Int) -> Unit) {
    val context = LocalContext.current
    var day by rememberSaveable { mutableStateOf(LocalDate.now().toEpochDay()) }
    var text by rememberSaveable { mutableStateOf("") }
    val hours = com.rachitratnammudaliar.target.domain.Amounts.parseHours(text)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add study time") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = { pickDate(context, LocalDate.ofEpochDay(day), max = LocalDate.now()) { day = it.toEpochDay() } }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(LocalDate.ofEpochDay(day).format(deadlineFormat))
                }
                OutlinedTextField(text, { text = it.take(6) }, label = { Text("How long") }, placeholder = { Text("1:30 or 1.5") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = { TextButton(enabled = hours != null && hours > 0, onClick = { onAdd(LocalDate.ofEpochDay(day), Math.round(hours!! * 60).toInt()) }) { Text("Add") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** Paste the Moodle "Evaluation System" text; check the rows; confirm to create the course (or add to one). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PasteScreen(vm: TargetViewModel, academic: AcademicState, intoCourse: Long?, onBack: () -> Unit, onDone: (Long) -> Unit) {
    val t = LocalTokens.current
    val existing = academic.course(intoCourse)
    var name by rememberSaveable { mutableStateOf("") }
    var text by rememberSaveable { mutableStateOf("") }
    var removed by rememberSaveable { mutableStateOf(setOf<Int>()) }
    var examFlips by rememberSaveable { mutableStateOf(setOf<Int>()) }
    val parsed = remember(text) { PasteImport.parse(text) }
    val rows = parsed.items.mapIndexedNotNull { i, r -> if (i in removed) null else if (i in examFlips) r.copy(isExam = !r.isExam) else r }
    val total = rows.sumOf { it.weight } + (existing?.let { academic.table(it.id).sumOf { a -> a.weight } } ?: 0)
    Scaffold(
        containerColor = t.bg,
        topBar = {
            TopAppBar(
                title = { Text(if (existing != null) "Paste rows into ${existing.name}" else "Paste from Moodle") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = t.bg),
            )
        },
    ) { padding ->
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding(), bottom = 48.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (existing == null) item {
                OutlinedTextField(name, { name = it.take(80) }, label = { Text("Course name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
            item {
                OutlinedTextField(
                    text, { text = it.take(8000); removed = emptySet(); examFlips = emptySet() },
                    label = { Text("Evaluation System text") },
                    placeholder = { Text("As1 Operators, Expressions (5%) 3 week\nExam (40%)") },
                    minLines = 5, modifier = Modifier.fillMaxWidth(),
                )
                Hint("Copy the table from the course page in Moodle and paste it here. Weeks are ignored.")
            }
            if (rows.isNotEmpty()) item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${rows.size} rows", style = MaterialTheme.typography.titleLarge, color = t.ink, modifier = Modifier.weight(1f))
                    Text("Total ${Grades.weightText(total)}", style = MaterialTheme.typography.titleMedium, color = if (total == Grades.FULL) t.done else t.partly)
                }
                if (total != Grades.FULL) Hint("Weights should total 100%. You can still save and fix them after.", error = false)
            }
            items(parsed.items.indices.filter { it !in removed }, key = { "p$it" }) { i ->
                val r = parsed.items[i].let { if (i in examFlips) it.copy(isExam = !it.isExam) else it }
                Card {
                    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(start = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
                            Text(r.name + if (r.isExam) " · exam" else "", style = MaterialTheme.typography.titleMedium, color = t.ink)
                            if (r.details.isNotBlank()) Text(r.details, style = MaterialTheme.typography.bodyMedium, color = t.muted)
                        }
                        Text(Grades.weightText(r.weight), style = MaterialTheme.typography.titleMedium, color = t.ink)
                        TextButton(onClick = { examFlips = if (i in examFlips) examFlips - i else examFlips + i }, modifier = Modifier.heightIn(min = 48.dp)) { Text(if (r.isExam) "Not exam" else "Exam") }
                        IconButton(onClick = { removed = removed + i }) { Icon(Icons.Filled.Close, contentDescription = "Remove ${r.name}") }
                    }
                }
            }
            if (parsed.skipped.isNotEmpty()) item {
                Text("Lines without a weight, left out: " + parsed.skipped.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = t.muted)
            }
            item {
                Button(
                    enabled = rows.isNotEmpty() && (existing != null || name.isNotBlank()),
                    onClick = {
                        if (existing != null) {
                            vm.addRows(existing.id, rows)
                            onDone(existing.id)
                        } else {
                            vm.importCourse(Course(name = name.trim()), rows) { onDone(it) }
                        }
                    },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                ) { Text(if (existing != null) "Add ${rows.size} rows" else "Create the course with ${rows.size} rows") }
            }
        }
    }
}
