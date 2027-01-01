package com.rachitratnammudaliar.target.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.rachitratnammudaliar.target.ui.theme.LocalTokens

/** The drawing is decorative. All information is also presented in text. */
@Composable
internal fun Dashboard(label: String, title: String, detail: String? = null,
    content: @Composable ColumnScope.() -> Unit = {}) {
    val t = LocalTokens.current
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(t.card)
        .background(Brush.linearGradient(listOf(t.accent.copy(alpha = .14f), t.rest.copy(alpha = .05f))))) {
        Canvas(Modifier.align(Alignment.TopEnd).size(106.dp, 94.dp)) {
            val w = size.width
            val h = size.height
            val sun = Offset(w * .63f, h * .38f)
            for (i in 1..3) drawCircle(t.accent.copy(alpha = .13f), w * (.14f + i * .085f), sun, style = Stroke(1.dp.toPx()))
            drawCircle(t.accent, w * .13f, sun)
            fun ridge(y: Float, color: androidx.compose.ui.graphics.Color) {
                val path = Path().apply {
                    moveTo(0f, h)
                    lineTo(.38f * w, y * h)
                    lineTo(.55f * w, (y + .14f) * h)
                    lineTo(.92f * w, (y - .18f) * h)
                    lineTo(w, y * h)
                    lineTo(w, h)
                    close()
                }
                drawPath(path, Brush.verticalGradient(listOf(color, color.copy(alpha = 0f)), startY = h * .42f, endY = h))
            }
            ridge(.58f, t.rest.copy(alpha = .75f))
            ridge(.77f, t.accent.copy(alpha = .9f))
        }
        Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.padding(end = 76.dp).heightIn(min = 70.dp), verticalArrangement = Arrangement.Center) {
                Text(label, color = t.accent, style = MaterialTheme.typography.labelLarge)
                Text(title, color = t.ink, style = MaterialTheme.typography.headlineMedium,
                    modifier = Modifier.semantics { heading() })
            }
            if (!detail.isNullOrBlank()) Text(detail, color = t.ink, style = MaterialTheme.typography.bodyMedium)
            content()
        }
    }
}

@Composable
internal fun Meter(fraction: Float, label: String, modifier: Modifier = Modifier) {
    val t = LocalTokens.current
    Box(modifier.size(68.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val width = 6.dp.toPx()
            val start = Offset(width / 2, width / 2)
            val bounds = Size(size.width - width, size.height - width)
            val stroke = Stroke(width, cap = StrokeCap.Round)
            drawArc(t.line, -90f, 360f, false, start, bounds, style = stroke)
            if (fraction > 0) drawArc(t.accent, -90f, fraction.coerceAtMost(1f) * 360f, false, start, bounds, style = stroke)
        }
        Text(label, color = t.ink, style = MaterialTheme.typography.labelMedium)
    }
}
