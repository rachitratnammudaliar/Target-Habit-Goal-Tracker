package com.rachitratnammudaliar.target.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.semantics.selected
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import com.rachitratnammudaliar.target.domain.DailyGuide
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rachitratnammudaliar.target.domain.Area
import com.rachitratnammudaliar.target.domain.AreaScores
import com.rachitratnammudaliar.target.domain.DayRange
import com.rachitratnammudaliar.target.domain.Freeze
import com.rachitratnammudaliar.target.domain.InsightRanges
import com.rachitratnammudaliar.target.domain.RadarMath
import com.rachitratnammudaliar.target.domain.ScoreRound
import com.rachitratnammudaliar.target.domain.Status
import com.rachitratnammudaliar.target.ui.theme.LocalTokens
import java.time.LocalDate

private val RADAR_AREAS = Area.entries.filter { it != Area.HOLD }

private enum class Span(val label: String) { TODAY("Today"), WEEK("Week"), CUSTOM("Custom"), CHARTS("Charts") }

private val CUSTOM_DAYS = listOf(14, 30, 60, 90)

/** How one area did over a range: done and due counts, frozen targets left out. */
private data class AreaResult(val area: Area, val done: Int, val due: Int) {
    val score: Double? get() = AreaScores.score(done, due)
}

private fun results(vm: TargetViewModel, state: TargetState, today: LocalDate, range: DayRange): List<AreaResult> {
    val metas = vm.metas.value
    val careerFrozen = Freeze.career(vm.modes.value, vm.examFreezesWork.value)
    val done = IntArray(RADAR_AREAS.size)
    val due = IntArray(RADAR_AREAS.size)
    for (day in range.days) {
        if (day.isAfter(today)) continue
        for (h in state.dueOn(day, today)) {
            val area = metas[h.id]?.area ?: continue
            val i = RADAR_AREAS.indexOf(area)
            if (i < 0) continue
            if (careerFrozen && area == Area.CAREER) continue
            due[i]++
            if (state.dayState(h, day, today).status == Status.DONE) done[i]++
        }
    }
    return RADAR_AREAS.mapIndexed { i, a -> AreaResult(a, done[i], due[i]) }
}

/**
 * Target 3.0 Insights: the life score and the radar of the six areas over Today, Week or a custom range,
 * how each area is scored, and the older charts under "Charts".
 */
@Composable
fun InsightsScreen(
    vm: TargetViewModel,
    state: TargetState,
    today: LocalDate,
    padding: PaddingValues,
    startOnCharts: Boolean,
    charts: @Composable () -> Unit,
) {
    val t = LocalTokens.current
    // Read these so the screen redraws when they change.
    vm.metas.collectAsStateWithLifecycle().value
    vm.modes.collectAsStateWithLifecycle().value
    vm.examFreezesWork.collectAsStateWithLifecycle().value
    var span by rememberSaveable { mutableIntStateOf(if (startOnCharts) Span.CHARTS.ordinal else Span.TODAY.ordinal) }
    var customIndex by rememberSaveable { mutableIntStateOf(1) }
    val current = Span.entries[span]

    Column(Modifier.fillMaxSize().padding(padding)) {
        Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                when (current) { Span.TODAY -> "Today"; Span.WEEK -> "Last 7 days"; Span.CUSTOM -> "Last ${CUSTOM_DAYS[customIndex]} days"; Span.CHARTS -> "Charts" },
                style = MaterialTheme.typography.labelLarge, color = t.muted,
            )
            Text("Insights", style = MaterialTheme.typography.headlineLarge.copy(fontFamily = FontFamily.Serif), color = t.ink, modifier = Modifier.semantics { heading() })
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Span.entries.forEach { s -> Pill(s.label, selected = s == current) { span = s.ordinal } }
            }
            if (current == Span.CUSTOM) Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CUSTOM_DAYS.forEachIndexed { i, d -> Pill("$d days", selected = i == customIndex, small = true) { customIndex = i } }
            }
        }
        if (current == Span.CHARTS) {
            Box(Modifier.weight(1f).fillMaxWidth()) { charts() }
            return@Column
        }
        val range = when (current) {
            Span.TODAY -> InsightRanges.today(today)
            Span.WEEK -> InsightRanges.week(today)
            else -> InsightRanges.custom(today, CUSTOM_DAYS[customIndex])
        }
        val now = results(vm, state, today, range)
        val before = if (current == Span.TODAY) null else results(vm, state, today, range.previous())
        val life = AreaScores.overall(now.map { it.score })
        val lifeBefore = before?.let { AreaScores.overall(it.map { r -> r.score }) }
        val delta = AreaScores.delta(life, lifeBefore)

        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item(key = "radar") {
                Card {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.Top) {
                            Column(Modifier.weight(1f)) {
                                Text("Life score", style = MaterialTheme.typography.labelLarge, color = t.muted)
                                Text(
                                    life?.let { ScoreRound.text(it) } ?: "–",
                                    style = MaterialTheme.typography.displayMedium.copy(fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold), color = t.ink,
                                )
                                Text("Average of your six areas, 0 to 10", style = MaterialTheme.typography.bodySmall, color = t.muted)
                            }
                            if (delta != null) Column(horizontalAlignment = Alignment.End) {
                                Text(delta, style = MaterialTheme.typography.titleLarge, color = if (delta.startsWith("-")) t.missed else t.done)
                                Text(if (current == Span.WEEK) "vs the 7 days before" else "vs before", style = MaterialTheme.typography.bodySmall, color = t.muted)
                            }
                        }
                        RadarChart(now.map { it.area.label }, now.map { it.score }, before?.map { it.score })
                        if (before != null) Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Legend(t.accent, filled = true, "This period")
                            Legend(t.muted, filled = false, "Before")
                        }
                    }
                }
            }
            item(key = "skips") {
                val log by vm.skipLog.collectAsStateWithLifecycle()
                val week = com.rachitratnammudaliar.target.domain.DayPlan.weekSkips(log, today)
                Card {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Skips this week", style = MaterialTheme.typography.labelLarge, color = t.muted)
                        if (week.isEmpty()) Text("None. Every plan held.", style = MaterialTheme.typography.bodyMedium, color = t.ink)
                        else com.rachitratnammudaliar.target.domain.SkipReason.entries.forEach { r ->
                            week[r]?.let { n -> Text("${r.label}: $n", style = MaterialTheme.typography.bodyMedium, color = if (r == com.rachitratnammudaliar.target.domain.SkipReason.NONE) t.missed else t.ink) }
                        }
                        Text("Only you see this. \"Skipped for now\" has no reason yet.", style = MaterialTheme.typography.bodySmall, color = t.muted)
                    }
                }
            }
            item(key = "how") {
                Text("How each area is scored", style = MaterialTheme.typography.titleLarge.copy(fontFamily = FontFamily.Serif), color = t.ink, modifier = Modifier.semantics { heading() })
            }
            if (current == Span.TODAY) item(key = "year") {
                val summary = androidx.compose.runtime.remember(state, today) {
                    val days = (1..today.dayOfYear).map { state.dayScore(today.withDayOfYear(it), today) }
                    val week = (6L downTo 0L).map { state.dayScore(today.minusDays(it), today) }
                    val prior = (13L downTo 7L).map { state.dayScore(today.minusDays(it), today) }
                    "${days.sumOf { it.done }} targets done across ${days.count { it.done > 0 }} days" to DailyGuide.trend(prior + week)
                }
                Card {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("${today.year} so far", style = MaterialTheme.typography.titleLarge, color = t.ink)
                        Text(summary.first, color = t.ink)
                        Text(summary.second, color = t.muted)
                    }
                }
            }

            items(now.size, key = { now[it].area.name }) { i ->
                val r = now[i]
                AreaScoreCard(r)
            }
        }
    }
}

@Composable
private fun Pill(label: String, selected: Boolean, small: Boolean = false, onClick: () -> Unit) {
    val t = LocalTokens.current
    Box(
        Modifier.heightIn(min = 48.dp).semantics { this.selected = selected }.clip(RoundedCornerShape(50))
            .background(if (selected) t.accent else t.card)
            .clickable(role = Role.Tab, onClickLabel = label, onClick = onClick)
            .padding(horizontal = if (small) 12.dp else 18.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = if (selected) t.onAccent else t.muted)
    }
}

@Composable
private fun Legend(color: Color, filled: Boolean, text: String) {
    val t = LocalTokens.current
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.size(10.dp).clip(RoundedCornerShape(50)).let { if (filled) it.background(color) else it.background(t.card).padding(2.dp).background(color) })
        Text(text, style = MaterialTheme.typography.bodySmall, color = t.muted)
    }
}

@Composable
private fun AreaScoreCard(r: AreaResult) {
    val t = LocalTokens.current
    val tint = Color(r.area.color)
    val score = r.score
    val low = score != null && score < 4.0
    Card {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(r.area.label, style = MaterialTheme.typography.titleMedium, color = t.ink, modifier = Modifier.weight(1f))
                Text(score?.let { ScoreRound.text(it) } ?: "–", style = MaterialTheme.typography.titleMedium, color = if (low) t.partly else t.ink)
            }
            Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(50)).background(t.line)) {
                val fraction = ((score ?: 0.0) / 10.0).toFloat().coerceIn(0f, 1f)
                if (fraction > 0f) Box(Modifier.fillMaxWidth(fraction).height(8.dp).clip(RoundedCornerShape(50)).background(if (low) t.partly else tint))
            }
            Text(
                if (r.due == 0) "Nothing due in this period" else "${r.done} of ${r.due} targets done",
                style = MaterialTheme.typography.bodySmall, color = t.muted,
            )
        }
    }
}

/** The six-area radar: rings, spokes, the area labels, this period filled and the period before as an outline. */
@Composable
fun RadarChart(labels: List<String>, scores: List<Double?>, before: List<Double?>?) {
    val t = LocalTokens.current
    val measurer = rememberTextMeasurer()
    val labelStyle = remember(t) { TextStyle(color = t.muted, fontSize = 12.sp) }
    val summary = labels.indices.joinToString(", ") { "${labels[it]} ${scores[it]?.let { s -> ScoreRound.text(s) } ?: "no data"}" }
    Canvas(Modifier.fillMaxWidth().height(260.dp).semantics { contentDescription = "Radar of your areas: $summary" }) {
        val n = labels.size
        val cx = size.width / 2
        val cy = size.height / 2
        val outer = minOf(size.width, size.height) / 2 - 36.dp.toPx()
        // Rings at 2.5, 5, 7.5 and 10.
        for (k in 1..4) {
            val path = Path()
            for (i in 0 until n) {
                val (x, y) = RadarMath.corner(i, n, cx, cy, outer * k / 4f)
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            path.close()
            drawPath(path, t.line, style = Stroke(width = 1.dp.toPx()))
        }
        for (i in 0 until n) {
            val (x, y) = RadarMath.corner(i, n, cx, cy, outer)
            drawLine(t.line, Offset(cx, cy), Offset(x, y), strokeWidth = 1.dp.toPx())
        }
        fun shape(values: List<Double?>): Path {
            val path = Path()
            for (i in 0 until n) {
                val (x, y) = RadarMath.corner(i, n, cx, cy, RadarMath.radiusFor(values[i], outer))
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            path.close()
            return path
        }
        if (before != null) drawPath(shape(before), t.muted, style = Stroke(width = 1.5.dp.toPx()))
        val now = shape(scores)
        drawPath(now, t.accent.copy(alpha = 0.55f))
        drawPath(now, t.accent, style = Stroke(width = 2.dp.toPx()))
        for (i in 0 until n) {
            val (x, y) = RadarMath.corner(i, n, cx, cy, RadarMath.radiusFor(scores[i], outer))
            drawCircle(t.accent, 3.5.dp.toPx(), Offset(x, y))
            val (lx, ly) = RadarMath.corner(i, n, cx, cy, outer + 20.dp.toPx())
            val layout = measurer.measure(labels[i], labelStyle)
            drawText(layout, topLeft = Offset(lx - layout.size.width / 2f, ly - layout.size.height / 2f))
        }
    }
}
