package com.rachitratnammudaliar.target.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.OutlinedButton
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rachitratnammudaliar.target.data.Habit
import com.rachitratnammudaliar.target.data.goal
import com.rachitratnammudaliar.target.data.healthValue
import com.rachitratnammudaliar.target.data.kindValue
import com.rachitratnammudaliar.target.domain.Amounts
import com.rachitratnammudaliar.target.domain.DayState
import com.rachitratnammudaliar.target.domain.Days
import com.rachitratnammudaliar.target.domain.Goals
import com.rachitratnammudaliar.target.domain.HealthSource
import com.rachitratnammudaliar.target.domain.Kind
import com.rachitratnammudaliar.target.domain.Status
import com.rachitratnammudaliar.target.domain.Times
import com.rachitratnammudaliar.target.ui.theme.LocalMotion
import com.rachitratnammudaliar.target.ui.theme.LocalTokens
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private val dayTitleFormat = DateTimeFormatter.ofPattern("EEEE d MMMM")
private val shortDay = DateTimeFormatter.ofPattern("EEE d MMM")

fun dayLabel(day: LocalDate, today: LocalDate): String = when (day) {
    today -> "Today"
    today.minusDays(1) -> "Yesterday"
    today.plusDays(1) -> "Tomorrow"
    else -> day.format(shortDay)
}

/** "07:00 · done 06:52", "3.5 of 10 km · minimum 2", "Partly done · 3 km", "Skipped". */
fun rowDetail(t: Habit, s: DayState): String {
    val parts = mutableListOf<String>()
    val goal = when (t.kindValue()) {
        Kind.AMOUNT -> {
            val got = s.amount ?: 0.0
            (if (got > 0) "${Amounts.format(got)} of " else "") + Amounts.withUnit(t.goalValue, t.unit) +
                if (t.minValue > 0) " · minimum ${Amounts.format(t.minValue)}" else ""
        }
        Kind.BY_TIME -> "By ${Times.format(t.timeMinutes)}"
        Kind.CHECK -> if (t.timed) "At ${Times.format(t.timeMinutes)}" else "Any time"
    }
    when (s.status) {
        Status.DONE -> parts += if (s.time != null) "Done at ${Times.format(s.time)}" + (if (s.late) ", late" else "") else if (t.kindValue() == Kind.AMOUNT) goal else "Done"
        Status.PARTLY -> parts += "Partly done" + (s.amount?.takeIf { it > 0 }?.let { " · ${Amounts.withUnit(it, t.unit)}" } ?: "")
        Status.MISSED -> parts += "Missed"
        Status.SKIPPED -> parts += "Skipped"
        else -> parts += goal
    }
    if (t.kindValue() == Kind.AMOUNT && t.timed) parts += "at ${Times.format(t.timeMinutes)}"
    return parts.joinToString(" · ")
}

/** The spoken label for the circle: what a tap will do. */
private fun circleAction(t: Habit, s: DayState): String =
    if (s.status == Status.DONE) "Undo done for ${t.name}" else "Mark ${t.name} done"

@Composable
fun TodayScreen(
    vm: TargetViewModel,
    state: TargetState,
    today: LocalDate,
    healthNote: String?,
    snackbar: SnackbarHostState,
    lessonCard: @Composable () -> Unit = {},
    courseCard: @Composable () -> Unit = {},
    pickCard: @Composable (LocalDate) -> Unit = {},
    /** The long-term goals' daily yes/no question; shown on today only. */
    checkinCard: @Composable () -> Unit = {},
    /** Push mode, exam prep and vacation, at the top of today; shown only while one of them is on. */
    modesCard: @Composable () -> Unit = {},
    /** For the tomorrow card; null hides it. */
    academic: AcademicState? = null,
    /** Add a one-off task on this day (epoch day). */
    onAddOn: (Long) -> Unit = {},
    onSettings: () -> Unit,
    onAdd: () -> Unit,
    onEdit: (Long) -> Unit,
    padding: PaddingValues,
) {
    val t = LocalTokens.current
    val scope = rememberCoroutineScope()
    var dayEpoch by rememberSaveable(today) { mutableStateOf(today.toEpochDay()) }
    val day = LocalDate.ofEpochDay(dayEpoch)
    var sheet by remember { mutableStateOf<Pair<Long, LocalDate>?>(null) }
    var trayOpen by rememberSaveable { mutableStateOf(false) }
    var finishedOpen by rememberSaveable { mutableStateOf(false) }

    val due = state.dueOn(day, today)
    val score = state.dayScore(day, today)
    val toMark = state.toMark(today)
    val plans by vm.plans.collectAsStateWithLifecycle()
    val isRest = state.isRestDay(day, today) || plans.rest(day)
    val modes by vm.modes.collectAsStateWithLifecycle()

    fun tap(h: Habit, on: LocalDate) {
        if (on.isAfter(today)) {
            scope.launch { snackbar.showSnackbar("That day isn't here yet. You can mark it then.") }
            return
        }
        vm.tapCircle(h, on, today) { r ->
            scope.launch {
                when (r) {
                    is TapResult.Done -> {
                        // A time target (like waking up) records the time of the tap: early or on time counts.
                        val now = java.time.LocalTime.now().let { it.hour * 60 + it.minute }
                        val text = if (h.kindValue() == Kind.BY_TIME && on == today) {
                            val limit = Goals.targetTime(h.goal(), emptyList(), on)
                            "${h.name}: ${Times.format(now)}" + if (now <= limit) ", on time" else ", ${now - limit} min late"
                        } else "${h.name}: done"
                        undoSnackbar(snackbar, text, r.undo)
                    }
                    is TapResult.Undone -> undoSnackbar(snackbar, "${h.name}: undone", r.undo)
                    is TapResult.StillDone -> snackbar.showSnackbar("${h.name} is done from the amount (${Amounts.withUnit(r.amount ?: 0.0, h.unit)}). Change it from the row.")
                }
            }
        }
    }

    LazyColumn(
        Modifier.fillMaxWidth().background(t.bg),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding() + 8.dp, bottom = padding.calculateBottomPadding() + 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "header") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { dayEpoch-- }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Previous day") }
                Column(Modifier.weight(1f).semantics(mergeDescendants = true) { heading() }, horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(dayLabel(day, today), style = MaterialTheme.typography.headlineMedium, color = t.ink)
                    Text(day.format(dayTitleFormat), style = MaterialTheme.typography.bodyMedium, color = t.muted)
                }
                IconButton(onClick = { dayEpoch++ }, enabled = !day.isAfter(today)) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Next day") }
                IconButton(onClick = onSettings) { Icon(Icons.Filled.Settings, contentDescription = "Settings and reliability") }
            }
            if (day != today) {
                TextButton(onClick = { dayEpoch = today.toEpochDay() }, modifier = Modifier.fillMaxWidth()) { Text("Back to today") }
            }
        }

        if (day == today) item(key = "quote") {
            Text(
                com.rachitratnammudaliar.target.domain.Quotes.forDay(day), style = MaterialTheme.typography.titleMedium, color = t.muted,
                fontStyle = androidx.compose.ui.text.font.FontStyle.Italic, modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
            )
        }

        if (day == today && (modes.examMode || modes.onVacation(today) || (modes.pushOn && modes.pushMust.isNotEmpty()))) item(key = "modes") { modesCard() }

        // Today's percentage, then the topic to study (it offers to choose one if none is chosen), the lesson and the routine.
        item(key = "summary") { SummaryCard(state, day, today, score) }

        if (!isRest) item(key = "pick") { pickCard(day) }

        if (day == today) item(key = "lesson") { lessonCard() }

        if (healthNote != null) item(key = "health") {
            Card { Text(healthNote, style = MaterialTheme.typography.bodyMedium, color = t.ink, modifier = Modifier.padding(16.dp)) }
        }

        if (toMark.isNotEmpty() && day == today) item(key = "tray") {
            ToMarkTray(toMark, today, trayOpen, onToggle = { trayOpen = !trayOpen }, onTap = { h, d -> tap(h, d) }, onOpen = { h, d -> sheet = h.id to d })
        }

        item(key = "targetsTitle") {
            Text("Targets", style = MaterialTheme.typography.titleLarge, color = t.ink, modifier = Modifier.padding(top = 4.dp).semantics { heading() })
        }
        if (state.active.isEmpty()) {
            item(key = "empty") {
                Card {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("No targets yet", style = MaterialTheme.typography.titleMedium, color = t.ink)
                        Text("Add one like Wake up by 7:00, Run 10 km or 8,000 steps.", style = MaterialTheme.typography.bodyMedium, color = t.muted)
                        TextButton(onClick = onAdd) { Text("Add a target") }
                    }
                }
            }
        } else if (due.isEmpty()) {
            item(key = "nothingDue") { Text("Nothing scheduled ${if (day == today) "today" else "this day"}.", style = MaterialTheme.typography.bodyMedium, color = t.muted) }
        }
        // The next target to achieve comes first; finished ones fold away so the day is short to scroll.
        val isFinished = { h: Habit -> state.dayState(h, day, today).status.let { it == Status.DONE || it == Status.SKIPPED } }
        val pending = due.filterNot(isFinished).sortedBy { if (it.kind == "BY_TIME") it.timeMinutes else Int.MAX_VALUE }
        val finished = due.filter(isFinished)
        items(pending, key = { "t" + it.id }) { h ->
            val isNext = h.id == pending.first().id && day == today
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (isNext) Text("Next up", style = MaterialTheme.typography.labelLarge, color = t.accent, modifier = Modifier.semantics { heading() })
                TargetRow(h, state.dayState(h, day, today), state.streak(h, today).takeIf { day == today } ?: 0, onCircle = { tap(h, day) }, onOpen = { if (day.isAfter(today)) tap(h, day) else sheet = h.id to day })
            }
        }
        // Up to two finished targets stay in view (so a tap can be undone at once); more fold away.
        if (finished.size <= 2) items(finished, key = { "d" + it.id }) { h ->
            TargetRow(h, state.dayState(h, day, today), state.streak(h, today).takeIf { day == today } ?: 0, onCircle = { tap(h, day) }, onOpen = { if (day.isAfter(today)) tap(h, day) else sheet = h.id to day })
        } else {
            item(key = "finishedToggle") {
                TextButton(onClick = { finishedOpen = !finishedOpen }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                    Text((if (finishedOpen) "Hide done" else "Show done") + " (${finished.size})")
                }
            }
            if (finishedOpen) items(finished, key = { "d" + it.id }) { h ->
                TargetRow(h, state.dayState(h, day, today), state.streak(h, today).takeIf { day == today } ?: 0, onCircle = { tap(h, day) }, onOpen = { if (day.isAfter(today)) tap(h, day) else sheet = h.id to day })
            }
        }

        // The long-term check-in comes after the targets.
        if (day == today) item(key = "checkin") { checkinCard() }

        if (!day.isAfter(today) && due.isNotEmpty()) item(key = "rest") {
            if (isRest) {
                OutlinedButton(
                    onClick = { if (day == today) vm.setRestToday(false) else vm.endRestDay(due, day) },
                    border = androidx.compose.foundation.BorderStroke(1.5.dp, t.rest),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) { Text("Undo rest day", color = t.rest) }
            } else {
                OutlinedButton(
                    onClick = {
                        if (day == today) vm.setRestToday(true) else vm.restDay(due, day) { undo ->
                            scope.launch { undoSnackbar(snackbar, if (day == today) "Today is a rest day" else "Rest day set", undo) }
                        }
                    },
                    border = androidx.compose.foundation.BorderStroke(1.5.dp, t.rest),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) { Text(if (day == today) "Make today a rest day" else "Make this a rest day", color = t.rest) }
            }
        }

        if (day == today && academic != null) item(key = "tomorrow") {
            TomorrowCard(state, academic, today) { dayEpoch = today.plusDays(1).toEpochDay() }
        }

        if (day.isAfter(today)) item(key = "addOn") {
            OutlinedButton(onClick = { onAddOn(day.toEpochDay()) }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Add a task for ${dayLabel(day, today).lowercase()}") }
        }

    }

    sheet?.let { (id, d) ->
        val h = state.target(id) ?: return@let
        StatusSheet(
            vm = vm, target = h, day = d, today = today, dayState = state.dayState(h, d, today), healthNote = healthNote.takeIf { h.healthValue() != HealthSource.NONE },
            onDismiss = { sheet = null }, onEdit = { sheet = null; onEdit(h.id) },
        )
    }
}

@Composable
fun Card(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val t = LocalTokens.current
    Box(modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(t.card)) { content() }
}

@Composable
private fun SummaryCard(state: TargetState, day: LocalDate, today: LocalDate, score: com.rachitratnammudaliar.target.domain.DayRules.DayScore) {
    val t = LocalTokens.current
    // The calendar week of the day shown, Monday to Sunday; the next week starts on its own.
    val monday = Goals.weekStart(day)
    val bars = (0L..6L).map { monday.plusDays(it) }.map { d ->
        val s = state.dayScore(d, today)
        val rest = state.isRestDay(d, today)
        val weekend = d.dayOfWeek == DayOfWeek.SATURDAY || d.dayOfWeek == DayOfWeek.SUNDAY
        DayBar(
            label = d.dayOfWeek.name.take(1),
            fraction = if (rest) 1f else s.fraction,
            perfect = s.perfect && !rest,
            weekend = weekend,
            today = d == day,
            description = if (rest) "${dayLabel(d, today)}: rest day" else "${dayLabel(d, today)}: ${s.done} of ${s.due} done" + if (s.perfect) ", perfect day" else "",
            rest = rest,
        )
    }
    Card {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                DayRing(score.done, score.due, score.perfect)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (state.isRestDay(day, today)) {
                        Text("Rest day", style = MaterialTheme.typography.titleLarge, color = t.rest)
                        Text("Everything is skipped. Your streaks are safe.", style = MaterialTheme.typography.bodyMedium, color = t.muted)
                    } else if (score.perfect) {
                        Text("Perfect day", style = MaterialTheme.typography.titleLarge, color = t.done)
                        Text("Every target ${if (day == today) "today" else "that day"} is done.", style = MaterialTheme.typography.bodyMedium, color = t.muted)
                    } else {
                        val left = score.due - score.done
                        Text(if (score.due == 0) "A free day" else "${score.done * 100 / score.due}% ${if (day == today) "today" else "that day"}", style = MaterialTheme.typography.headlineMedium, color = t.ink)
                        Text(if (score.due == 0) "Nothing is due." else if (left == 1) "1 to go" else "$left to go", style = MaterialTheme.typography.bodyMedium, color = t.muted)
                    }
                }
            }
        }
    }
}

@Composable
private fun ToMarkTray(
    items: List<Pair<Habit, LocalDate>>,
    today: LocalDate,
    open: Boolean,
    onToggle: () -> Unit,
    onTap: (Habit, LocalDate) -> Unit,
    onOpen: (Habit, LocalDate) -> Unit,
) {
    val t = LocalTokens.current
    val motion = LocalMotion.current
    Card {
        Column {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(onClickLabel = if (open) "Hide" else "Show") { onToggle() }
                    .padding(horizontal = 16.dp).semantics(mergeDescendants = true) { stateDescription = if (open) "Open" else "Closed" },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(10.dp).clip(CircleShape).background(t.partly))
                Spacer(Modifier.width(12.dp))
                Text(if (items.size == 1) "1 to mark" else "${items.size} to mark", style = MaterialTheme.typography.titleMedium, color = t.ink, modifier = Modifier.weight(1f))
                Text("Earlier days with no answer", style = MaterialTheme.typography.bodySmall, color = t.muted, modifier = Modifier.padding(end = 8.dp))
                Icon(if (open) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown, contentDescription = null, tint = t.muted)
            }
            AnimatedVisibility(
                open,
                enter = if (motion) expandVertically(tween(200)) + fadeIn(tween(200)) else fadeIn(snap()),
                exit = if (motion) shrinkVertically(tween(160)) + fadeOut(tween(160)) else fadeOut(snap()),
            ) {
                Column(Modifier.padding(bottom = 8.dp)) {
                    items.take(60).forEach { (h, d) ->
                        TargetRow(h, DayState(Status.PENDING), 0, onCircle = { onTap(h, d) }, onOpen = { onOpen(h, d) }, dayText = dayLabel(d, today), inCard = true)
                    }
                    if (items.size > 60) Text("…and ${items.size - 60} more. Open earlier days with ‹ above.", style = MaterialTheme.typography.bodySmall, color = t.muted, modifier = Modifier.padding(16.dp))
                }
            }
        }
    }
}

/**
 * One target. The circle is its own 48 dp button (one tap = Done, again = undo); the text opens
 * Partly, Missed and Skip.
 */
@Composable
fun TargetRow(h: Habit, s: DayState, streak: Int, onCircle: () -> Unit, onOpen: () -> Unit, dayText: String? = null, inCard: Boolean = false) {
    val t = LocalTokens.current
    val content = @Composable {
        Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(56.dp).clip(CircleShape).clickable(role = Role.Button, onClickLabel = h.name + ", " + s.status.label + ". " + circleAction(h, s)) { onCircle() }
                    .semantics { contentDescription = circleAction(h, s); stateDescription = s.status.label },
                contentAlignment = Alignment.Center,
            ) { StatusMark(s.status) }
            Column(
                Modifier.weight(1f).heightIn(min = 56.dp).clip(RoundedCornerShape(12.dp))
                    .clickable(onClickLabel = "Partly, missed or skip") { onOpen() }
                    .padding(horizontal = 8.dp, vertical = 8.dp)
                    .semantics(mergeDescendants = true) { onClick("Partly, missed or skip") { onOpen(); true } },
                verticalArrangement = Arrangement.Center,
            ) {
                Text("${h.emoji}  ${h.name}", style = MaterialTheme.typography.titleMedium, color = t.ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(
                    listOfNotNull(dayText, rowDetail(h, s)).joinToString(" · "),
                    style = MaterialTheme.typography.bodyMedium, color = t.muted, maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
            }
            if (streak >= 2) {
                Column(
                    Modifier.padding(end = 12.dp).semantics(mergeDescendants = true) { contentDescription = "$streak days in a row" },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text("$streak", style = MaterialTheme.typography.titleMedium, color = t.ink)
                    Text("days", style = MaterialTheme.typography.labelSmall, color = t.muted)
                }
            }
        }
    }
    if (inCard) content() else Card { content() }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StatusSheet(
    vm: TargetViewModel,
    target: Habit,
    day: LocalDate,
    today: LocalDate,
    dayState: DayState,
    healthNote: String?,
    onDismiss: () -> Unit,
    onEdit: () -> Unit,
) {
    val t = LocalTokens.current
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val amountTarget = target.kindValue() == Kind.AMOUNT
    var partlyText by rememberSaveable { mutableStateOf(dayState.amount?.takeIf { it > 0 && dayState.status == Status.PARTLY }?.let { Amounts.format(it) } ?: "") }
    var amountText by rememberSaveable { mutableStateOf("") }
    val paused = target.pauseEnd > 0 && today.toEpochDay() in target.pauseStart..target.pauseEnd

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, containerColor = t.card) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("${target.emoji}  ${target.name}", style = MaterialTheme.typography.titleLarge, color = t.ink, modifier = Modifier.semantics { heading() })
            Text("${dayLabel(day, today)} · ${rowDetail(target, dayState)}", style = MaterialTheme.typography.bodyMedium, color = t.muted)
            Spacer(Modifier.size(8.dp))

            SheetOption(Status.DONE, "Done", selected = dayState.status == Status.DONE) { vm.mark(target, day, Status.DONE); onDismiss() }

            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).border(1.dp, if (dayState.status == Status.PARTLY) t.partly else t.line, RoundedCornerShape(14.dp)).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    StatusMark(Status.PARTLY)
                    Spacer(Modifier.width(12.dp))
                    Text("Partly done", style = MaterialTheme.typography.titleMedium, color = t.ink, modifier = Modifier.weight(1f))
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = partlyText, onValueChange = { v -> partlyText = v.filter { it.isDigit() || it == '.' || it == ',' }.take(8) },
                        label = { Text(if (target.unit.isNotBlank()) "How much (${target.unit}), optional" else "How much, optional") },
                        singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = { vm.mark(target, day, Status.PARTLY, Amounts.parse(partlyText)); onDismiss() }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Save") }
                }
            }

            SheetOption(Status.MISSED, "Missed", selected = dayState.status == Status.MISSED) { vm.mark(target, day, Status.MISSED); onDismiss() }
            SheetOption(Status.SKIPPED, "Skip this day", subtitle = "On purpose: doesn't break a streak", selected = dayState.status == Status.SKIPPED && !paused) { vm.mark(target, day, Status.SKIPPED); onDismiss() }
            if (dayState.manual || dayState.time != null) {
                SheetOption(Status.PENDING, "Clear the mark", subtitle = "Back to not marked") { vm.mark(target, day, Status.PENDING); onDismiss() }
            }

            if (amountTarget) {
                Spacer(Modifier.size(8.dp))
                if (healthNote != null) Text(healthNote, style = MaterialTheme.typography.bodySmall, color = t.partly)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = amountText, onValueChange = { v -> amountText = v.filter { it.isDigit() || it == '.' || it == ',' }.take(8) },
                        label = { Text("Enter amount${if (target.unit.isNotBlank()) " (${target.unit})" else ""}") },
                        supportingText = { Text("Done at ${Amounts.withUnit(target.goalValue, target.unit)}" + if (target.minValue > 0) ", partly from ${Amounts.format(target.minValue)}" else "") },
                        singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = { Amounts.parse(amountText)?.let { vm.setAmount(target, day, it) }; onDismiss() }, enabled = Amounts.parse(amountText) != null, modifier = Modifier.heightIn(min = 48.dp)) { Text("Save") }
                }
            }

            Spacer(Modifier.size(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (paused) {
                    TextButton(onClick = { vm.resume(target, today); onDismiss() }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Resume") }
                } else {
                    TextButton(onClick = {
                        pickDate(context, today.plusDays(6), min = today) { end -> vm.pause(target, today, end); onDismiss() }
                    }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Pause for a while…") }
                }
                TextButton(onClick = onEdit, modifier = Modifier.heightIn(min = 48.dp)) { Text("Edit target") }
            }
        }
    }
}

@Composable
private fun SheetOption(status: Status, title: String, subtitle: String? = null, selected: Boolean = false, onClick: () -> Unit) {
    val t = LocalTokens.current
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(RoundedCornerShape(14.dp))
            .then(if (selected) Modifier.border(1.dp, t.statusColor(status), RoundedCornerShape(14.dp)) else Modifier)
            .clickable(role = Role.Button) { onClick() }.padding(horizontal = 12.dp, vertical = 8.dp)
            .semantics(mergeDescendants = true) { if (selected) stateDescription = "Current" },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StatusMark(status)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = t.ink)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = t.muted)
        }
    }
}

suspend fun undoSnackbar(host: SnackbarHostState, message: String, onUndo: (() -> Unit)?) {
    host.currentSnackbarData?.dismiss()
    val r = host.showSnackbar(message, actionLabel = if (onUndo != null) "Undo" else null, duration = androidx.compose.material3.SnackbarDuration.Short)
    if (r == androidx.compose.material3.SnackbarResult.ActionPerformed) onUndo?.invoke()
}

/** Days label for a target: "Weekdays", "Weekend", "Mon, Wed". */
fun scheduleLabel(h: Habit): String = if (h.everyDays == Goals.ONCE_EVERY) "Only once" else if (h.everyDays > 1) "Every ${h.everyDays} days" else when (h.schedule) {
    "WEEKDAY" -> "Weekdays"
    "WEEKEND" -> "Weekend"
    else -> Days.label(h.days)
}

/** On today's screen: what is planned for tomorrow, with a way in to plan it. */
@Composable
private fun TomorrowCard(state: TargetState, academic: AcademicState, today: LocalDate, onOpen: () -> Unit) {
    val t = LocalTokens.current
    val tomorrow = today.plusDays(1)
    val picks = academic.picks(tomorrow)
    val count = state.dueOn(tomorrow, today).size
    Card(Modifier.clickable(onClickLabel = "Plan tomorrow") { onOpen() }) {
        Column(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Tomorrow", style = MaterialTheme.typography.titleLarge, color = t.ink, modifier = Modifier.semantics { heading() })
            Text(
                if (picks.isNotEmpty()) "Study: " + picks.take(3).joinToString(", ") { p -> p.topic + (academic.course(p.courseId)?.let { " · ${it.name}" } ?: "") } + if (picks.size > 3) " and ${picks.size - 3} more" else ""
                else "No study topic yet. Tap to choose one.",
                style = MaterialTheme.typography.bodyMedium, color = t.ink,
            )
            Text(
                (if (count == 1) "1 target due" else "$count targets due") + ". Tap to plan it and add a task.",
                style = MaterialTheme.typography.bodyMedium, color = t.muted,
            )
        }
    }
}
