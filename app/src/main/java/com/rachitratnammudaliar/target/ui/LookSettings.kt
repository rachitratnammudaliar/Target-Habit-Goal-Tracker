package com.rachitratnammudaliar.target.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rachitratnammudaliar.target.domain.CapsuleLine
import com.rachitratnammudaliar.target.domain.HomeLook
import com.rachitratnammudaliar.target.domain.Look
import com.rachitratnammudaliar.target.domain.WidgetLook
import com.rachitratnammudaliar.target.widget.TargetWidget

/** Settings → Widgets: darkness with a live preview, the routine widget's done count, the capsule's two lines. */
@Composable
fun WidgetLookSettings(vm: TargetViewModel) {
    val context = LocalContext.current
    val w by vm.prefs.widgetLook.collectAsStateWithLifecycle()
    var dragging by remember(w.darkness) { mutableFloatStateOf(w.darkness.toFloat()) }
    fun save(n: WidgetLook) {
        vm.prefs.setWidgetLook(n)
        TargetWidget.refresh(context)
    }

    SectionLabel("Widgets")
    Text("Darkness: ${dragging.toInt()}%", style = MaterialTheme.typography.bodyMedium)
    // The preview: a widget on a bright, busy wallpaper, so the darkness reads as it will on the home screen.
    val dark = isSystemInDarkTheme()
    val alpha = WidgetLook(darkness = dragging.toInt()).alpha / 255f
    Box(
        Modifier.fillMaxWidth().height(150.dp).clip(RoundedCornerShape(20.dp))
            .background(Brush.linearGradient(listOf(Color(0xFFF2A65A), Color(0xFF7A4E7E), Color(0xFF2E5E4E), Color(0xFFE8C77A))))
            .padding(18.dp)
            .semantics { contentDescription = "Preview of a widget at ${dragging.toInt()}% darkness" },
        contentAlignment = Alignment.CenterStart,
    ) {
        val bg = if (dark) Color(0xFF121214).copy(alpha = alpha) else Color.White.copy(alpha = alpha)
        val ink = if (dark) Color.White else Color(0xFF111111)
        Column(Modifier.width(170.dp).clip(RoundedCornerShape(28.dp)).background(bg).padding(16.dp)) {
            Text("3/12 done", color = ink.copy(alpha = 0.7f), fontSize = 12.sp)
            Text("🎓 Java class", color = ink, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Text("17:05 · PR22A 4-408", color = ink.copy(alpha = 0.7f), fontSize = 13.sp)
        }
    }
    Slider(
        value = dragging, onValueChange = { dragging = it }, valueRange = 0f..100f, steps = 19,
        onValueChangeFinished = { save(w.copy(darkness = dragging.toInt())) },
    )
    Hint("0% is clear glass, 100% is solid. Samsung's own widgets look like about 85%.")

    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("Routine widget: done count", style = MaterialTheme.typography.bodyMedium)
            Text("\"3/12 done\" at the top", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = w.showCount, onCheckedChange = { save(w.copy(showCount = it)) })
    }

    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("Routine widget: Skip button", style = MaterialTheme.typography.bodyMedium)
            Text("⏭ asks why: later, skip for now, or rest day", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = w.showSkip, onCheckedChange = { save(w.copy(showSkip = it)) })
    }

    Text("Capsule widget: top line", style = MaterialTheme.typography.bodyMedium)
    ChipRow(CapsuleLine.entries.filter { it != CapsuleLine.NONE }, w.capsuleTop, { it.label }, { save(w.copy(capsuleTop = it)) })
    Text("Capsule widget: bottom line", style = MaterialTheme.typography.bodyMedium)
    ChipRow(CapsuleLine.entries.toList(), w.capsuleBottom, { it.label }, { save(w.copy(capsuleBottom = it)) })
}

/** Settings → Home screen: Focus cards shown and their order, the bottom tabs and the start tab. */
@Composable
fun HomeLookSettings(vm: TargetViewModel) {
    val h by vm.prefs.homeLook.collectAsStateWithLifecycle()
    fun save(n: HomeLook) = vm.prefs.setHomeLook(n)
    val tabLabel = Tab.entries.associate { it.name to it.label }

    SectionLabel("Home screen")
    Text("Today cards", style = MaterialTheme.typography.bodyMedium)
    Hint("Switch cards on or off, and move them with the arrows.")
    OrderList(h.cards, h.hiddenCards, { Look.cardLabel(it) },
        onShow = { k, on -> save(h.copy(hiddenCards = if (on) h.hiddenCards - k else h.hiddenCards + k)) },
        onMove = { k, by -> save(h.copy(cards = Look.move(h.cards, k, by))) })

    Spacer(Modifier.height(8.dp))
    Hint("Today and Full day share one tab. Choose which view opens below.")
    Text("Bottom tabs", style = MaterialTheme.typography.bodyMedium)
    OrderList(h.tabs, h.hiddenTabs, { tabLabel[it] ?: it },
        onShow = { k, on ->
            val hidden = if (on) h.hiddenTabs - k else h.hiddenTabs + k
            // At least one tab stays.
            if (hidden.size < Look.TABS.size) save(h.copy(hiddenTabs = hidden))
        },
        onMove = { k, by -> save(h.copy(tabs = Look.move(h.tabs, k, by))) })

    Spacer(Modifier.height(8.dp))
    Text("Open the app on", style = MaterialTheme.typography.bodyMedium)
    ChipRow(h.shownTabs, h.start(vm.prefs.focusHome), { tabLabel[it] ?: it }, { save(h.copy(startTab = it)) })
}

@Composable
private fun OrderList(order: List<String>, hidden: Set<String>, label: (String) -> String, onShow: (String, Boolean) -> Unit, onMove: (String, Int) -> Unit) {
    Column {
        order.forEachIndexed { i, k ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Switch(checked = k !in hidden, onCheckedChange = { onShow(k, it) })
                Text(label(k), modifier = Modifier.weight(1f).padding(start = 12.dp), style = MaterialTheme.typography.bodyMedium)
                IconButton(onClick = { onMove(k, -1) }, enabled = i > 0, modifier = Modifier.semantics { contentDescription = "Move ${label(k)} up" }) { Text("▲") }
                IconButton(onClick = { onMove(k, 1) }, enabled = i < order.lastIndex, modifier = Modifier.semantics { contentDescription = "Move ${label(k)} down" }) { Text("▼") }
            }
        }
    }
}
