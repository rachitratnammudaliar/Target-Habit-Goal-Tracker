@file:OptIn(ExperimentalMaterial3Api::class)

package com.rachitratnammudaliar.target.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.background
import com.rachitratnammudaliar.target.data.Habit
import com.rachitratnammudaliar.target.data.kindValue
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import com.rachitratnammudaliar.target.domain.Amounts
import com.rachitratnammudaliar.target.domain.DayTimes
import com.rachitratnammudaliar.target.domain.Days
import com.rachitratnammudaliar.target.domain.Goals
import com.rachitratnammudaliar.target.domain.HealthSource
import com.rachitratnammudaliar.target.domain.Kind
import com.rachitratnammudaliar.target.domain.Templates
import com.rachitratnammudaliar.target.domain.Times
import com.rachitratnammudaliar.target.health.Health
import java.time.DayOfWeek
import java.time.LocalDate

private val UNITS = listOf("km", "h", "min", "steps", "kcal", "pages", "glasses", "times")

@Composable
fun EditScreen(vm: TargetViewModel, state: TargetState?, id: Long, onDone: (savedId: Long) -> Unit, presetDay: Long? = null) {
    val context = LocalContext.current
    val isNew = id == 0L
    val existing = state?.target(id)
    val healthAvailable = vm.health.status() == Health.Status.AVAILABLE

    var loaded by rememberSaveable { mutableStateOf(isNew) }
    var name by rememberSaveable { mutableStateOf("") }
    var emoji by rememberSaveable { mutableStateOf("🎯") }
    var kind by rememberSaveable { mutableStateOf(Kind.CHECK.name) }
    var time by rememberSaveable { mutableIntStateOf(7 * 60) }
    var goalText by rememberSaveable { mutableStateOf("") }
    var unit by rememberSaveable { mutableStateOf("") }
    var stepText by rememberSaveable { mutableStateOf("") }
    var days by rememberSaveable { mutableIntStateOf(Days.ALL) }
    var health by rememberSaveable { mutableStateOf(HealthSource.NONE.name) }
    var notes by rememberSaveable { mutableStateOf("") }
    var dayTimes by rememberSaveable { mutableStateOf("") }
    var weekly by rememberSaveable { mutableIntStateOf(0) }
    var weekTotal by rememberSaveable { mutableStateOf(false) }
    var start by rememberSaveable { mutableStateOf(presetDay ?: LocalDate.now().toEpochDay()) }
    var minText by rememberSaveable { mutableStateOf("") }
    var schedule by rememberSaveable { mutableStateOf(if (presetDay != null) "ONCE" else "WEEKDAY") }
    var every by rememberSaveable { mutableIntStateOf(3) }
    var timed by rememberSaveable { mutableStateOf(false) }
    var notify by rememberSaveable { mutableStateOf(true) }
    var showErrors by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(existing?.id) {
        if (!loaded && existing != null) {
            name = existing.name
            emoji = existing.emoji
            kind = existing.kind
            time = existing.timeMinutes
            goalText = Amounts.format(existing.goalValue)
            unit = existing.unit
            stepText = Amounts.format(existing.step)
            days = existing.days
            health = existing.health
            notes = existing.notes
            dayTimes = existing.dayTimes
            weekly = existing.weeklyTimes
            weekTotal = existing.weekTotal
            start = existing.startDay
            minText = if (existing.minValue > 0) Amounts.format(existing.minValue) else ""
            schedule = if (existing.everyDays == Goals.ONCE_EVERY) "ONCE" else if (existing.everyDays > 1) "EVERY_N" else existing.schedule
            if (existing.everyDays in 2..30) every = existing.everyDays
            timed = existing.timed || existing.kindValue() == Kind.BY_TIME
            notify = existing.notify
            loaded = true
        }
    }

    val kindValue = Kind.fromName(kind)
    val healthValue = HealthSource.fromName(health)
    val goalValue = Amounts.parse(goalText)
    val defaultStep = if (healthValue != HealthSource.NONE) healthValue.step else if (unit.trim() == "h") 0.5 else 1.0
    val stepValue = if (stepText.isBlank()) defaultStep else Amounts.parse(stepText)
    // Times-a-week and weekly totals are hidden in 2.0; a 1.x target that uses them keeps them.
    val totalOn = weekTotal && kindValue == Kind.AMOUNT
    val weeklyOn = weekly > 0 && kindValue != Kind.BY_TIME && !totalOn
    val times = DayTimes.parse(dayTimes)
    val minValue = if (minText.isBlank()) 0.0 else Amounts.parse(minText)
    val minInvalid = kindValue == Kind.AMOUNT && (minValue == null || (goalValue != null && minValue >= goalValue))
    val effectiveDays = when (schedule) { "WEEKDAY" -> Days.WEEKDAYS; "WEEKEND" -> Days.WEEKEND; "EVERY_DAY", "EVERY_N", "ONCE" -> Days.ALL; else -> days }
    val hasTime = timed || kindValue == Kind.BY_TIME
    val invalid = name.isBlank() || (effectiveDays == 0 && !weeklyOn && !totalOn) || (kindValue == Kind.AMOUNT && (goalValue == null || stepValue == null || minInvalid))

    fun save() {
        if (invalid) {
            showErrors = true
            return
        }
        val base = existing ?: Habit(name = "", startDay = LocalDate.now().toEpochDay())
        vm.saveTarget(
            base.copy(
                name = name.trim().take(60),
                emoji = emoji,
                kind = kind,
                timeMinutes = time,
                goalValue = if (kindValue == Kind.AMOUNT) goalValue ?: 1.0 else base.goalValue,
                unit = unit.trim().take(20),
                step = stepValue ?: 1.0,
                days = if (effectiveDays == 0) Days.ALL else effectiveDays,
                dayTimes = if (hasTime) DayTimes.format(times.filterKeys { Days.has(effectiveDays, DayOfWeek.of(it)) }) else "",
                weeklyTimes = if (weeklyOn) weekly.coerceIn(1, 7) else 0,
                weekTotal = totalOn,
                minValue = if (kindValue == Kind.AMOUNT) minValue ?: 0.0 else 0.0,
                schedule = if (schedule == "EVERY_DAY" || schedule == "EVERY_N" || schedule == "ONCE") "CUSTOM" else schedule,
                everyDays = when (schedule) { "EVERY_N" -> every; "ONCE" -> Goals.ONCE_EVERY; else -> 0 },
                timed = hasTime,
                notify = hasTime && notify,
                startDay = start,
                health = if (kindValue == Kind.AMOUNT) health else HealthSource.NONE.name,
                notes = notes.trim().take(500),
            ),
        ) { onDone(it) }
    }

    fun useTemplate(t: com.rachitratnammudaliar.target.domain.Template) {
        name = t.name
        emoji = t.emoji
        kind = t.kind.name
        time = t.timeMinutes.takeIf { t.kind == Kind.BY_TIME } ?: time
        goalText = if (t.kind == Kind.AMOUNT) Amounts.format(t.goalValue) else ""
        unit = t.unit
        stepText = ""
        days = t.days
        schedule = when (t.days) { Days.WEEKDAYS -> "WEEKDAY"; Days.WEEKEND -> "WEEKEND"; Days.ALL -> "EVERY_DAY"; else -> "CUSTOM" }
        // 2.0 makes every target daily; times-a-week and weekly totals are hidden.
        weekly = 0
        weekTotal = false
        dayTimes = ""
        health = if (healthAvailable) t.health.name else HealthSource.NONE.name
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (isNew) "New target" else "Edit target") },
                navigationIcon = { IconButton(onClick = { onDone(0) }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") } },
                actions = { TextButton(onClick = { save() }) { Text("Save") } },
            )
        },
    ) { padding ->
        if (!loaded) return@Scaffold
        Column(
            Modifier.fillMaxSize().padding(padding).imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (isNew) {
                SectionLabel("Start from")
                ChipRow(Templates.all, null, { "${it.emoji} ${it.name}" }, { useTemplate(it) })
            }
            OutlinedTextField(
                value = name,
                onValueChange = { name = it.take(60) },
                label = { Text("Target") },
                placeholder = { Text("Wake up, Run, Library…") },
                singleLine = true,
                isError = showErrors && name.isBlank(),
                supportingText = if (showErrors && name.isBlank()) ({ Text("Give it a name") }) else null,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth(),
            )
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Templates.emojis.chunked(8).forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        row.forEach { e ->
                            Box(
                                Modifier.size(40.dp).clip(CircleShape)
                                    .background(if (e == emoji) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainer)
                                    .clickable { emoji = e },
                                contentAlignment = Alignment.Center,
                            ) { Text(e, style = MaterialTheme.typography.titleMedium) }
                        }
                    }
                }
            }

            SectionLabel("How it's met")
            ChipRow(Kind.entries, kindValue, { it.label }, { kind = it.name })
            Hint(kindValue.description)

            when (kindValue) {
                Kind.BY_TIME -> {}
                Kind.AMOUNT -> {
                    if (healthAvailable) {
                        SectionLabel("Fill in from Samsung Health")
                        ChipRow(HealthSource.entries, healthValue, { it.label }, { h ->
                            health = h.name
                            if (h != HealthSource.NONE) unit = h.unit
                        })
                        Hint(
                            if (healthValue == HealthSource.NONE) "You enter the amount yourself."
                            else "Fills in when Samsung Health records it. Without Samsung Health, you enter it by hand.",
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        NumberField(goalText, { goalText = it }, "Target amount", isError = showErrors && goalValue == null, error = "A number above 0", modifier = Modifier.weight(1f))
                        OutlinedTextField(
                            value = unit,
                            onValueChange = { unit = it.take(20) },
                            label = { Text("Unit") },
                            singleLine = true,
                            enabled = healthValue == HealthSource.NONE,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (healthValue == HealthSource.NONE) ChipRow(UNITS, unit, { it }, { unit = it })
                    if (healthValue == HealthSource.MOVEMENT) Hint("Counts walking, running and steps together: 10 km is 13,500 steps, and whichever you're further along on is used.")
                }
                Kind.CHECK -> {}
            }

            if (kindValue == Kind.AMOUNT) {
                NumberField(minText, { minText = it }, "Minimum version (optional)", isError = showErrors && minInvalid, error = "A number below the target amount")
                Hint("Run 10 km, minimum 2 km: reaching the minimum makes the day Partly done, which keeps your streak.")
            }
            if (weeklyOn || totalOn) {
                Hint(if (totalOn) "This target is a total for the week, from Target 1.x. That option is hidden now; it keeps working, and its history is kept." else "This target counts times a week, from Target 1.x. That option is hidden now; it keeps working, and its history is kept.")
            }

            SectionLabel("Which days")
            ChipRow(listOf("WEEKDAY", "WEEKEND", "EVERY_DAY", "CUSTOM", "EVERY_N", "ONCE"), schedule, {
                when (it) { "WEEKDAY" -> "Weekdays"; "WEEKEND" -> "Weekend"; "EVERY_DAY" -> "Every day"; "EVERY_N" -> "Every few days"; "ONCE" -> "Only once"; else -> "Choose days" }
            }, { schedule = it })
            if (schedule == "ONCE") {
                val todayDay = LocalDate.now().toEpochDay()
                ChipRow(listOf(0L, 1L, 2L), (start - todayDay).takeIf { it in 0L..2L }, { when (it) { 0L -> "Today"; 1L -> "Tomorrow"; else -> "In 2 days" } }, { start = todayDay + it })
                Hint("A one-off task: it shows on that day only, and the date can be changed under Starts on.")
            }
            if (schedule == "EVERY_N") {
                ChipRow(listOf(2, 3, 4, 5, 7), every, { "Every $it days" }, { every = it })
                SectionLabel("Next one")
                val todayDay = LocalDate.now().toEpochDay()
                ChipRow(listOf(0L, 1L, 2L), start - todayDay, { when (it) { 0L -> "Today"; 1L -> "Tomorrow"; else -> "In 2 days" } }, { start = todayDay + it })
                Hint("It repeats from that day, whatever the weekday: with every 3 days from Sunday, the next are Wednesday, Saturday, Tuesday.")
            }
            if (schedule == "CUSTOM") {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    DayOfWeek.entries.forEach { d ->
                        val on = Days.has(days, d)
                        Box(
                            Modifier.size(48.dp).clip(CircleShape)
                                .background(if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest)
                                .clickable(onClickLabel = if (on) "Remove ${d.name.lowercase()}" else "Add ${d.name.lowercase()}") { days = Days.toggle(days, d) }
                                .semantics { contentDescription = d.getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.getDefault()); stateDescription = if (on) "Included" else "Not included" },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(Days.short(d).take(2), color = if (on) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
                if (showErrors && days == 0) Hint("Choose at least one day", error = true)
            }
            Hint("Other days are not scheduled: they don't count and never break a streak.")

            SectionLabel("Time")
            if (kindValue != Kind.BY_TIME) {
                ChipRow(listOf(false, true), timed, { if (it) "At a time" else "Any time" }, { timed = it })
            }
            if (hasTime) {
                val weekdayDays = DayOfWeek.entries.filter { Days.has(effectiveDays, it) && it.value <= 5 }
                val weekendDays = DayOfWeek.entries.filter { Days.has(effectiveDays, it) && it.value >= 6 }
                val weekdayTime = weekdayDays.firstOrNull()?.let { times[it.value] } ?: time
                val weekendTime = weekendDays.firstOrNull()?.let { times[it.value] } ?: time
                // One time for weekdays, and its own time for the weekend (kept as that day's time).
                fun setGroup(group: List<DayOfWeek>, m: Int) {
                    val weekendOwn = group === weekendDays && weekdayDays.isNotEmpty()
                    if (!weekendOwn) time = m
                    val others = times.filterKeys { k -> group.none { it.value == k } }
                    dayTimes = DayTimes.format(if (weekendOwn) others + group.associate { it.value to m } else others)
                }
                if (weekdayDays.isNotEmpty()) {
                    OutlinedButton(onClick = { pickTime(context, weekdayTime, night = kindValue == Kind.BY_TIME) { setGroup(weekdayDays, it) } }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                        Text((if (weekendDays.isNotEmpty()) "Weekdays " else "") + (if (kindValue == Kind.BY_TIME) "by " else "at ") + Times.format(weekdayTime))
                    }
                }
                if (weekendDays.isNotEmpty()) {
                    OutlinedButton(onClick = { pickTime(context, weekendTime, night = kindValue == Kind.BY_TIME) { setGroup(weekendDays, it) } }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                        Text((if (weekdayDays.isNotEmpty()) "Weekend " else "") + (if (kindValue == Kind.BY_TIME) "by " else "at ") + Times.format(weekendTime))
                    }
                }
                if (kindValue == Kind.BY_TIME) Hint("Tap the circle when you've done it: the time is saved. After the time it still counts as done, marked late.")
                SwitchRow("Remind me", "A notification at this time, on its days", notify) { notify = it }
            }

            SectionLabel("Starts on")
            OutlinedButton(onClick = { pickDate(context, LocalDate.ofEpochDay(start)) { start = it.toEpochDay() } }, modifier = Modifier.fillMaxWidth()) {
                Text(LocalDate.ofEpochDay(start).format(java.time.format.DateTimeFormatter.ofPattern("EEE d MMM yyyy")))
            }
            Hint("Days before this don't count against you.")

            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it.take(500) },
                label = { Text("Notes (optional)") },
                minLines = 2,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(24.dp))
        }
    }
}
