package com.rachitratnammudaliar.target.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.TextButton
import androidx.compose.material3.IconButton
import androidx.compose.material.icons.filled.Settings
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
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Star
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
import java.time.LocalDate

enum class Tab(val label: String, val icon: ImageVector) {
    FOCUS("Today", Icons.Filled.Home),
    INSIGHTS("Insights", Icons.Filled.DateRange),
    TODAY("Full day", Icons.Filled.CheckCircle),
    COURSES("Study", Icons.Filled.List),
    GOALS("Goals", Icons.Filled.Star),
}

// Keep both stored routes for upgrades, shortcuts and the date editor.
internal fun bottomTabs(shown: List<Tab>): List<Tab> =
    shown.map { if (it == Tab.TODAY) Tab.FOCUS else it }.distinct()

@Composable
fun AppRoot(startScreen: String = "today", vm: TargetViewModel = viewModel()) {
    val tabNames = Tab.entries.map { it.name.lowercase() } + "week" + "history"
    var route by rememberSaveable { mutableStateOf(if (startScreen in tabNames) "tabs" else startScreen) }
    var tab by rememberSaveable { mutableStateOf(initialTab(startScreen, vm.prefs.focusHome, vm.prefs.homeLook.value)) }
    // A notification asked for a screen while the app was open.
    androidx.compose.runtime.LaunchedEffect(startScreen) {
        if (startScreen in tabNames) { tab = initialTab(startScreen, vm.prefs.focusHome, vm.prefs.homeLook.value); route = "tabs" } else if (startScreen != "today") route = startScreen
    }
    var today by remember { mutableStateOf(LocalDate.now()) }
    var now by remember { mutableStateOf(java.time.LocalTime.now()) }
    var adding by remember { mutableStateOf(false) }
    var newCourse by remember { mutableStateOf(false) }
    var goalDialog by remember { mutableStateOf(false) }
    val context = androidx.compose.ui.platform.LocalContext.current
    // Once, after the update: offer a fresh start. Nothing is deleted unless you say yes.
    var askFresh by remember { mutableStateOf(!vm.prefs.askedFreshStart) }
    if (askFresh) androidx.compose.material3.AlertDialog(
        onDismissRequest = { },
        title = { androidx.compose.material3.Text("Start fresh?") },
        text = { androidx.compose.material3.Text("Delete what you achieved so far (target history, study time, lesson answers) and start counting from today. Your targets, goals, courses, scores and settings stay.") },
        confirmButton = { androidx.compose.material3.TextButton(onClick = { askFresh = false; vm.startFresh() }) { androidx.compose.material3.Text("Start fresh") } },
        dismissButton = { androidx.compose.material3.TextButton(onClick = { askFresh = false; vm.prefs.askedFreshStart = true }) { androidx.compose.material3.Text("Keep my history") } },
    )

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                today = LocalDate.now()
                now = java.time.LocalTime.now()
                vm.refreshHealthStatus()
                vm.syncHealth()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    // Roll over to the new day at midnight, and keep the lesson card current, while the app is open.
    LaunchedEffect(today) {
        while (true) {
            delay(30_000)
            now = java.time.LocalTime.now()
            if (LocalDate.now() != today) today = LocalDate.now()
        }
    }
    // Android 13+: ask once for notifications, so reminders and lesson prompts can show.
    val askNotify = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) {
        com.rachitratnammudaliar.target.notify.Alarms.rescheduleAsync(context)
    }
    LaunchedEffect(Unit) {
        if (android.os.Build.VERSION.SDK_INT >= 33 && !vm.prefs.askedNotifications) {
            vm.prefs.askedNotifications = true
            askNotify.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    val state by vm.state.collectAsStateWithLifecycle()
    val academic by vm.academic.collectAsStateWithLifecycle()
    val connected by vm.healthConnected.collectAsStateWithLifecycle()
    val parts = route.split(":")
    val id = parts.getOrNull(1)?.toLongOrNull() ?: 0L
    BackHandler(enabled = route != "tabs") { route = if (parts[0] == "paste" && id != 0L) "course:$id" else "tabs" }

    when (parts[0]) {
        "edit" -> EditScreen(vm, state, id, onDone = { route = "tabs" }, presetDay = parts.getOrNull(2)?.toLongOrNull())
        "settings" -> SettingsScreen(vm, onBack = { route = "tabs" }, onReliability = { route = "reliability" }, onTimetable = { route = "timetable" }, onModes = { route = "modes" })
        "modes" -> ModesScreen(vm, state, academic, today, onBack = { route = "settings" })
        "reliability" -> ReliabilityScreen(onBack = { route = "settings" })
        "timetable" -> TimetableScreen(vm, academic, onBack = { route = "tabs" })
        "course" -> CourseScreen(vm, academic, id, onBack = { route = "tabs" }, onPaste = { route = "paste:$id" })
        "paste" -> PasteScreen(vm, academic, id.takeIf { it != 0L }, onBack = { route = if (id != 0L) "course:$id" else "tabs" }, onDone = { route = "course:$it" })
        "review" -> state?.let { ReviewScreen(it, academic, today, onBack = { route = "tabs" }) }
        else -> {
            val s = state
            val healthNote = if (s?.usesHealth == true) healthFallback(vm.health.status(), connected) else null
            val home by vm.prefs.homeLook.collectAsStateWithLifecycle()
            val visible = bottomTabs(home.shownTabs.map { Tab.valueOf(it) })
            BackHandler(enabled = tab == Tab.TODAY && "FOCUS" in home.shownTabs) { tab = Tab.FOCUS }
            Tabs(tab, visible, onSettings = { route = "settings" }, onTab = {
                tab = if (it == Tab.FOCUS && "FOCUS" !in home.shownTabs && tab != Tab.TODAY) Tab.TODAY else it
            }, onAdd = { adding = true }) { padding, snackbar ->
                if (s == null) return@Tabs
                when (tab) {
                    Tab.FOCUS -> FocusScreen(vm, s, today, snackbar, padding) { tab = Tab.TODAY }
                    Tab.TODAY -> TodayScreen(
                        vm, s, today, healthNote, snackbar,
                        lessonCard = { val vac by vm.modes.collectAsStateWithLifecycle(); val dayPlans by vm.plans.collectAsStateWithLifecycle(); if (!com.rachitratnammudaliar.target.domain.DayPlan.noClasses(vac, dayPlans, today)) LessonCard(academic, today, now, onSkip = { vm.skipLesson(it, today) }) { lesson, yes -> vm.answerLesson(lesson, today, yes) } },
                        modesCard = { ModesCard(vm, s, today) },
                        pickCard = { d -> StudyPickCard(vm, academic, d, today) },
                        checkinCard = { Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { HoldCard(vm, today); CheckinCard(vm, academic, today) } },
                        academic = academic, onAddOn = { route = "edit:0:$it" },
                        onSettings = { route = "settings" }, onAdd = { route = "edit:0" }, onEdit = { route = "edit:$it" }, padding = padding,
                    )
                    Tab.INSIGHTS -> InsightsScreen(vm, s, today, padding, startOnCharts = startScreen == "week") {
                        WeekScreen(s, academic, today, PaddingValues(0.dp), onReview = { route = "review" })
                    }
                    Tab.COURSES -> CoursesScreen(vm, academic, today, padding, onOpen = { route = "course:$it" }, onPaste = { route = "paste:0" }, onTimetable = { route = "timetable" }, onNew = { newCourse = true })
                    Tab.GOALS -> GoalsScreen(vm, s, academic, today, padding)
                }
            }
        }
    }

    if (adding) AddSheet(
        onDismiss = { adding = false },
        onTarget = { adding = false; route = "edit:0" },
        onCourse = { adding = false; newCourse = true },
        onPaste = { adding = false; route = "paste:0" },
        onLesson = { adding = false; route = "timetable" },
        onGoal = { adding = false; tab = Tab.GOALS; route = "tabs" },
    )
    if (newCourse) CourseDialog(com.rachitratnammudaliar.target.data.Course(name = ""), onDismiss = { newCourse = false }, onSave = { c ->
        newCourse = false
        vm.saveCourse(c) { route = "course:$it" }
    })
}

/** Which tab to open first: Focus for the usual start (and the notifications that open Today), unless it is switched off. */
fun initialTab(startScreen: String, focusHome: Boolean, look: com.rachitratnammudaliar.target.domain.HomeLook = com.rachitratnammudaliar.target.domain.HomeLook()): Tab =
    if (startScreen == "history") Tab.TODAY else if (startScreen == "today") Tab.valueOf(look.start(focusHome)) else if (startScreen == "week") Tab.INSIGHTS else Tab.entries.firstOrNull { it.name.equals(startScreen, true) } ?: Tab.TODAY

/** What to say when fitness targets can't fill themselves; null when Samsung Health is connected. */
fun healthFallback(status: Health.Status, connected: Boolean): String? = when {
    status == Health.Status.NOT_SUPPORTED -> "Health Connect isn't on this phone, so fitness targets are entered by hand: open a target and enter the amount."
    status == Health.Status.NEEDS_UPDATE -> "Health Connect needs an update from the Play Store. Until then, enter fitness amounts by hand."
    !connected -> "Samsung Health isn't connected, so fitness targets won't fill in by themselves. Enter amounts by hand, or connect it in Settings."
    else -> null
}

@Composable
private fun Tabs(tab: Tab, shown: List<Tab>, onSettings: () -> Unit, onTab: (Tab) -> Unit, onAdd: () -> Unit, content: @Composable (PaddingValues, SnackbarHostState) -> Unit) {
    val t = LocalTokens.current
    val snackbar = remember { SnackbarHostState() }
    Scaffold(
        containerColor = t.bg,
        topBar = {
            Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically) {
                if (tab != Tab.INSIGHTS) {
                    IconButton(onClick = onAdd) {
                        Icon(Icons.Filled.Add, contentDescription = "Add", tint = t.onAccent,
                            modifier = Modifier.size(36.dp).background(t.accent, CircleShape).padding(6.dp))
                    }
                }
                if (tab == Tab.FOCUS || tab == Tab.TODAY) {
                    TextButton(onClick = { onTab(if (tab == Tab.FOCUS) Tab.TODAY else Tab.FOCUS) },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                        Text(if (tab == Tab.FOCUS) "Full day & history" else "Back to now", style = MaterialTheme.typography.labelLarge)
                    }
                }
                if (tab != Tab.FOCUS && tab != Tab.TODAY) {
                    Text(tab.label, modifier = Modifier.weight(1f).padding(start = 10.dp), style = MaterialTheme.typography.headlineMedium, color = t.ink)
                }
                if (tab != Tab.TODAY) IconButton(onClick = onSettings) {
                    Icon(Icons.Filled.Settings, contentDescription = "Settings", tint = t.ink)
                }
            }
        },
        bottomBar = {
            NavigationBar(containerColor = t.card) {
                shown.forEach { item ->
                    NavigationBarItem(
                        selected = tab == item || (tab == Tab.TODAY && item == Tab.FOCUS),
                        onClick = { onTab(item) },
                        icon = { Icon(item.icon, contentDescription = null) },
                        // Tab labels grow with the text size up to 1.6x and can wrap; everything else scales fully.
                        label = {
                            val scale = androidx.compose.ui.platform.LocalDensity.current.fontScale
                            val base = MaterialTheme.typography.labelMedium
                            Text(item.label, maxLines = 2, style = base.copy(fontSize = base.fontSize * (minOf(scale, 1.6f) / scale)))
                        },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = t.accent, indicatorColor = t.accent.copy(alpha = 0.15f), selectedTextColor = t.accent,
                            unselectedIconColor = t.muted, unselectedTextColor = t.muted,
                        ),
                    )
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding -> content(padding, snackbar) }
}
