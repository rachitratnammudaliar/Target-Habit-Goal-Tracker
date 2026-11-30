package com.rachitratnammudaliar.target.ui

import android.app.TimePickerDialog
import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.rachitratnammudaliar.target.domain.Result
import java.time.format.DateTimeFormatter

/* ============================ Theme ============================ */

private val Light = lightColorScheme(
    primary = Color(0xFF8E1B45),
    onPrimary = Color(0xFFFDF6F7),
    primaryContainer = Color(0xFFF6D9E2),
    onPrimaryContainer = Color(0xFF3A0A1D),
    secondaryContainer = Color(0xFFEBD3D9),
    onSecondaryContainer = Color(0xFF2A0E18),
    background = Color(0xFFF5E9EC),
    onBackground = Color(0xFF2A0E18),
    surface = Color(0xFFF5E9EC),
    onSurface = Color(0xFF2A0E18),
    onSurfaceVariant = Color(0xFF6B4452),
    outlineVariant = Color(0xFFD9BCC5),
    surfaceContainerLow = Color(0xFFFDF6F7),
    surfaceContainer = Color(0xFFEFDDE2),
    error = Color(0xFFB3303F),
)

private val Dark = darkColorScheme(
    primary = Color(0xFFFF6FA1),
    onPrimary = Color(0xFF17080E),
    primaryContainer = Color(0xFF5A1E37),
    onPrimaryContainer = Color(0xFFFFD9E5),
    secondaryContainer = Color(0xFF432030),
    onSecondaryContainer = Color(0xFFFBEFF2),
    background = Color(0xFF17080E),
    onBackground = Color(0xFFFBEFF2),
    surface = Color(0xFF17080E),
    onSurface = Color(0xFFFBEFF2),
    onSurfaceVariant = Color(0xFFD1A9B5),
    outlineVariant = Color(0xFF5C3243),
    surfaceContainerLow = Color(0xFF26111A),
    surfaceContainer = Color(0xFF30161F),
    error = Color(0xFFFF7A7A),
)

@Composable
fun TargetTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) Dark else Light, typography = AppTypography, content = content)
}

val dayTitle: DateTimeFormatter = DateTimeFormatter.ofPattern("EEEE, d MMM")
val shortDate: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM")
val longDate: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM yyyy")

/** Colours for each result, the same in the charts, heatmaps and cards. */
@Composable
fun resultColor(r: Result): Color {
    val dark = isSystemInDarkTheme()
    return when (r) {
        Result.DONE -> if (dark) Color(0xFF6FD3A0) else Color(0xFF1F6B45)
        Result.OVER -> if (dark) Color(0xFF67E8F9) else Color(0xFF0E7490)
        Result.GOOD -> if (dark) Color(0xFFA3E635) else Color(0xFF4D7C0F)
        Result.LATE, Result.PARTIAL -> if (dark) Color(0xFFF2B84B) else Color(0xFF8A5A00)
        Result.MISSED -> if (dark) Color(0xFFFF7A7A) else Color(0xFFB3303F)
        Result.SKIPPED -> if (dark) Color(0xFFD1A9B5) else Color(0xFF6B4452)
        Result.PENDING -> MaterialTheme.colorScheme.outlineVariant
        Result.OFF -> MaterialTheme.colorScheme.surfaceContainer
    }
}

/* ============================ Bits ============================ */

@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(text, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold, modifier = modifier.padding(top = 4.dp))
}

@Composable
fun Hint(text: String, error: Boolean = false) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = if (error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
fun <T> ChipRow(options: List<T>, selected: T?, label: (T) -> String, onSelect: (T) -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { o ->
            FilterChip(
                selected = o == selected,
                onClick = { onSelect(o) },
                label = { Text(label(o)) },
                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer),
            )
        }
    }
}

@Composable
fun SwitchRow(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { onChange(!checked) }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
fun NumberField(value: String, onChange: (String) -> Unit, label: String, isError: Boolean = false, error: String = "", modifier: Modifier = Modifier.fillMaxWidth()) {
    OutlinedTextField(
        value = value,
        onValueChange = { input -> onChange(input.filter { it.isDigit() || it == '.' || it == ',' }.take(10)) },
        label = { Text(label) },
        singleLine = true,
        isError = isError,
        supportingText = if (isError && error.isNotEmpty()) ({ Text(error) }) else null,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = modifier,
    )
}

/** A number with a label underneath. */
@Composable
fun StatTile(value: String, label: String, modifier: Modifier = Modifier) {
    Column(modifier.clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surface.copy(alpha = 0.6f)).padding(horizontal = 12.dp, vertical = 10.dp)) {
        Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, maxLines = 1)
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
    }
}

/** The target's emoji on a soft circle, coloured by how today is going. */
@Composable
fun EmojiBadge(emoji: String, tint: Color, size: Dp = 46.dp) {
    Box(Modifier.size(size).clip(CircleShape).background(tint.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
        Text(emoji, style = MaterialTheme.typography.titleLarge)
    }
}

fun pickDate(context: Context, date: java.time.LocalDate, min: java.time.LocalDate? = null, max: java.time.LocalDate? = null, onPicked: (java.time.LocalDate) -> Unit) {
    val dialog = android.app.DatePickerDialog(context, { _, y, m, d -> onPicked(java.time.LocalDate.of(y, m + 1, d)) }, date.year, date.monthValue - 1, date.dayOfMonth)
    val zone = java.time.ZoneId.systemDefault()
    min?.let { dialog.datePicker.minDate = it.atStartOfDay(zone).toInstant().toEpochMilli() }
    max?.let { dialog.datePicker.maxDate = it.atStartOfDay(zone).toInstant().toEpochMilli() }
    dialog.show()
}

fun pickTime(context: Context, minutes: Int, onPicked: (Int) -> Unit) {
    TimePickerDialog(context, { _, h, m -> onPicked(h * 60 + m) }, minutes / 60, minutes % 60, true).show()
}

/* ============================ Charts ============================ */

/** A ring that fills as targets are done. */
@Composable
fun ProgressRing(fraction: Float, size: Dp = 84.dp, stroke: Dp = 10.dp, label: @Composable () -> Unit) {
    val track = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)
    val fill = MaterialTheme.colorScheme.primary
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(size)) {
            val s = stroke.toPx()
            val box = Size(this.size.width - s, this.size.height - s)
            drawArc(track, 0f, 360f, false, Offset(s / 2, s / 2), box, style = Stroke(s))
            drawArc(fill, -90f, 360f * fraction.coerceIn(0f, 1f), false, Offset(s / 2, s / 2), box, style = Stroke(s, cap = StrokeCap.Round))
        }
        label()
    }
}

/**
 * Vertical bars from 0 to [max], with an optional dashed goal line. [colors] colours each bar;
 * labels are shown under every [labelEvery]th bar.
 */
@Composable
fun BarChart(
    values: List<Double>,
    labels: List<String>,
    colors: List<Color>,
    max: Double,
    goal: Double? = null,
    height: Dp = 150.dp,
    labelEvery: Int = 1,
) {
    val goalColor = MaterialTheme.colorScheme.onSurfaceVariant
    val empty = MaterialTheme.colorScheme.surfaceContainer
    Column {
        Canvas(Modifier.fillMaxWidth().height(height)) {
            if (values.isEmpty()) return@Canvas
            val gap = 4.dp.toPx()
            val w = (size.width - gap * (values.size - 1)) / values.size
            val top = if (max <= 0) 1.0 else max
            values.forEachIndexed { i, v ->
                val x = i * (w + gap)
                drawRoundRect(empty, Offset(x, 0f), Size(w, size.height), androidx.compose.ui.geometry.CornerRadius(w / 3))
                val h = (v / top).coerceIn(0.0, 1.0).toFloat() * size.height
                if (h > 0) drawRoundRect(colors.getOrElse(i) { colors.last() }, Offset(x, size.height - h), Size(w, h), androidx.compose.ui.geometry.CornerRadius(w / 3))
            }
            if (goal != null && goal > 0 && goal <= top) {
                val y = size.height - (goal / top).toFloat() * size.height
                drawLine(goalColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f)))
            }
        }
        Spacer(Modifier.height(4.dp))
        AxisLabels(labels, labelEvery)
    }
}

/**
 * Times of day as dots joined by a line, with the target time dashed. Earlier is higher, so a
 * line above the dashes means on time. Null means nothing logged that day.
 */
@Composable
fun TimeChart(minutes: List<Int?>, labels: List<String>, targets: List<Int>, height: Dp = 160.dp, labelEvery: Int = 7) {
    val logged = minutes.filterNotNull()
    val lo = (minOf(logged.minOrNull() ?: Int.MAX_VALUE, targets.minOrNull() ?: 0) - 30).coerceAtLeast(0)
    val hi = (maxOf(logged.maxOrNull() ?: 0, targets.maxOrNull() ?: 0) + 30).coerceAtMost(28 * 60)
    val line = MaterialTheme.colorScheme.primary
    val ok = resultColor(Result.DONE)
    val late = resultColor(Result.LATE)
    val goalColor = MaterialTheme.colorScheme.onSurfaceVariant
    Column {
        Row {
            Column(Modifier.height(height), verticalArrangement = Arrangement.SpaceBetween) {
                Text(com.rachitratnammudaliar.target.domain.Times.format(lo), style = MaterialTheme.typography.labelSmall, color = goalColor)
                Text(com.rachitratnammudaliar.target.domain.Times.format(hi), style = MaterialTheme.typography.labelSmall, color = goalColor)
            }
            Spacer(Modifier.size(8.dp))
            Canvas(Modifier.weight(1f).height(height)) {
                if (minutes.isEmpty()) return@Canvas
                fun y(m: Int) = (m - lo).toFloat() / (hi - lo).coerceAtLeast(1) * size.height
                val step = if (minutes.size > 1) size.width / (minutes.size - 1) else 0f
                // Each day's target, so a day with a different time shows its own line.
                targets.forEachIndexed { i, t ->
                    val x = i * step
                    drawLine(goalColor, Offset((x - step / 2).coerceAtLeast(0f), y(t)), Offset((x + step / 2).coerceAtMost(size.width), y(t)),
                        strokeWidth = 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f)))
                }
                var last: Offset? = null
                minutes.forEachIndexed { i, m ->
                    if (m == null) {
                        last = null
                        return@forEachIndexed
                    }
                    val p = Offset(i * step, y(m))
                    last?.let { drawLine(line.copy(alpha = 0.5f), it, p, strokeWidth = 2.dp.toPx()) }
                    last = p
                }
                minutes.forEachIndexed { i, m ->
                    if (m != null) drawCircle(if (m <= targets.getOrElse(i) { targets.last() }) ok else late, 4.dp.toPx(), Offset(i * step, y(m)))
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        Box(Modifier.padding(start = 44.dp)) { AxisLabels(labels, labelEvery) }
    }
}

/** Labels under a chart: one per bar when there's room, otherwise a few spread across. */
@Composable
private fun AxisLabels(labels: List<String>, every: Int) {
    if (every <= 1) {
        Row(Modifier.fillMaxWidth()) {
            labels.forEach { l ->
                Text(l, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, maxLines = 1, modifier = Modifier.weight(1f))
            }
        }
    } else {
        val shown = labels.indices.filter { it % every == 0 || it == labels.lastIndex }.distinct()
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            shown.forEach { i -> Text(labels[i], style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1) }
        }
    }
}

/** A calendar heatmap: one column per week, Monday at the top. */
@Composable
fun Heatmap(weeks: List<List<Result?>>, cell: Dp = 14.dp) {
    val colors = Result.entries.associateWith { resultColor(it) }
    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        weeks.forEach { week ->
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                week.forEach { r ->
                    Box(
                        Modifier.size(cell).clip(RoundedCornerShape(3.dp))
                            .background(if (r == null) Color.Transparent else colors.getValue(r)),
                    )
                }
            }
        }
    }
}

/** Colour key for heatmaps. */
@Composable
fun HeatmapKey() {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
        listOf(Result.OVER, Result.DONE, Result.GOOD, Result.LATE, Result.MISSED, Result.SKIPPED, Result.OFF).forEach { r ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(10.dp).clip(RoundedCornerShape(2.dp)).background(resultColor(r)))
                Spacer(Modifier.size(4.dp))
                Text(if (r == Result.LATE) "Late / partly" else r.label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
