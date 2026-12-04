package com.rachitratnammudaliar.target.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.rachitratnammudaliar.target.data.goal
import com.rachitratnammudaliar.target.data.kindValue
import com.rachitratnammudaliar.target.domain.CourseWeek
import com.rachitratnammudaliar.target.domain.DayRules
import com.rachitratnammudaliar.target.domain.DeadlineSoon
import com.rachitratnammudaliar.target.domain.Goals
import com.rachitratnammudaliar.target.domain.Kind
import com.rachitratnammudaliar.target.domain.Review
import com.rachitratnammudaliar.target.domain.ReviewInput
import com.rachitratnammudaliar.target.domain.Reviewer
import com.rachitratnammudaliar.target.domain.TargetWeek
import com.rachitratnammudaliar.target.domain.WeekStats
import com.rachitratnammudaliar.target.ui.theme.LocalTokens
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private val rangeFormat = DateTimeFormatter.ofPattern("d MMM")

/** The week the Sunday review covers: this week on Sunday, otherwise last week. */
fun reviewWeek(today: LocalDate): LocalDate = Goals.weekStart(today).let { if (today.dayOfWeek == DayOfWeek.SUNDAY) it else it.minusWeeks(1) }

fun buildReview(state: TargetState, academic: AcademicState, monday: LocalDate, today: LocalDate): Review {
    val sunday = monday.plusDays(6)
    val end = minOf(sunday, today)
    val targets = state.active.map { t ->
        val g = t.goal()
        TargetWeek(
            t.name,
            DayRules.hitRate(g, state.logsByDay(t.id), monday, end, today, state.rulesFrom),
            DayRules.hitRate(g, state.logsByDay(t.id), monday.minusWeeks(1), monday.minusDays(1), today, state.rulesFrom),
            t.kindValue(), t.minValue > 0, t.timed,
        )
    }
    val perfect = (0L..6L).map { monday.plusDays(it) }.filter { !it.isAfter(today) }.count { state.dayScore(it, today).perfect }
    val courses = academic.activeCourses.map { c ->
        CourseWeek(c.name, studyMinutes(academic, c.id, monday, end), studyMinutes(academic, c.id, monday.minusWeeks(1), monday.minusDays(1)))
    }
    val marks = academic.marks.filter { it.epochDay in monday.toEpochDay()..end.toEpochDay() }
    val nextMonday = sunday.plusDays(1)
    val deadlines = academic.assessments.filter { it.deadlineDay != null && it.deadlineDay in nextMonday.toEpochDay()..nextMonday.plusDays(6).toEpochDay() && it.status != "GRADED" }
        .map { DeadlineSoon(it.name, academic.course(it.courseId)?.name.orEmpty(), LocalDate.ofEpochDay(it.deadlineDay!!), it.status != "NOT_STARTED") }
    val flags = academic.assessments.filter { it.flag == "RED" }.map { a -> "${a.name} in ${academic.course(a.courseId)?.name.orEmpty()}" + (a.flagNote.takeIf { it.isNotBlank() }?.let { ": $it" } ?: "") }
    return Reviewer.review(ReviewInput(monday, targets, perfect, courses, marks.count { it.status == "DONE" }, marks.count { it.status == "MISSED" }, deadlines, flags))
}

@Composable
fun WeekScreen(state: TargetState, academic: AcademicState, today: LocalDate, padding: PaddingValues, onReview: () -> Unit) {
    val t = LocalTokens.current
    var mondayEpoch by rememberSaveable { mutableLongStateOf(Goals.weekStart(today).toEpochDay()) }
    val monday = LocalDate.ofEpochDay(mondayEpoch)
    val sunday = monday.plusDays(6)
    val end = minOf(sunday, today)
    val days = (0L..6L).map { monday.plusDays(it) }
    LazyColumn(
        Modifier.fillMaxSize().background(t.bg),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding() + 8.dp, bottom = padding.calculateBottomPadding() + 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { mondayEpoch -= 7 }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Previous week") }
                Column(Modifier.weight(1f).semantics(mergeDescendants = true) { heading() }, horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(if (monday == Goals.weekStart(today)) "This week" else "Week of ${monday.format(rangeFormat)}", style = MaterialTheme.typography.headlineMedium, color = t.ink)
                    Text("${monday.format(rangeFormat)} – ${sunday.format(rangeFormat)}", style = MaterialTheme.typography.bodyMedium, color = t.muted)
                }
                IconButton(onClick = { mondayEpoch += 7 }, enabled = sunday.isBefore(today)) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Next week") }
            }
        }
        item {
            // The whole week's progress: every target due from Monday to today.
            val scores = days.filter { !it.isAfter(today) }.map { state.dayScore(it, today) }
            val due = scores.sumOf { it.due }
            val done = scores.sumOf { it.done }
            Card {
                Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Text(if (due == 0) "–" else "${done * 100 / due}%", style = MaterialTheme.typography.displayMedium, color = t.ink)
                    Column {
                        Text("Week progress", style = MaterialTheme.typography.titleMedium, color = t.ink)
                        Text(if (due == 0) "Nothing was due yet." else "$done of $due targets done so far", style = MaterialTheme.typography.bodyMedium, color = t.muted)
                    }
                }
            }
        }
        item {
            val rw = reviewWeek(today)
            Card(Modifier.clickable(onClickLabel = "Open the review") { onReview() }) {
                Column(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(16.dp)) {
                    Text("Sunday review", style = MaterialTheme.typography.titleLarge, color = t.ink)
                    Text("What worked, what slipped and one change, for ${rw.format(rangeFormat)} – ${rw.plusDays(6).format(rangeFormat)}.", style = MaterialTheme.typography.bodyMedium, color = t.muted)
                }
            }
        }
        item {
            Card {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Targets done per day", style = MaterialTheme.typography.titleMedium, color = t.ink, modifier = Modifier.semantics { heading() })
                    DayBars(days.map { d ->
                        val s = state.dayScore(d, today)
                        val rest = state.isRestDay(d, today)
                        val name = d.dayOfWeek.name.lowercase().replaceFirstChar { it.uppercase() }
                        DayBar(
                            d.dayOfWeek.name.take(1), if (rest) 1f else if (d.isAfter(today)) 0f else s.fraction, s.perfect && !d.isAfter(today) && !rest,
                            weekend = d.dayOfWeek == DayOfWeek.SATURDAY || d.dayOfWeek == DayOfWeek.SUNDAY, today = d == today,
                            description = if (rest) "$name: rest day" else "$name: ${s.done} of ${s.due} done" + if (s.perfect) ", perfect day" else "",
                            rest = rest,
                        )
                    }, height = 96.dp)
                    Text("Grey bars are the weekend schedule. Green is a perfect day.", style = MaterialTheme.typography.bodySmall, color = t.muted)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        androidx.compose.foundation.layout.Box(Modifier.width(14.dp).height(14.dp).background(t.rest, androidx.compose.foundation.shape.RoundedCornerShape(7.dp)))
                        Text("A full bar in this colour is a rest day.", style = MaterialTheme.typography.bodySmall, color = t.muted)
                    }
                }
            }
        }
        item {
            val weeks = WeekStats.lastWeeks(state.goals, end, state.rulesFrom)
            Card {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Last 6 weeks", style = MaterialTheme.typography.titleMedium, color = t.ink, modifier = Modifier.semantics { heading() })
                    LineChart(weeks.map { it.second.fraction?.toFloat() }, weeks.map { it.first.format(rangeFormat) })
                    Text("Share of days done, across all targets. Lines at 0%, 50% and 100%.", style = MaterialTheme.typography.bodySmall, color = t.muted)
                }
            }
        }
        item {
            Card {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Hit rate per target", style = MaterialTheme.typography.titleMedium, color = t.ink, modifier = Modifier.semantics { heading() })
                    if (state.active.isEmpty()) Text("No targets yet.", style = MaterialTheme.typography.bodyMedium, color = t.muted)
                    state.active.forEach { h ->
                        val r = DayRules.hitRate(h.goal(), state.logsByDay(h.id), monday, end, today, state.rulesFrom)
                        RateRow("${h.emoji} ${h.name}", r.fraction?.toFloat(), if (r.counted == 0) "–" else "${r.done}/${r.counted}")
                    }
                }
            }
        }
        item {
            val courses = academic.activeCourses.map { it to studyMinutes(academic, it.id, monday, end) }
            val max = courses.maxOfOrNull { it.second }?.coerceAtLeast(60) ?: 60
            Card {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Study hours per course", style = MaterialTheme.typography.titleMedium, color = t.ink, modifier = Modifier.semantics { heading() })
                    if (courses.isEmpty()) Text("Add courses and use the study timer to see this.", style = MaterialTheme.typography.bodyMedium, color = t.muted)
                    courses.forEach { (c, m) -> RateRow(c.name, m.toFloat() / max, hoursText(m)) }
                }
            }
        }
    }
}

@Composable
private fun RateRow(label: String, fraction: Float?, value: String) {
    val t = LocalTokens.current
    Column(Modifier.fillMaxWidth().semantics(mergeDescendants = true) { contentDescription = "$label: $value" }, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row {
            Text(label, style = MaterialTheme.typography.bodyLarge, color = t.ink, modifier = Modifier.weight(1f))
            Text(value, style = MaterialTheme.typography.bodyLarge, color = t.muted)
        }
        Canvas(Modifier.fillMaxWidth().height(8.dp)) {
            val r = CornerRadius(size.height / 2, size.height / 2)
            drawRoundRect(t.line, cornerRadius = r)
            val f = (fraction ?: 0f).coerceIn(0f, 1f)
            if (f > 0f) drawRoundRect(t.accent, size = Size(size.width * f, size.height), cornerRadius = r)
        }
    }
}

/** A plain line of weekly rates (0–1); weeks with nothing to count leave a gap. */
@Composable
fun LineChart(values: List<Float?>, labels: List<String>) {
    val t = LocalTokens.current
    val desc = labels.zip(values).joinToString("; ") { (l, v) -> "$l: " + (v?.let { "${(it * 100).toInt()}%" } ?: "nothing to count") }
    Column(Modifier.semantics(mergeDescendants = true) { contentDescription = "Weekly share of days done. $desc" }) {
        Canvas(Modifier.fillMaxWidth().height(120.dp).padding(vertical = 8.dp)) {
            val w = size.width
            val h = size.height
            listOf(0f, 0.5f, 1f).forEach { y -> drawLine(t.line, Offset(0f, h * (1 - y)), Offset(w, h * (1 - y)), strokeWidth = 1.dp.toPx()) }
            val step = if (values.size > 1) w / (values.size - 1) else w
            val path = Path()
            var started = false
            values.forEachIndexed { i, v ->
                if (v == null) { started = false; return@forEachIndexed }
                val p = Offset(i * step, h * (1 - v))
                if (!started) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
                started = true
            }
            drawPath(path, t.accent, style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round))
            values.forEachIndexed { i, v -> if (v != null) drawCircle(t.accent, 5.dp.toPx(), Offset(i * step, h * (1 - v))) }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            labels.forEach { Text(it, style = MaterialTheme.typography.labelSmall, color = t.muted) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReviewScreen(state: TargetState, academic: AcademicState, today: LocalDate, onBack: () -> Unit) {
    val t = LocalTokens.current
    val monday = reviewWeek(today)
    val r = buildReview(state, academic, monday, today)
    Scaffold(
        containerColor = t.bg,
        topBar = {
            TopAppBar(
                title = { Text("Sunday review") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = t.bg),
            )
        },
    ) { padding ->
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding(), bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item { Text("${monday.format(rangeFormat)} – ${monday.plusDays(6).format(rangeFormat)} · from your own data only", style = MaterialTheme.typography.bodyMedium, color = t.muted) }
            item { ReviewList("What worked", r.worked, t.done) }
            item { ReviewList("What slipped", r.slipped, t.missed) }
            item {
                Card(Modifier.background(t.card)) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("One change for next week", style = MaterialTheme.typography.titleLarge, color = t.ink, modifier = Modifier.semantics { heading() })
                        Text(r.suggestion, style = MaterialTheme.typography.bodyLarge, color = t.ink)
                    }
                }
            }
        }
    }
}

@Composable
private fun ReviewList(title: String, lines: List<String>, color: androidx.compose.ui.graphics.Color) {
    val t = LocalTokens.current
    Card {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleLarge, color = t.ink, modifier = Modifier.semantics { heading() })
            lines.forEach { l ->
                Row(verticalAlignment = Alignment.Top) {
                    Canvas(Modifier.padding(top = 8.dp).width(8.dp).height(8.dp)) { drawCircle(color) }
                    Text(l, style = MaterialTheme.typography.bodyLarge, color = t.ink, modifier = Modifier.padding(start = 12.dp))
                }
            }
        }
    }
}
