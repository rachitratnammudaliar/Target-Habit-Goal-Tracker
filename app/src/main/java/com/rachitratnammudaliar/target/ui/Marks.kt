package com.rachitratnammudaliar.target.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.rachitratnammudaliar.target.domain.Status
import com.rachitratnammudaliar.target.ui.theme.LocalMotion
import com.rachitratnammudaliar.target.ui.theme.LocalTokens
import com.rachitratnammudaliar.target.ui.theme.Tokens
import androidx.compose.material3.MaterialTheme

fun Tokens.statusColor(s: Status): Color = when (s) {
    Status.DONE -> done
    Status.PARTLY -> partly
    Status.MISSED -> missed
    Status.SKIPPED, Status.PENDING -> muted
    Status.OFF -> line
}

/**
 * The five statuses differ by shape as well as colour, so they read without colour:
 * done = filled circle with a check, partly = half-filled ring, missed = ring with an X,
 * skipped = dashed ring with a dash, pending = empty ring.
 */
@Composable
fun StatusMark(status: Status, modifier: Modifier = Modifier, size: Dp = 28.dp) {
    val t = LocalTokens.current
    val motion = LocalMotion.current
    val color by animateColorAsState(t.statusColor(status), if (motion) tween(160) else snap(), label = "mark")
    Canvas(modifier.size(size)) { drawStatus(status, color, t.bg) }
}

fun DrawScope.drawStatus(status: Status, color: Color, cut: Color) {
    val stroke = size.minDimension * 0.09f
    val r = size.minDimension / 2 - stroke / 2
    val c = center
    val ring = Stroke(width = stroke)
    when (status) {
        Status.DONE -> {
            drawCircle(color, radius = size.minDimension / 2, center = c)
            val w = size.minDimension
            drawLine(cut, Offset(c.x - w * 0.22f, c.y + w * 0.01f), Offset(c.x - w * 0.06f, c.y + w * 0.17f), strokeWidth = stroke * 1.25f, cap = StrokeCap.Round)
            drawLine(cut, Offset(c.x - w * 0.06f, c.y + w * 0.17f), Offset(c.x + w * 0.24f, c.y - w * 0.15f), strokeWidth = stroke * 1.25f, cap = StrokeCap.Round)
        }
        Status.PARTLY -> {
            drawCircle(color, radius = r, center = c, style = ring)
            val inner = r - stroke * 1.2f
            drawArc(color, startAngle = 90f, sweepAngle = 180f, useCenter = true, topLeft = Offset(c.x - inner, c.y - inner), size = Size(inner * 2, inner * 2))
        }
        Status.MISSED -> {
            drawCircle(color, radius = r, center = c, style = ring)
            val d = r * 0.42f
            drawLine(color, Offset(c.x - d, c.y - d), Offset(c.x + d, c.y + d), strokeWidth = stroke, cap = StrokeCap.Round)
            drawLine(color, Offset(c.x - d, c.y + d), Offset(c.x + d, c.y - d), strokeWidth = stroke, cap = StrokeCap.Round)
        }
        Status.SKIPPED -> {
            val dash = (2 * Math.PI * r / 16).toFloat()
            drawCircle(color, radius = r, center = c, style = Stroke(width = stroke, pathEffect = PathEffect.dashPathEffect(floatArrayOf(dash, dash))))
            drawLine(color, Offset(c.x - r * 0.42f, c.y), Offset(c.x + r * 0.42f, c.y), strokeWidth = stroke, cap = StrokeCap.Round)
        }
        Status.PENDING -> drawCircle(color, radius = r, center = c, style = ring)
        Status.OFF -> drawCircle(color, radius = r * 0.25f, center = c)
    }
}

/** The day's ring: done out of due. Turns green on a perfect day. */
@Composable
fun DayRing(done: Int, due: Int, perfect: Boolean, modifier: Modifier = Modifier, size: Dp = 112.dp) {
    val t = LocalTokens.current
    val motion = LocalMotion.current
    val fraction = if (due == 0) 0f else done.toFloat() / due
    val sweep by animateFloatAsState(fraction, if (motion) tween(280) else snap(), label = "ring")
    val color by animateColorAsState(if (perfect) t.done else t.accent, if (motion) tween(200) else snap(), label = "ringColor")
    Box(modifier.size(size).semantics(mergeDescendants = true) {
        contentDescription = if (due == 0) "Nothing due today" else "$done of $due done" + if (perfect) ", perfect day" else ""
    }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(size)) {
            val w = this.size.minDimension * 0.09f
            val inset = w / 2
            val arc = Size(this.size.width - w, this.size.height - w)
            drawArc(t.line, 0f, 360f, false, Offset(inset, inset), arc, style = Stroke(w))
            if (sweep > 0f) drawArc(color, -90f, 360f * sweep, false, Offset(inset, inset), arc, style = Stroke(w, cap = StrokeCap.Round))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clearAndSetSemantics { }) {
            Text("$done/$due", style = MaterialTheme.typography.headlineMedium, color = t.ink)
            Text("done", style = MaterialTheme.typography.labelMedium, color = t.muted)
        }
    }
}

/** One bar per day. [weekend] bars are grey (a weekend schedule); a perfect day's bar is green; a [rest] day is a full bar in the rest colour. */
data class DayBar(val label: String, val fraction: Float, val perfect: Boolean, val weekend: Boolean, val today: Boolean, val description: String, val rest: Boolean = false)

@Composable
fun DayBars(bars: List<DayBar>, modifier: Modifier = Modifier, height: Dp = 72.dp) {
    val t = LocalTokens.current
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Bottom) {
        bars.forEach { b ->
            Column(
                Modifier.weight(1f).semantics(mergeDescendants = true) { contentDescription = b.description },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(Modifier.fillMaxWidth().height(height), contentAlignment = Alignment.BottomCenter) {
                    val color = when {
                        b.rest -> t.rest
                        b.perfect -> t.done
                        b.weekend -> t.muted
                        else -> t.accent
                    }
                    Canvas(Modifier.width(14.dp).fillMaxHeight()) {
                        val r = this.size.width / 2
                        drawRoundRect(t.line, cornerRadius = androidx.compose.ui.geometry.CornerRadius(r, r))
                        val h = (this.size.height * b.fraction).coerceAtLeast(if (b.fraction > 0f) this.size.width else 0f)
                        if (h > 0f) drawRoundRect(color, topLeft = Offset(0f, this.size.height - h), size = Size(this.size.width, h), cornerRadius = androidx.compose.ui.geometry.CornerRadius(r, r))
                    }
                }
                Text(
                    b.label, style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center,
                    color = if (b.today) t.ink else t.muted, modifier = Modifier.clearAndSetSemantics { },
                )
            }
        }
    }
}
