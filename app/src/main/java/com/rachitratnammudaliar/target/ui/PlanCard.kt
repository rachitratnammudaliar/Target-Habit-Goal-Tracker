package com.rachitratnammudaliar.target.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rachitratnammudaliar.target.data.Habit
import com.rachitratnammudaliar.target.domain.DayKind
import com.rachitratnammudaliar.target.domain.DayPlan
import com.rachitratnammudaliar.target.domain.Status
import com.rachitratnammudaliar.target.domain.Step
import com.rachitratnammudaliar.target.ui.theme.LocalTokens
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Target 3.5: today's plan on the Focus home. What kind of day it is, today's study topics in exam focus,
 * and the buttons to make today a rest day or a focus day (1–3 targets).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PlanCard(vm: TargetViewModel, state: TargetState, today: LocalDate) {
    val t = LocalTokens.current
    val plans by vm.plans.collectAsStateWithLifecycle()
    val modes by vm.modes.collectAsStateWithLifecycle()
    val academic by vm.academic.collectAsStateWithLifecycle()
    var picking by rememberSaveable { mutableStateOf(false) }
    val kind = DayPlan.kind(plans, today)
    val examOn = kind == DayKind.EXAM || (modes.examMode && kind == DayKind.NORMAL)
    val due = state.dueOn(today, today)
    val short = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)

    Card {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            when (kind) {
                DayKind.REST -> {
                    Text(DayPlan.REST_TITLE, style = MaterialTheme.typography.titleLarge.copy(fontFamily = com.rachitratnammudaliar.target.ui.theme.Bricolage), color = t.rest)
                    Text(DayPlan.REST_TEXT, style = MaterialTheme.typography.bodyLarge, color = t.ink)
                    Text("Only prayer and the family call count today. Anything else you tick is a bonus.", style = MaterialTheme.typography.bodySmall, color = t.muted)
                }
                DayKind.FOCUS -> {
                    Text("🎯 Focus day", style = MaterialTheme.typography.titleLarge.copy(fontFamily = com.rachitratnammudaliar.target.ui.theme.Bricolage), color = t.ink)
                    val names = due.filter { it.id in plans.focusIds }.map { it.name }
                    Text(names.joinToString(" · ").ifEmpty { "Nothing picked" }, style = MaterialTheme.typography.bodyMedium, color = t.ink)
                    Text("Only these count today, and the family call (a daily must).", style = MaterialTheme.typography.bodySmall, color = t.muted)
                }
                else -> if (examOn) {
                    Text("📚 Exam focus", style = MaterialTheme.typography.titleLarge.copy(fontFamily = com.rachitratnammudaliar.target.ui.theme.Bricolage), color = t.ink)
                    DayPlan.countdown(modes.exams, today)?.let { Text("📝 $it", style = MaterialTheme.typography.bodyLarge, color = t.ink) }
                    Text(
                        "Study ${Routine8h()} a day, 10 h is the bonus. Pray, Mondly 30 min, call home 20 min, sleep on time." +
                            (plans.examTo?.let { " Until ${it.format(short)}." } ?: ""),
                        style = MaterialTheme.typography.bodySmall, color = t.muted,
                    )
                } else {
                    Text("Day plan", style = MaterialTheme.typography.titleMedium, color = t.ink)
                    plans.examFrom?.takeIf { it.isAfter(today) }?.let {
                        Text("📚 Exam focus starts ${it.format(short)}", style = MaterialTheme.typography.bodyMedium, color = t.ink)
                    }
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (kind == DayKind.REST) {
                    OutlinedButton(onClick = { vm.setRestToday(false) }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Undo rest day") }
                } else {
                    OutlinedButton(onClick = { vm.setRestToday(true) }, modifier = Modifier.heightIn(min = 48.dp)) { Text("🌿 Rest day") }
                    if (kind == DayKind.FOCUS) {
                        OutlinedButton(onClick = { picking = true }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Change focus") }
                        TextButton(onClick = { vm.setFocusToday(emptySet()) }, modifier = Modifier.heightIn(min = 48.dp)) { Text("End focus") }
                    } else {
                        OutlinedButton(onClick = { picking = true }, modifier = Modifier.heightIn(min = 48.dp)) { Text("🎯 Focus on 1–3") }
                    }
                }
            }
            // In exam focus, today's topics: they show on the widget too.
            if (examOn && kind != DayKind.REST) StudyPickCard(vm, academic, today, today)
        }
    }

    if (picking) FocusPicker(
        choices = due.filter { Step.ofTarget(it.name) != Step.FAMILY && state.dayState(it, today, today).status != Status.DONE }
            .filterNot { kind != DayKind.FOCUS && state.dayState(it, today, today).status == Status.SKIPPED }
            // Study and Lithuanian first: they are what a focus day is usually for.
            .sortedBy { if (Step.ofTarget(it.name) == Step.STUDY || Step.ofTarget(it.name) == Step.LITHUANIAN) 0 else 1 },
        picked = plans.focusIds.takeIf { kind == DayKind.FOCUS } ?: emptySet(),
        onDismiss = { picking = false },
        onSave = { picking = false; vm.setFocusToday(it) },
    )
}

private fun Routine8h() = "${DayPlan.EXAM_STUDY / 60} h"

@Composable
private fun FocusPicker(choices: List<Habit>, picked: Set<Long>, onDismiss: () -> Unit, onSave: (Set<Long>) -> Unit) {
    var chosen by rememberSaveable { mutableStateOf(picked.toList()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Focus on 1–3 targets") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("Only these count today. The family call always counts.", style = MaterialTheme.typography.bodySmall)
                choices.forEach { h ->
                    val on = h.id in chosen
                    val full = chosen.size >= DayPlan.FOCUS_MAX && !on
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(enabled = !full, role = Role.Checkbox) {
                            chosen = if (on) chosen - h.id else chosen + h.id
                        },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(checked = on, onCheckedChange = null, enabled = !full)
                        Text("${h.emoji} ${h.name}", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(chosen.toSet()) }, enabled = chosen.isNotEmpty()) { Text("Start focus") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
