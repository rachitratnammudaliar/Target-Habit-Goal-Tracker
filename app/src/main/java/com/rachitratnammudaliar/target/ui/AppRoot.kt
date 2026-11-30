package com.rachitratnammudaliar.target.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.rachitratnammudaliar.target.health.Health
import com.rachitratnammudaliar.target.ui.theme.LocalTokens
import kotlinx.coroutines.delay
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime

enum class Tab(val label: String, val icon: ImageVector) {
    TODAY("Today", Icons.Filled.CheckCircle),
    WEEK("Week", Icons.Filled.DateRange),
    COURSES("Courses", Icons.Filled.List),
    GOALS("Goals", Icons.Filled.Star),
}

/** The app: four tabs (Today, Week, Courses, Goals) plus Add, Settings and the target editor. */
@Composable
fun AppRoot(startScreen: String = "today", vm: TargetViewModel = viewModel()) {
    var route by rememberSaveable { mutableStateOf(startScreen) }
    var tab by rememberSaveable { mutableStateOf(Tab.entries.firstOrNull { it.name.equals(startScreen, true) } ?: Tab.TODAY) }
    var today by remember { mutableStateOf(LocalDate.now()) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                today = LocalDate.now()
                vm.refreshHealthStatus()
                vm.syncHealth()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    // Roll over to the new day at midnight while the app is open.
    LaunchedEffect(today) {
        val now = LocalDateTime.now()
        delay(Duration.between(now, now.toLocalDate().plusDays(1).atStartOfDay()).toMillis() + 1_000)
        today = LocalDate.now()
    }

    val state by vm.state.collectAsStateWithLifecycle()
    val connected by vm.healthConnected.collectAsStateWithLifecycle()
    val parts = route.split(":")
    val id = parts.getOrNull(1)?.toLongOrNull() ?: 0L
    BackHandler(enabled = parts[0] == "edit" || parts[0] == "settings") { route = "tabs" }

    when (parts[0]) {
        "edit" -> EditScreen(vm, state, id, onDone = { route = "tabs" })
        "settings" -> SettingsScreen(vm, onBack = { route = "tabs" })
        else -> {
            val s = state
            val healthNote = if (s?.usesHealth == true) healthFallback(vm.health.status(), connected) else null
            Tabs(tab, onTab = { tab = it }, onAdd = { route = "edit:0" }) { padding, snackbar ->
                if (s == null) return@Tabs
                when (tab) {
                    Tab.TODAY -> TodayScreen(
                        vm, s, today, healthNote, snackbar,
                        onSettings = { route = "settings" }, onAdd = { route = "edit:0" }, onEdit = { route = "edit:$it" }, padding = padding,
                    )
                    Tab.WEEK -> ComingSoon("Week", "Targets done per day, the last 6 weeks, hit rate per target and study hours per course.", padding)
                    Tab.COURSES -> ComingSoon("Courses", "Grading tables, paste import from Moodle, and what you need on the exam.", padding)
                    Tab.GOALS -> ComingSoon("Goals", "Long-term and daily goals, worked out from your courses and targets.", padding)
                }
            }
        }
    }
}

/** What to say when fitness targets can't fill themselves; null when Samsung Health is connected. */
fun healthFallback(status: Health.Status, connected: Boolean): String? = when {
    status == Health.Status.NOT_SUPPORTED -> "Health Connect isn't on this phone, so fitness targets are entered by hand: open a target and enter the amount."
    status == Health.Status.NEEDS_UPDATE -> "Health Connect needs an update from the Play Store. Until then, enter fitness amounts by hand."
    !connected -> "Samsung Health isn't connected, so fitness targets won't fill in by themselves. Enter amounts by hand, or connect it in Settings."
    else -> null
}

@Composable
private fun Tabs(tab: Tab, onTab: (Tab) -> Unit, onAdd: () -> Unit, content: @Composable (PaddingValues, SnackbarHostState) -> Unit) {
    val t = LocalTokens.current
    val snackbar = remember { SnackbarHostState() }
    Scaffold(
        containerColor = t.bg,
        bottomBar = {
            NavigationBar(containerColor = t.card) {
                Tab.entries.forEach { item ->
                    NavigationBarItem(
                        selected = tab == item,
                        onClick = { onTab(item) },
                        icon = { Icon(item.icon, contentDescription = null) },
                        label = { Text(item.label) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = t.onAccent, indicatorColor = t.accent, selectedTextColor = t.ink,
                            unselectedIconColor = t.muted, unselectedTextColor = t.muted,
                        ),
                    )
                }
            }
        },
        floatingActionButton = {
            if (tab == Tab.TODAY) FloatingActionButton(onClick = onAdd, containerColor = t.accent, contentColor = t.onAccent) {
                Icon(Icons.Filled.Add, contentDescription = "Add")
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding -> content(padding, snackbar) }
}

@Composable
private fun ComingSoon(title: String, text: String, padding: PaddingValues) {
    val t = LocalTokens.current
    Box(Modifier.fillMaxSize().padding(padding).padding(24.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.headlineMedium, color = t.ink)
            Text(text, style = MaterialTheme.typography.bodyMedium, color = t.muted)
            Text("Coming in the next build.", style = MaterialTheme.typography.bodySmall, color = t.muted)
        }
    }
}
