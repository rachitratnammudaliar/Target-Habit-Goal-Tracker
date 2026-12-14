package com.rachitratnammudaliar.target.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rachitratnammudaliar.target.domain.HoldKind
import com.rachitratnammudaliar.target.domain.HoldRules
import com.rachitratnammudaliar.target.domain.Slip
import com.rachitratnammudaliar.target.domain.Slips
import com.rachitratnammudaliar.target.ui.theme.LocalTokens
import java.time.LocalDate

/**
 * Target 3.0: "Hold the line" on Today. Each item is held unless a slip is logged; a slip ends the
 * streak (the best one is kept) and spending slips carry an amount for the weekly and monthly totals.
 */
@Composable
fun HoldCard(vm: TargetViewModel, today: LocalDate) {
    val t = LocalTokens.current
    val slips by vm.slips.collectAsStateWithLifecycle()
    val start = vm.holdStart
    var asking by rememberSaveable { mutableStateOf<String?>(null) }
    Card {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Hold the line", style = MaterialTheme.typography.titleLarge, color = t.ink, modifier = Modifier.semantics { heading() })
            HoldKind.entries.filter { HoldRules.applies(it, today) }.forEach { kind ->
                val slippedToday = HoldRules.slipped(slips, kind, today)
                val streak = HoldRules.streak(slips, kind, today, start)
                val best = HoldRules.best(slips, kind, today, start)
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(kind.label, style = MaterialTheme.typography.titleMedium, color = t.ink)
                        val line = when {
                            slippedToday -> "Slipped today · the streak starts again"
                            else -> "${dayCount(streak)} held" + if (best > streak) " · best ${dayCount(best)}" else ""
                        }
                        Text(line, style = MaterialTheme.typography.bodySmall, color = if (slippedToday) t.partly else t.muted)
                    }
                    if (slippedToday) {
                        TextButton(onClick = { slips.firstOrNull { it.kind == kind && it.day == today }?.let { vm.removeSlip(it) } }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Undo") }
                    } else {
                        TextButton(onClick = { asking = kind.name }, modifier = Modifier.heightIn(min = 48.dp)) { Text("I slipped") }
                    }
                }
            }
            val week = HoldRules.wastedThisWeek(slips, today)
            val month = HoldRules.wastedThisMonth(slips, today)
            if (month > 0) {
                Text("Wasted on impulse: ${Slips.money(week)} this week · ${Slips.money(month)} this month", style = MaterialTheme.typography.bodySmall, color = t.muted)
            }
        }
    }
    HoldKind.fromName(asking.orEmpty())?.let { kind ->
        SlipDialog(kind, onDismiss = { asking = null }, onSave = { cents, note ->
            asking = null
            vm.logSlip(Slip(today, kind, cents, note))
        })
    }
}

private fun dayCount(n: Int) = if (n == 1) "1 day" else "$n days"

@Composable
private fun SlipDialog(kind: HoldKind, onDismiss: () -> Unit, onSave: (cents: Long, note: String) -> Unit) {
    val t = LocalTokens.current
    var amount by rememberSaveable { mutableStateOf("") }
    var note by rememberSaveable { mutableStateOf("") }
    val cents = if (kind.hasAmount) Slips.parseCents(amount) else 0L
    val valid = !kind.hasAmount || cents != null
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Log a slip: ${kind.label}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    if (kind == HoldKind.CLEAN) "Today counts as failed and the streak starts again. Being honest here is the point." else "The streak starts again. The best one is kept.",
                    style = MaterialTheme.typography.bodyMedium, color = t.muted,
                )
                if (kind.hasAmount) NumberField(amount, { amount = it }, "Amount in euros", isError = amount.isNotEmpty() && cents == null, error = "Enter an amount above 0")
                OutlinedTextField(value = note, onValueChange = { note = it.take(80) }, label = { Text("Note (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = { TextButton(enabled = valid, onClick = { onSave(cents ?: 0L, note) }) { Text("Log slip") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
