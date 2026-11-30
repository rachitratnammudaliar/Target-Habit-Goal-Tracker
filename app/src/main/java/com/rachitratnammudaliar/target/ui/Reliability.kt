package com.rachitratnammudaliar.target.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.rachitratnammudaliar.target.data.Prefs
import com.rachitratnammudaliar.target.domain.Status
import com.rachitratnammudaliar.target.notify.Alarms
import com.rachitratnammudaliar.target.notify.Notifier
import com.rachitratnammudaliar.target.ui.theme.LocalTokens
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** What the Reliability check looks at. Each can be fixed from its own row. */
data class ReliabilityState(val notifications: Boolean, val exactAlarms: Boolean, val batteryUnrestricted: Boolean, val samsung: Boolean) {
    val allGood: Boolean get() = notifications && exactAlarms && batteryUnrestricted

    companion object {
        fun read(context: Context): ReliabilityState {
            val pm = context.getSystemService(PowerManager::class.java)
            return ReliabilityState(
                notifications = Notifier.allowed(context),
                exactAlarms = Alarms.canExact(context),
                batteryUnrestricted = pm.isIgnoringBatteryOptimizations(context.packageName),
                samsung = Build.MANUFACTURER.equals("samsung", ignoreCase = true),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReliabilityScreen(onBack: () -> Unit) {
    val t = LocalTokens.current
    val context = LocalContext.current
    var refresh by remember { mutableIntStateOf(0) }
    val state = remember(refresh) { ReliabilityState.read(context) }
    val prefs = remember { Prefs.get(context) }
    val lifecycle = LocalLifecycleOwner.current
    // Back from a system screen: check again.
    DisposableEffect(lifecycle) {
        val o = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) { refresh++; Alarms.rescheduleAsync(context) } }
        lifecycle.lifecycle.addObserver(o)
        onDispose { lifecycle.lifecycle.removeObserver(o) }
    }
    val askNotifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { refresh++ }

    fun open(intent: Intent) {
        runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            .recoverCatching { context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    Scaffold(
        containerColor = t.bg,
        topBar = {
            TopAppBar(
                title = { Text("Reliability check") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = t.bg),
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                if (state.allGood) "Everything is set. Reminders and lesson prompts will come on time."
                else "Some settings stop reminders from coming, or make them late. Fix each one below.",
                style = MaterialTheme.typography.bodyLarge, color = t.ink,
            )
            CheckRow(
                ok = state.notifications,
                title = "Notifications",
                okText = "Allowed.",
                fixText = "Off, so you won't see reminders or lesson prompts.",
                action = "Allow",
            ) {
                if (Build.VERSION.SDK_INT >= 33 && androidx.core.content.ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                    askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    open(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
                }
            }
            CheckRow(
                ok = state.exactAlarms,
                title = "Alarms at the exact minute",
                okText = "Allowed.",
                fixText = "Not allowed, so Android may send reminders a few minutes late.",
                action = "Allow",
            ) {
                if (Build.VERSION.SDK_INT >= 31) open(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}")))
            }
            CheckRow(
                ok = state.batteryUnrestricted,
                title = "Battery",
                okText = "Unrestricted.",
                fixText = "Optimised, so Android can delay or drop reminders to save power. Choose Unrestricted for Target.",
                action = "Open battery settings",
            ) {
                open(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            }
            if (state.samsung) {
                Card {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Samsung phones", style = MaterialTheme.typography.titleMedium, color = t.ink)
                        Text(
                            "Samsung also puts apps to sleep. In Settings → Battery → Background usage limits, make sure Target isn't in " +
                                "Sleeping apps or Deep sleeping apps, and add it to Never sleeping apps.",
                            style = MaterialTheme.typography.bodyMedium, color = t.muted,
                        )
                        OutlinedButton(onClick = { open(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))) }, modifier = Modifier.heightIn(min = 48.dp)) {
                            Text("Open Target's app settings")
                        }
                    }
                }
            }
            Card {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Next reminder", style = MaterialTheme.typography.titleMedium, color = t.ink)
                    val next = prefs.nextAlarm
                    Text(
                        if (next == 0L) "Nothing planned. Turn on Remind me for a target, or add lessons to your timetable."
                        else Instant.ofEpochMilli(next).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("EEE d MMM, HH:mm")) +
                            if (prefs.nextAlarmExact) " (exact)" else " (may be a few minutes late)",
                        style = MaterialTheme.typography.bodyMedium, color = t.muted,
                    )
                }
            }
        }
    }
}

@Composable
private fun CheckRow(ok: Boolean, title: String, okText: String, fixText: String, action: String, onFix: () -> Unit) {
    val t = LocalTokens.current
    Card {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.Top) {
            StatusMark(if (ok) Status.DONE else Status.MISSED, Modifier.semantics { contentDescription = if (ok) "OK" else "Needs fixing" })
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = t.ink)
                Text(if (ok) okText else fixText, style = MaterialTheme.typography.bodyMedium, color = t.muted)
                if (!ok) Button(onClick = onFix, modifier = Modifier.heightIn(min = 48.dp)) { Text(action) }
            }
        }
    }
    Spacer(Modifier.size(0.dp))
}
