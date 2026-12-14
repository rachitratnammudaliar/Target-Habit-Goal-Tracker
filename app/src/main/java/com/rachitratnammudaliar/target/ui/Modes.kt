@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.rachitratnammudaliar.target.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rachitratnammudaliar.target.domain.Exams
import com.rachitratnammudaliar.target.domain.Status
import com.rachitratnammudaliar.target.domain.Times
import com.rachitratnammudaliar.target.domain.Vacations
import com.rachitratnammudaliar.target.ui.theme.LocalTokens
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private val dayFormat = DateTimeFormatter.ofPattern("d MMM yyyy")

/** Top of Today: what push mode, exam prep and vacation add to the day. Each part shows only when it is on. */
@Composable
fun ModesCard(vm: TargetViewModel, state: TargetState, today: LocalDate) {
    val t = LocalTokens.current
    val m by vm.modes.collectAsStateWithLifecycle()

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (m.pushOn && m.pushMust.isNotEmpty()) {
            val open = m.pushMust.mapNotNull { state.target(it) }.filter { !it.archived && state.dayState(it, today, today).status == Status.PENDING }
            if (open.isNotEmpty()) Card {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Do these first", style = MaterialTheme.typography.titleLarge, color = t.ink, modifier = Modifier.semantics { heading() })
                    Text("You chose these as must-do. Nothing else matters until they are done.", style = MaterialTheme.typography.bodyMedium, color = t.muted)
                    open.forEach { h ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("${h.emoji} ${h.name}", style = MaterialTheme.typography.titleMedium, color = t.ink, modifier = Modifier.weight(1f))
                            TextButton(onClick = { vm.mark(h, today, Status.DONE) }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Done") }
                        }
                    }
                }
            }
        }

        if (m.examMode) {
            val exams = Exams.upcoming(m.exams, today)
            Card {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Exam prep", style = MaterialTheme.typography.titleLarge, color = t.ink, modifier = Modifier.semantics { heading() })
                    if (exams.isEmpty()) {
                        Text("Add your exam dates in Settings, under Exam prep, vacation and push mode.", style = MaterialTheme.typography.bodyMedium, color = t.muted)
                    } else {
                        val next = exams.first()
                        Text("Revise ${next.name} today", style = MaterialTheme.typography.titleMedium, color = t.accent)
                        Text(Exams.tip(Exams.daysLeft(next, today)), style = MaterialTheme.typography.bodyMedium, color = t.ink)
                        exams.take(5).forEach { e ->
                            Text("${e.name} · ${Exams.whenText(Exams.daysLeft(e, today))} (${e.day.format(dayFormat)})", style = MaterialTheme.typography.bodyMedium, color = t.muted)
                        }
                    }
                }
            }
        }

        if (m.onVacation(today)) {
            val from = m.vacationFrom ?: today
            val to = m.vacationTo ?: today
            val dayNo = java.time.temporal.ChronoUnit.DAYS.between(from, today) + 1
            val done = m.doneOn(today)
            Card {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Vacation", style = MaterialTheme.typography.titleLarge, color = t.ink, modifier = Modifier.semantics { heading() })
                    Text("Day $dayNo of ${Vacations.daysText(from, to).substringBefore(' ')}. Lessons and the targets you paused are off. Make the days count:", style = MaterialTheme.typography.bodyMedium, color = t.muted)
                    m.vacationPlan.forEachIndexed { i, block ->
                        val ticked = i in done
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = ticked, onCheckedChange = { vm.tickVacation(i, today) },
                                modifier = Modifier.semantics { contentDescription = if (ticked) "$block done. Tap to undo." else "Mark $block done" },
                            )
                            Text(
                                block, style = MaterialTheme.typography.bodyLarge, color = if (ticked) t.muted else t.ink,
                                textDecoration = if (ticked) TextDecoration.LineThrough else null, modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Settings page for the three modes. */
@Composable
fun ModesScreen(vm: TargetViewModel, state: TargetState?, academic: AcademicState, today: LocalDate, onBack: () -> Unit) {
    val context = LocalContext.current
    val m by vm.modes.collectAsStateWithLifecycle()
    val targets = state?.active.orEmpty()
    var addingExam by remember { mutableStateOf(false) }
    var examName by remember { mutableStateOf("") }
    var examDay by remember { mutableStateOf(today.plusDays(14)) }
    var from by remember { mutableStateOf(today) }
    var to by remember { mutableStateOf(today.plusDays(13)) }
    // What keeps going on vacation: the must-do targets by default.
    val keep = remember(m.pushMust) { m.pushMust.toMutableStateList() }
    var planText by remember(m.vacationPlan) { mutableStateOf(m.vacationPlan.joinToString("\n")) }

    if (addingExam) AlertDialog(
        onDismissRequest = { addingExam = false },
        title = { Text("Add an exam") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(examName, { examName = it.take(60) }, label = { Text("Subject") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                if (academic.activeCourses.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    academic.activeCourses.forEach { c -> FilterChip(selected = examName == c.name, onClick = { examName = c.name }, label = { Text(c.name) }) }
                }
                OutlinedButton(onClick = { pickDate(context, examDay, min = today) { examDay = it } }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                    Text("Date: ${examDay.format(dayFormat)}")
                }
            }
        },
        confirmButton = { TextButton(enabled = examName.isNotBlank(), onClick = { vm.addExam(examName, examDay); examName = ""; addingExam = false }) { Text("Add") } },
        dismissButton = { TextButton(onClick = { addingExam = false }) { Text("Cancel") } },
    )

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Exam prep, vacation, push") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") } },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // ---- Exam prep ----
            SectionLabel("Exam prep")
            SwitchRow("Exam prep mode", "Today leads with your exams, days left and what to revise", m.examMode) { vm.setExamMode(it) }
            val freezeWork by vm.examFreezesWork.collectAsStateWithLifecycle()
            SwitchRow("Freeze work and outreach", "While exam mode is on, work and outreach pause. Streaks are kept and they are left out of the score", freezeWork) { vm.setExamFreezesWork(it) }
            m.exams.forEach { e ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${e.name} · ${e.day.format(dayFormat)}", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                    IconButton(onClick = { vm.removeExam(e) }) { Icon(Icons.Filled.Close, contentDescription = "Remove ${e.name}") }
                }
            }
            OutlinedButton(onClick = { addingExam = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Add an exam") }

            HorizontalDivider(Modifier.padding(vertical = 4.dp))

            // ---- Vacation ----
            SectionLabel("Vacation")
            if (m.vacationPending(today)) {
                val f = m.vacationFrom
                val e = m.vacationTo
                if (f != null && e != null) Text(
                    "${f.format(dayFormat)} to ${e.format(dayFormat)}. Lessons and the paused targets are off on those days. Kitchtally is not affected.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                OutlinedButton(onClick = { vm.endVacation(today) }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("End vacation") }
            } else {
                Text("Pauses lessons and the targets you do not keep, and shows a daily plan on Today. Choose what keeps going:", style = MaterialTheme.typography.bodyMedium)
                targets.forEach { h ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = h.id in keep, onCheckedChange = { on -> if (on) keep.add(h.id) else keep.remove(h.id) })
                        Text("${h.emoji} ${h.name}", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { pickDate(context, from) { from = it; if (to.isBefore(it)) to = it } }, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) { Text("From ${from.format(dayFormat)}") }
                    OutlinedButton(onClick = { pickDate(context, to, min = from) { to = it } }, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) { Text("To ${to.format(dayFormat)}") }
                }
                Button(onClick = { vm.startVacation(from, to, keep.toSet()) }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Start vacation") }
            }
            OutlinedTextField(
                planText, { planText = it }, label = { Text("Daily vacation plan, one block per line") },
                minLines = 3, modifier = Modifier.fillMaxWidth(),
            )
            OutlinedButton(onClick = { vm.saveVacationPlan(Vacations.decodePlan(planText)) }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Save plan") }

            HorizontalDivider(Modifier.padding(vertical = 4.dp))

            // ---- Push mode ----
            SectionLabel("Push mode")
            SwitchRow("Push mode", "Firm reminders every few minutes until your must-do targets are done", m.pushOn) { vm.setPushOn(it) }
            Text("Must-do targets. Pick the gym, study and earning targets:", style = MaterialTheme.typography.bodyMedium)
            targets.forEach { h ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = h.id in m.pushMust, onCheckedChange = { vm.togglePushMust(h.id) })
                    Text("${h.emoji} ${h.name}", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                }
            }
            OutlinedButton(onClick = { pickTime(context, m.pushFromMinutes) { vm.setPushFrom(it) } }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text("Start nagging at ${Times.format(m.pushFromMinutes)}")
            }
            Text("Repeat every", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(15, 30, 60).forEach { n -> FilterChip(selected = m.pushEveryMinutes == n, onClick = { vm.setPushEvery(n) }, label = { Text("$n min") }) }
            }
            Text(
                "Quiet hours still apply. Each nag has Done and Rest day buttons. You get one rest day a week, so a second one is refused.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
