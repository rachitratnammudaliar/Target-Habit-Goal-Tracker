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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.TextButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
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
import com.rachitratnammudaliar.target.domain.DaySequence
import com.rachitratnammudaliar.target.domain.DailyRules
import com.rachitratnammudaliar.target.domain.Freeze
import com.rachitratnammudaliar.target.domain.HoldRules
import com.rachitratnammudaliar.target.domain.Slips
import com.rachitratnammudaliar.target.domain.ScoreRound
import com.rachitratnammudaliar.target.notify.Usage
import com.rachitratnammudaliar.target.domain.Kind
import com.rachitratnammudaliar.target.domain.Status
import com.rachitratnammudaliar.target.domain.TargetMeta
import com.rachitratnammudaliar.target.ui.theme.LocalTokens
import kotlinx.coroutines.launch
import java.time.LocalDate

/**
 * Target 3.0: the Focus home. The score strip, the next exam, what to do next with Mark done and Skip, then the
 * areas as cards that open and close (frozen ones dimmed), and Hold the line, the week and the rules at the end.
 */
@Composable
fun FocusScreen(vm: TargetViewModel, state: TargetState, today: LocalDate, snackbar: SnackbarHostState, padding: PaddingValues) {
    val t = LocalTokens.current
    val metas by vm.metas.collectAsStateWithLifecycle()
    val modes by vm.modes.collectAsStateWithLifecycle()
    val freezeWork by vm.examFreezesWork.collectAsStateWithLifecycle()
    val look by vm.prefs.homeLook.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { vm.splitPrayer(); vm.applyPlans() }
    var showAll by rememberSaveable { mutableStateOf(false) }

    val due = state.dueOn(today, today).filter { it.id in metas }
    val careerFrozen = Freeze.career(modes, freezeWork)
    fun frozen(h: Habit): Boolean = careerFrozen && metas[h.id]?.area == Area.CAREER
    // Skipped targets never count (a rest or focus day skips what doesn't count); ticking one counts as a bonus.
    val counted = due.filter { !frozen(it) && state.dayState(it, today, today).status != Status.SKIPPED }
    val done = counted.count { state.dayState(it, today, today).status == Status.DONE }
    val nextExam = if (modes.examMode) Exams.upcoming(modes.exams, today).firstOrNull() else null
    val open = counted.filter { state.dayState(it, today, today).status.let { s -> s != Status.DONE && s != Status.SKIPPED } }
    val next = open.minByOrNull { DaySequence.rank(it.kindValue() == Kind.BY_TIME, it.timeMinutes, metas[it.id]?.area, it.name) }
    val areas = Area.entries.filter { it != Area.HOLD }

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
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(today.format(java.time.format.DateTimeFormatter.ofPattern("EEE d MMM", java.util.Locale.ENGLISH)), style = MaterialTheme.typography.labelLarge, color = t.muted)
                Text("Focus", style = MaterialTheme.typography.headlineLarge.copy(fontFamily = FontFamily.Serif), color = t.ink, modifier = Modifier.semantics { heading() })
            }
        }
        item(key = "battery") {
            val context = androidx.compose.ui.platform.LocalContext.current
            var hidden by rememberSaveable { mutableStateOf(false) }
            val pm = context.getSystemService(android.os.PowerManager::class.java)
            val restricted = remember { pm?.isIgnoringBatteryOptimizations(context.packageName) == false }
            if (restricted && !hidden) Card {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Keep Target running", style = MaterialTheme.typography.titleMedium, color = t.ink)
                    Text(
                        "Samsung puts apps to sleep, which stops the routine widget, wake-up detection and the night check. Set Target's battery use to Unrestricted.",
                        style = MaterialTheme.typography.bodyMedium, color = t.muted,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = {
                            runCatching {
                                context.startActivity(
                                    android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:${context.packageName}")),
                                )
                            }
                        }) { Text("Open app settings") }
                        TextButton(onClick = { hidden = true }) { Text("Not now") }
                    }
                }
            }
        }
        item(key = "night") {
            val context = androidx.compose.ui.platform.LocalContext.current
            val hour = java.time.LocalTime.now().hour
            if (hour >= 21 || hour < 4) OutlinedButton(
                onClick = { context.startActivity(android.content.Intent(context, com.rachitratnammudaliar.target.routine.NightCheckActivity::class.java)) },
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
            ) { Text("🌙 Night check") }
        }
        item(key = "plan") { PlanCard(vm, state, today) }
        if (metas.isEmpty() || state.active.none { it.id in metas }) item(key = "setup") {
            Card {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Set up Target 3.0", style = MaterialTheme.typography.titleLarge.copy(fontFamily = FontFamily.Serif), color = t.ink)
                    Text(
                        "Adds your daily targets in six areas: Body, Routine, Study, Career, Faith and People. Lessons come from your timetable, and Hold the line has its own card below. You can change or remove any of them.",
                        style = MaterialTheme.typography.bodyMedium, color = t.muted,
                    )
                    Button(onClick = { vm.seedDefaults() }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Add my targets") }
                }
            }
        }
        // The cards below follow Settings → Home screen: shown or hidden, in the chosen order.
        look.shownCards.forEach { key ->
            when (key) {
                "score" -> {
                item(key = "score") {
                    Card {
                        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(
                                if (counted.isEmpty()) "–" else ScoreRound.text(done * 10.0 / counted.size),
                                style = MaterialTheme.typography.headlineMedium.copy(fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold), color = t.ink,
                            )
                            Row(Modifier.weight(1f).height(10.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                val segments = counted.size.coerceIn(1, 24)
                                val filled = if (counted.isEmpty()) 0 else Math.round(done.toFloat() / counted.size * segments)
                                repeat(segments) { i -> Box(Modifier.weight(1f).height(10.dp).clip(RoundedCornerShape(3.dp)).background(if (i < filled) t.accent else t.line)) }
                            }
                            Text(if (counted.isEmpty()) "Nothing due" else "$done of ${counted.size}", style = MaterialTheme.typography.labelLarge, color = t.muted)
                        }
                    }
                }
                }
                "exam" -> {
                if (nextExam != null) item(key = "exam") {
                    val left = Exams.daysLeft(nextExam, today)
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(t.accent.copy(alpha = 0.30f)).padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("Next exam · exam mode on", style = MaterialTheme.typography.labelMedium, color = t.ink.copy(alpha = 0.8f))
                            Text(nextExam.name, style = MaterialTheme.typography.titleMedium, color = t.ink)
                            Text(Exams.tip(left), style = MaterialTheme.typography.bodySmall, color = t.ink.copy(alpha = 0.8f))
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("$left", style = MaterialTheme.typography.headlineMedium.copy(fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold), color = t.ink)
                            Text(if (left == 1L) "day" else "days", style = MaterialTheme.typography.labelMedium, color = t.ink.copy(alpha = 0.8f))
                        }
                    }
                }
                }
                "next" -> {
                item(key = "chips") {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        FocusPill("Focus", selected = !showAll) { showAll = false }
                        FocusPill("All", selected = showAll) { showAll = true }
                    }
                }
                if (next != null && !showAll) item(key = "next") {
                    val area = metas[next.id]?.area
                    Column(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(t.accent.copy(alpha = 0.22f)).padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            if (next.kindValue() == Kind.BY_TIME) "Next up · ${clock(next.timeMinutes)}" else "Next up",
                            style = MaterialTheme.typography.labelLarge, color = t.ink.copy(alpha = 0.8f),
                        )
                        Text("${next.emoji} ${next.name}", style = MaterialTheme.typography.headlineSmall.copy(fontFamily = FontFamily.Serif), color = t.ink)
                        if (area != null) Text(area.label, style = MaterialTheme.typography.bodyMedium, color = t.ink.copy(alpha = 0.8f))
                        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(onClick = { tap(next) }, modifier = Modifier.weight(1f).heightIn(min = 52.dp)) { Text("Mark done") }
                            OutlinedButton(onClick = { vm.toggleSkip(next, today) }, modifier = Modifier.heightIn(min = 52.dp)) { Text("Skip") }
                        }
                    }
                }
                }
                "areas" -> {
                items(areas, key = { it.name }) { area ->
                    val inArea = due.filter { metas[it.id]?.area == area }
                    if (inArea.isNotEmpty()) {
                        val isOpen = true
                        AreaCard(
                            area, inArea, metas, state, today, careerFrozen && area == Area.CAREER, isOpen,
                            onTap = ::tap,
                        )
                    }
                }
                }
                "hold" -> item(key = "hold") { HoldCard(vm, today) }
                "week" -> item(key = "week") { WeekWastedCard(vm, today) }
                "usage" -> item(key = "usage") { UsageCard(today) }
                "rules" -> item(key = "rules") { RulesCard() }
            }
        }
    }
}

@Composable
private fun FocusPill(label: String, selected: Boolean, onClick: () -> Unit) {
    val t = LocalTokens.current
    Box(
        Modifier.heightIn(min = 44.dp).clip(RoundedCornerShape(50)).background(if (selected) t.accent else t.card)
            .clickable(role = Role.Tab, onClickLabel = label, onClick = onClick).padding(horizontal = 18.dp),
        contentAlignment = Alignment.Center,
    ) { Text(label, style = MaterialTheme.typography.labelLarge, color = if (selected) t.onAccent else t.muted) }
}

@Composable
private fun AreaCard(
    area: Area,
    targets: List<Habit>,
    metas: Map<Long, TargetMeta>,
    state: TargetState,
    today: LocalDate,
    frozen: Boolean,
    open: Boolean,
    onTap: (Habit) -> Unit,
) {
    val t = LocalTokens.current
    val tint = Color(area.color)
    val count = if (frozen) AreaCount(0, 0) else AreaCount(targets.count { state.dayState(it, today, today).status == Status.DONE }, targets.size)
    val groups = targets.mapNotNull { metas[it.id]?.group?.takeIf { g -> g.isNotEmpty() } }.distinct()
    Card {
        Column(Modifier.fillMaxWidth().alpha(if (frozen) 0.6f else 1f)) {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 64.dp)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(Modifier.width(4.dp).height(40.dp).clip(RoundedCornerShape(2.dp)).background(tint))
                Column(Modifier.weight(1f)) {
                    Text(area.label, style = MaterialTheme.typography.titleLarge.copy(fontFamily = FontFamily.Serif), color = t.ink, modifier = Modifier.semantics { heading() })
                    val sub = if (frozen) "Frozen in exam mode · streak kept" else groups.joinToString(", ")
                    if (sub.isNotEmpty()) Text(sub, style = MaterialTheme.typography.bodySmall, color = t.muted)
                }
                Text(if (frozen) "Frozen" else "${count.done} of ${count.due}", style = MaterialTheme.typography.labelLarge, color = if (frozen) t.muted else tint)
            }
            if (open) Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                targets.groupBy { metas[it.id]?.group.orEmpty() }.forEach { (group, rows) ->
                    if (group.isNotEmpty()) Text(group, style = MaterialTheme.typography.labelMedium, color = t.muted)
                    rows.forEach { h -> FocusRow(h, state, today, tint, frozen, onTap) }
                }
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
        Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(RoundedCornerShape(16.dp)).background(t.bg.copy(alpha = 0.45f)).let { m ->
            if (frozen) m else m.clickable(role = Role.Button, onClickLabel = label) { onTap(h) }
        }.padding(horizontal = 12.dp).semantics { contentDescription = if (frozen) "${h.name}, frozen" else label },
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
        if (done) Text("Done", style = MaterialTheme.typography.labelLarge, color = t.done)
    }
}

private fun clock(minutes: Int): String = "%02d:%02d".format(minutes / 60, minutes % 60)

/** The weekly review for Hold the line: slips this week and this month, and the money wasted. */
@Composable
private fun WeekWastedCard(vm: TargetViewModel, today: LocalDate) {
    val t = LocalTokens.current
    val slips by vm.slips.collectAsStateWithLifecycle()
    val start = HoldRules.weekStart(today)
    val weekSlips = slips.count { it.day >= start && it.day <= today }
    Card {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("This week", style = MaterialTheme.typography.titleLarge, color = t.ink, modifier = Modifier.semantics { heading() })
            Text(
                if (weekSlips == 0) "No slips since Monday." else if (weekSlips == 1) "1 slip since Monday." else "$weekSlips slips since Monday.",
                style = MaterialTheme.typography.bodyMedium, color = t.ink,
            )
            Text(
                "Money wasted: " + Slips.money(HoldRules.wastedThisWeek(slips, today)) + " this week, " + Slips.money(HoldRules.wastedThisMonth(slips, today)) + " this month.",
                style = MaterialTheme.typography.bodyMedium, color = t.muted,
            )
        }
    }
}

/** Doomscrolling today, from Android's Usage Access. Asks for the permission until it is given. */
@Composable
private fun UsageCard(today: LocalDate) {
    val t = LocalTokens.current
    val context = LocalContext.current
    var minutes by remember { mutableStateOf(Usage.minutesToday(context)) }
    val owner = context as? androidx.lifecycle.LifecycleOwner
    DisposableEffect(owner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) minutes = Usage.minutesToday(context)
        }
        owner?.lifecycle?.addObserver(observer)
        onDispose { owner?.lifecycle?.removeObserver(observer) }
    }
    Card {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Doomscrolling today", style = MaterialTheme.typography.titleLarge, color = t.ink, modifier = Modifier.semantics { heading() })
            val m = minutes
            if (m == null) {
                Text(
                    "Instagram, Snapchat, Facebook, Pinterest, Tinder and TikTok. Allow Usage Access for Target to count the minutes. It is read on this phone only.",
                    style = MaterialTheme.typography.bodyMedium, color = t.muted,
                )
                OutlinedButton(onClick = { context.startActivity(Usage.settingsIntent()) }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Allow Usage Access") }
            } else {
                val verdict = when (HoldRules.scroll(m, today)) {
                    HoldRules.Scroll.FINE -> "Within your limit."
                    HoldRules.Scroll.WARN -> "Close to the limit. Time to stop."
                    HoldRules.Scroll.SLIP -> "Over the limit. Log it as a slip."
                }
                Text("$m min · $verdict", style = MaterialTheme.typography.titleMedium, color = t.ink)
                Text("Weekdays: 60 min is fine, a slip after 90. Weekends: up to 3 hours.", style = MaterialTheme.typography.bodySmall, color = t.muted)
            }
        }
    }
}

/** The rules the app follows, in plain words. */
@Composable
private fun RulesCard() {
    val t = LocalTokens.current
    val lines = listOf(
        "Wake up between ${clock(DailyRules.WAKE_FROM)} and ${clock(DailyRules.WAKE_TO)}, every day. In bed by ${clock(DailyRules.BED_BY)}.",
        "Move: ${"%,d".format(DailyRules.STEPS)} steps or ${DailyRules.KM.toInt()} km, whichever comes first.",
        "Study: at least 3 hours every day. Goal 4 hours on lesson days, 6 on Fridays and in vacation, 2 on weekends. Extra hours carry over with no limit.",
        "Mom and Dad: ${DailyRules.PARENTS_MINUTES} minutes together. Review notes: ${DailyRules.NOTES_MINUTES} minutes.",
        "Work and outreach: 1 hour on weekdays, 2 hours on weekends. Frozen in exam mode unless you turn that off.",
        "Hold the line: check-in at 23:00 on weekdays. Junk food only counts as a slip on weekdays.",
        "Anything that does not apply that day (vacation, exam, no lessons) is frozen: the streak stays and it is left out of the score.",
        "Scores round up to the next half point.",
    )
    Card {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Your rules", style = MaterialTheme.typography.titleLarge, color = t.ink, modifier = Modifier.semantics { heading() })
            lines.forEach { Text(it, style = MaterialTheme.typography.bodySmall, color = t.muted) }
        }
    }
}
