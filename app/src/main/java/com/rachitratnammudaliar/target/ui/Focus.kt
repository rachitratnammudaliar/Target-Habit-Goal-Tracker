package com.rachitratnammudaliar.target.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rachitratnammudaliar.target.data.Habit
import com.rachitratnammudaliar.target.data.kindValue
import com.rachitratnammudaliar.target.domain.Area
import com.rachitratnammudaliar.target.domain.AreaCount
import com.rachitratnammudaliar.target.domain.Exams
import com.rachitratnammudaliar.target.domain.Freeze
import com.rachitratnammudaliar.target.domain.Kind
import com.rachitratnammudaliar.target.domain.Status
import com.rachitratnammudaliar.target.domain.TargetMeta
import com.rachitratnammudaliar.target.ui.theme.LocalTokens
import kotlinx.coroutines.launch
import java.time.LocalDate

/**
 * Target 3.0: the Focus home. Today's targets grouped by life area and the group inside it, one tap to tick,
 * the exam banner in exam mode, frozen targets dimmed and left out of the count, and Hold the line at the end.
 */
@Composable
fun FocusScreen(vm: TargetViewModel, state: TargetState, today: LocalDate, snackbar: SnackbarHostState, padding: PaddingValues) {
    val t = LocalTokens.current
    val metas by vm.metas.collectAsStateWithLifecycle()
    val modes by vm.modes.collectAsStateWithLifecycle()
    val freezeWork by vm.examFreezesWork.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()

    val due = state.dueOn(today, today).filter { it.id in metas }
    val careerFrozen = Freeze.career(modes, freezeWork)
    fun frozen(h: Habit): Boolean = careerFrozen && metas[h.id]?.area == Area.CAREER
    val counted = due.filter { !frozen(it) }
    val done = counted.count { state.dayState(it, today, today).status == Status.DONE }
    val nextExam = if (modes.examMode) Exams.upcoming(modes.exams, today).firstOrNull() else null

    fun tap(h: Habit) {
        vm.tapCircle(h, today, today) { r ->
            scope.launch {
                when (r) {
                    is TapResult.Done -> undoSnackbar(snackbar, "${h.name}: done", r.undo)
                    is TapResult.Undone -> undoSnackbar(snackbar, "${h.name}: undone", r.undo)
                    is TapResult.StillDone -> snackbar.showSnackbar("${h.name} is done from the amount. Change it from Today.")
                }
            }
        }
    }

    LazyColumn(
        Modifier.fillMaxSize().padding(padding),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "head") {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Focus", style = MaterialTheme.typography.headlineMedium, color = t.ink, modifier = Modifier.semantics { heading() })
                Text(
                    if (counted.isEmpty()) "Nothing due today" else "$done of ${counted.size} done today",
                    style = MaterialTheme.typography.titleMedium, color = t.muted,
                )
            }
        }
        if (nextExam != null) item(key = "exam") {
            Card {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Next exam", style = MaterialTheme.typography.labelMedium, color = t.muted)
                    Text(nextExam.name, style = MaterialTheme.typography.titleLarge, color = t.ink)
                    Text(Exams.whenText(Exams.daysLeft(nextExam, today)).replaceFirstChar { it.uppercase() } + " · " + Exams.tip(Exams.daysLeft(nextExam, today)), style = MaterialTheme.typography.bodySmall, color = t.muted)
                }
            }
        }
        if (metas.isEmpty() || state.active.none { it.id in metas }) item(key = "setup") {
            Card {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Set up Target 3.0", style = MaterialTheme.typography.titleLarge, color = t.ink)
                    Text(
                        "Adds your daily targets in six areas: Body, Routine, Study, Career, Faith and People. Lessons come from your timetable, and Hold the line has its own card below. You can change or remove any of them.",
                        style = MaterialTheme.typography.bodyMedium, color = t.muted,
                    )
                    Button(onClick = { vm.seedDefaults() }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Add my targets") }
                }
            }
        }
        items(Area.entries.filter { it != Area.HOLD }, key = { it.name }) { area ->
            val inArea = due.filter { metas[it.id]?.area == area }
            if (inArea.isNotEmpty()) AreaCard(area, inArea, metas, state, today, careerFrozen && area == Area.CAREER, ::tap)
        }
        item(key = "hold") { HoldCard(vm, today) }
    }
}

@Composable
private fun AreaCard(
    area: Area,
    targets: List<Habit>,
    metas: Map<Long, TargetMeta>,
    state: TargetState,
    today: LocalDate,
    frozen: Boolean,
    onTap: (Habit) -> Unit,
) {
    val t = LocalTokens.current
    val tint = Color(area.color)
    val count = if (frozen) AreaCount(0, 0) else AreaCount(targets.count { state.dayState(it, today, today).status == Status.DONE }, targets.size)
    Card {
        Column(Modifier.fillMaxWidth().padding(16.dp).alpha(if (frozen) 0.6f else 1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.size(12.dp).clip(CircleShape).background(tint))
                Text(area.label, style = MaterialTheme.typography.titleLarge, color = t.ink, modifier = Modifier.weight(1f).semantics { heading() })
                Text(if (frozen) "Frozen" else "${count.done} of ${count.due}", style = MaterialTheme.typography.labelLarge, color = if (frozen) t.muted else tint)
            }
            if (frozen) Text(Freeze.careerNote(com.rachitratnammudaliar.target.domain.Modes(examMode = true), true).orEmpty(), style = MaterialTheme.typography.bodySmall, color = t.muted)
            targets.groupBy { metas[it.id]?.group.orEmpty() }.forEach { (group, rows) ->
                if (group.isNotEmpty()) Text(group, style = MaterialTheme.typography.labelMedium, color = t.muted)
                rows.forEach { h -> FocusRow(h, state, today, tint, frozen, onTap) }
            }
        }
    }
}

@Composable
private fun FocusRow(h: Habit, state: TargetState, today: LocalDate, tint: Color, frozen: Boolean, onTap: (Habit) -> Unit) {
    val t = LocalTokens.current
    val s = state.dayState(h, today, today)
    val done = s.status == Status.DONE
    val label = if (done) "Undo done for ${h.name}" else "Mark ${h.name} done"
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp).let { m ->
            if (frozen) m else m.clickable(role = Role.Button, onClickLabel = label) { onTap(h) }
        }.semantics { contentDescription = if (frozen) "${h.name}, frozen" else label },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            Modifier.size(32.dp).clip(CircleShape)
                .let { if (done) it.background(t.done) else it.border(2.dp, if (frozen) t.line else tint, CircleShape) },
            contentAlignment = Alignment.Center,
        ) {
            if (done) Icon(Icons.Filled.Check, contentDescription = null, tint = t.bg, modifier = Modifier.size(18.dp))
        }
        Column(Modifier.weight(1f)) {
            Text("${h.emoji} ${h.name}", style = MaterialTheme.typography.titleSmall, color = t.ink)
            Text(rowDetail(h, s), style = MaterialTheme.typography.bodySmall, color = t.muted)
        }
    }
}
