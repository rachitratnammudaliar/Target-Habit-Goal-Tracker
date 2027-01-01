@file:OptIn(ExperimentalMaterial3Api::class)

package com.rachitratnammudaliar.target.ui

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.material3.TextButton
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.health.connect.client.PermissionController
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rachitratnammudaliar.target.health.Health
import kotlinx.coroutines.launch
import java.time.LocalDate

@Composable
fun SettingsScreen(vm: TargetViewModel, onBack: () -> Unit, onReliability: () -> Unit = {}, onTimetable: () -> Unit = {}, onModes: () -> Unit = {}) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val connected by vm.healthConnected.collectAsStateWithLifecycle()
    val syncNote by vm.syncNote.collectAsStateWithLifecycle()
    val status = remember { vm.health.status() }
    var clearMonths by remember { mutableStateOf<Int?>(null) }
    val permissions = rememberLauncherForActivityResult(PermissionController.createRequestPermissionResultContract()) { granted ->
        if (granted.containsAll(Health.PERMISSIONS)) {
            vm.syncHealth(30)
            scope.launch { snackbar.showSnackbar("Connected. Reading the last 30 days…") }
        } else {
            vm.refreshHealthStatus()
            scope.launch { snackbar.showSnackbar(if (granted.isEmpty()) "Not connected. You can still log everything by hand." else "Some data wasn't allowed, so some targets can't tick themselves.") }
        }
    }
    LaunchedEffect(Unit) { vm.refreshHealthStatus() }

    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch {
            snackbar.showSnackbar(runCatching { vm.exportTo(uri); "Backup saved" }.getOrElse { "Couldn't save the backup: ${it.message}" })
        }
    }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            snackbar.showSnackbar(runCatching { vm.importFrom(uri); "Backup added" }.getOrElse { it.message ?: "Couldn't read the backup" })
        }
    }
    val version = remember {
        runCatching {
            @Suppress("DEPRECATION")
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull() ?: ""
    }
    fun open(pkg: String) {
        val launch = context.packageManager.getLaunchIntentForPackage(pkg)
        if (launch != null) context.startActivity(launch) else scope.launch { snackbar.showSnackbar("That app isn't installed on this phone") }
    }

    clearMonths?.let { months ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { clearMonths = null },
            title = { Text(if (months == 0) "Clear all history?" else "Clear history older than $months months?") },
            text = {
                Text(
                    if (months == 0) "Everything you've logged is deleted, including today. Your targets stay. This can't be undone."
                    else "Everything logged before ${LocalDate.now().minusMonths(months.toLong()).format(java.time.format.DateTimeFormatter.ofPattern("d MMM yyyy"))} is deleted. Your targets stay. This can't be undone.",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    clearMonths = null
                    val before = if (months == 0) LocalDate.now().plusDays(2) else LocalDate.now().minusMonths(months.toLong())
                    vm.clearHistoryBefore(before) { n -> scope.launch { snackbar.showSnackbar(if (n == 0) "Nothing that old to clear" else "Cleared $n entries") } }
                }) { Text("Clear", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { clearMonths = null }) { Text("Cancel") } },
        )
    }

    var section by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    val back: () -> Unit = { if (section.isEmpty()) onBack() else section = "" }
    androidx.activity.compose.BackHandler(enabled = section.isNotEmpty(), onBack = back)
    val pages = listOf(
        "Appearance" to "Colours, Today and bottom tabs",
        "Daily routine" to "Schedule and daily targets",
        "Reminders" to "Alerts, quiet hours and reliability",
        "Home widgets" to "Glass, contrast and shortcuts",
        "Health" to "Samsung Health and automatic tracking",
        "Backup & privacy" to "Export or restore your data",
        "History controls" to "Clear old activity or start fresh",
    )
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(section.ifEmpty { "Settings" }) },
                navigationIcon = { IconButton(onClick = back) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") } },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        androidx.compose.runtime.key(section) {
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (section.isEmpty()) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    FilledTonalButton(onClick = onModes, modifier = Modifier.weight(1f).heightIn(min = 52.dp)) { Text("Exam & vacation") }
                    FilledTonalButton(onClick = onTimetable, modifier = Modifier.weight(1f).heightIn(min = 52.dp)) { Text("Timetable") }
                }
                pages.forEach { (title, hint) ->
                    Card(onClick = { section = title }, modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                        shape = RoundedCornerShape(16.dp)) {
                        Row(Modifier.padding(16.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(title, style = MaterialTheme.typography.titleMedium)
                                Text(hint, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text("›", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
                Text("What’s new in 4.1 · A new exam dashboard, larger task rows, mint themes and quicker access to settings. Rose is still available in Appearance.", style = MaterialTheme.typography.bodyMedium)
                Text("Target $version", style = MaterialTheme.typography.labelLarge)
            }
            if (section == "Appearance") {
                SectionLabel("Look")
                val theme by vm.prefs.theme.collectAsStateWithLifecycle()
                ThemePicker(theme) { vm.prefs.setTheme(it) }
                HorizontalDivider(Modifier.padding(vertical = 4.dp))
                HomeLookSettings(vm)
            }
            if (section == "Daily routine") {
                RoutineSettings(vm)
            }
            if (section == "Reminders") {
                SectionLabel("Reminders")
                val reliable = remember { ReliabilityState.read(context) }
                OutlinedButton(onClick = onReliability, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                    Text(if (reliable.allGood) "Reliability check: all set" else "Reliability check: needs attention")
                }
                var capsuleOn by remember { mutableStateOf(vm.prefs.capsuleOn) }
                SwitchRow("Capsule notification", "Off by default. A quiet line that stays: targets done today, and the next exam or open target", capsuleOn) {
                    capsuleOn = it; vm.prefs.capsuleOn = it; com.rachitratnammudaliar.target.notify.Alarms.rescheduleAsync(context)
                }
                var holdCheckin by remember { mutableStateOf(vm.prefs.holdCheckinOn) }
                SwitchRow("Hold the line check-in", "Weekdays at 23:00: did you hold the line? Weekends are off", holdCheckin) {
                    holdCheckin = it; vm.prefs.holdCheckinOn = it; com.rachitratnammudaliar.target.notify.Alarms.rescheduleAsync(context)
                }
                val n by vm.prefs.notify.collectAsStateWithLifecycle()
                fun setN(x: com.rachitratnammudaliar.target.domain.NotifySettings) { vm.prefs.setNotify(x); com.rachitratnammudaliar.target.notify.Alarms.rescheduleAsync(context) }
                SwitchRow("Evening summary", "At ${com.rachitratnammudaliar.target.domain.Times.format(n.summaryMinutes)}: how the day went", n.summaryOn) { setN(n.copy(summaryOn = it)) }
                if (n.summaryOn) TextButton(onClick = { pickTime(context, n.summaryMinutes) { m -> setN(n.copy(summaryMinutes = m)) } }) { Text("Change the summary time") }
                SwitchRow("Deadlines", "The evening before, at 18:00, for work not started", n.deadlinesOn) { setN(n.copy(deadlinesOn = it)) }
                SwitchRow("Monthly backup reminder", "On the 1st, if you haven't exported a backup for a month", n.backupOn) { setN(n.copy(backupOn = it)) }
                SwitchRow(
                    "Quiet hours",
                    if (n.quietStart >= 0) "No notifications from ${com.rachitratnammudaliar.target.domain.Times.format(n.quietStart)} to ${com.rachitratnammudaliar.target.domain.Times.format(n.quietEnd)}" else "Off",
                    n.quietStart >= 0,
                ) { on -> setN(if (on) n.copy(quietStart = 23 * 60 + 30, quietEnd = 7 * 60) else n.copy(quietStart = -1)) }
                if (n.quietStart >= 0) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { pickTime(context, n.quietStart) { m -> setN(n.copy(quietStart = m)) } }, modifier = Modifier.heightIn(min = 48.dp)) { Text("From ${com.rachitratnammudaliar.target.domain.Times.format(n.quietStart)}") }
                    OutlinedButton(onClick = { pickTime(context, n.quietEnd) { m -> setN(n.copy(quietEnd = m)) } }, modifier = Modifier.heightIn(min = 48.dp)) { Text("To ${com.rachitratnammudaliar.target.domain.Times.format(n.quietEnd)}") }
                }
                Text("At most a day", style = MaterialTheme.typography.bodyMedium)
                ChipRow(listOf(5, 10, 15, 25), n.dailyCap, { "$it" }, { setN(n.copy(dailyCap = it)) })
                Hint("Each notification has Snooze 15 min. Lesson prompts left unanswered stay open in the app.")
            }
            if (section == "Home widgets") {
                WidgetLookSettings(vm)
            }
            if (section == "Health") {
                Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Samsung Health", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        when (status) {
                            Health.Status.NOT_SUPPORTED -> Text("Health Connect isn't available on this phone, so targets are logged by hand.")
                            Health.Status.NEEDS_UPDATE -> {
                                Text("Health Connect needs an update from the Play Store first.")
                                FilledTonalButton(onClick = {
                                    runCatching {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse("market://details?id=${Health.HEALTH_CONNECT}")))
                                    }
                                }) { Text("Update Health Connect") }
                            }
                            Health.Status.AVAILABLE -> {
                                Text(
                                    if (connected) "Connected. Steps, workouts, distance and calories fill in your targets automatically. ${syncNote}"
                                    else "Let targets like Run 10 km or 10,000 steps tick themselves. Target only reads; it never writes or sends anything.",
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    if (connected) {
                                        Button(onClick = { vm.syncHealth(30) }) { Text("Sync now") }
                                        OutlinedButton(onClick = { permissions.launch(Health.PERMISSIONS) }) { Text("Permissions") }
                                    } else {
                                        Button(onClick = { permissions.launch(Health.PERMISSIONS) }) { Text("Connect") }
                                    }
                                }
                                Text(
                                    "One-time setup in Samsung Health: open it → ☰ or profile → Settings → Health Connect, and allow Samsung Health to share " +
                                        "steps, exercise, distance and calories. Target reads it from there, on this phone.",
                                    style = MaterialTheme.typography.bodySmall,
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(onClick = { open(Health.SAMSUNG_HEALTH) }) { Text("Open Samsung Health") }
                                }
                            }
                        }
                    }
                }
            }
            if (section == "Backup & privacy") {
                SectionLabel("Backup")
                Text(
                    "Save everything to a file you keep: targets and history, courses and grades, timetable, study time and goals. " +
                        "Import it on a new phone. Nothing is backed up to the cloud.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(vm.prefs.lastExport?.let { "Last exported ${it.format(java.time.format.DateTimeFormatter.ofPattern("d MMM yyyy"))}." } ?: "Not exported yet.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    FilledTonalButton(onClick = { exporter.launch("target-backup-${LocalDate.now()}.json") }) { Text("Export") }
                    OutlinedButton(onClick = { importer.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) }) { Text("Import") }
                }
                HorizontalDivider(Modifier.padding(vertical = 4.dp))
                SectionLabel("Privacy")
                Text(
                    "Target works completely offline. It has no internet permission, no account, no ads and no tracking. " +
                        "Everything stays on this phone and is never copied to a cloud backup; a direct phone-to-phone transfer on Android 12+ can move it to your new phone. " +
                        "Health data is only read, through Health Connect on this phone, to tick your targets; it's never written, shared or sent anywhere.",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            if (section == "History controls") {
                SectionLabel("Start fresh")
                Text("Delete what you achieved so far: target history, study time, lesson answers and study picks. Your targets, goals, courses, scores and settings stay. Export a backup first if you might want it back.", style = MaterialTheme.typography.bodyMedium)
                var confirmFresh by remember { mutableStateOf(false) }
                OutlinedButton(onClick = { confirmFresh = true }) { Text("Start fresh") }
                if (confirmFresh) androidx.compose.material3.AlertDialog(
                    onDismissRequest = { confirmFresh = false },
                    title = { Text("Start fresh?") },
                    text = { Text("This deletes your history of achieved targets, study time and lesson answers. Targets, goals, courses, scores and settings are kept. It can't be undone.") },
                    confirmButton = { TextButton(onClick = { confirmFresh = false; vm.startFresh { scope.launch { snackbar.showSnackbar("Fresh start done") } } }) { Text("Delete history") } },
                    dismissButton = { TextButton(onClick = { confirmFresh = false }) { Text("Cancel") } },
                )

                HorizontalDivider(Modifier.padding(vertical = 4.dp))
                SectionLabel("Clear old history")
                Text("Delete what you logged before a date. Your targets stay; streaks and charts only use what's left. Export a backup first if you might want it back.", style = MaterialTheme.typography.bodyMedium)
                ChipRow(listOf(3, 6, 12, 0), null, { if (it == 0) "Everything" else "Older than $it months" }, { clearMonths = it })
            }
        }
        }
    }
}
