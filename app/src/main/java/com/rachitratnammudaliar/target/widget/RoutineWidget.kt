package com.rachitratnammudaliar.target.widget

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalContext
import androidx.glance.action.Action
import androidx.glance.semantics.semantics
import androidx.glance.semantics.contentDescription
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.rachitratnammudaliar.target.MainActivity
import com.rachitratnammudaliar.target.domain.DayPlan
import com.rachitratnammudaliar.target.domain.Routine
import com.rachitratnammudaliar.target.domain.RoutineNow
import com.rachitratnammudaliar.target.domain.Step
import com.rachitratnammudaliar.target.notify.Alarms
import com.rachitratnammudaliar.target.routine.NightCheckActivity
import com.rachitratnammudaliar.target.routine.RoutineRepo
import com.rachitratnammudaliar.target.routine.RoutineSnapshot

private val R_BG = ColorProvider(day = Color(0xC7FFFFFF), night = Color(0xD9121214))
private val R_CARD = ColorProvider(day = Color(0x14000000), night = Color(0x1FFFFFFF))
private val R_INK = ColorProvider(day = Color(0xFF111111), night = Color(0xFFFFFFFF))
private val R_MUTED = ColorProvider(day = Color(0x99000000), night = Color(0xB3FFFFFF))
private val R_ACCENT = ColorProvider(day = Color(0xFF8E1B45), night = Color(0xFFFF6FA1))
private val R_ON_ACCENT = ColorProvider(day = Color(0xFFFFFFFF), night = Color(0xFF17080E))

private val StepKey = ActionParameters.Key<String>("step")
private val ClassKey = ActionParameters.Key<Long>("classId")

/** What the routine widget shows, worked out before drawing. */
internal data class RoutineView(
    val title: String,
    val detail: String,
    val progress: String,
    val step: Step?,
    val classId: Long?,
    val night: Boolean,
    val studyLine: String,
    val studyRunning: Boolean,
    val wakeTargetId: Long? = null,
    val showSkip: Boolean = true,
    /** 3.5: a rest day, the next exam, and the Lithuanian timer. */
    val rest: Boolean = false,
    val countdown: String = "",
    val lithuanianRunning: Boolean = false,
)

internal fun RoutineSnapshot.view(): RoutineView {
    val topic = input.topic.takeIf { it.isNotBlank() }?.let { " · $it" } ?: ""
    val studyLine = "📚 ${Routine.hours(input.studyMinutes)} / ${Routine.hours(studyGoal)}" + topic
    val progress = if (due > 0) "$done/$due" else ""
    return when (val n = now) {
        is RoutineNow.Rest -> {
            val detail = when (n.step) {
                Step.PRAY -> "🙏 Pray and worship the Almighty"
                Step.FAMILY -> "📞 Call Mom & Dad · at least 20 min"
                Step.NIGHT_PRAYER -> "🙏 Night prayer"
                else -> DayPlan.REST_TEXT
            }
            RoutineView(DayPlan.REST_TITLE, detail, progress, n.step, null, false, "", false, rest = true)
        }
        is RoutineNow.NightCheck -> RoutineView("🌙 Night check", if (openCount == 0) "All answered. Sleep well." else "$openCount left · tap to answer", progress, null, null, true, studyLine, studyRunning)
        is RoutineNow.Free -> RoutineView("✨ Free time", "Routine done for now. Study more, rest or get ahead.", progress, null, null, false, studyLine, studyRunning)
        is RoutineNow.Do -> RoutineView("${n.step.emoji} ${n.title}", n.detail, progress, n.step, n.classId, false, studyLine, studyRunning, targets[Step.WAKE]?.firstOrNull()?.id)
    }.copy(countdown = countdown.orEmpty(), lithuanianRunning = lithuanianRunning)
}

/** The daily routine, about 2×2: what to do now with Done and Skip, and the study timer underneath. */
class RoutineWidget : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Single

    private suspend fun frame(context: Context): Pair<RoutineView, Int> {
        val view = runCatching { RoutineRepo.load(context).view() }.getOrElse {
            RoutineView("Target", "Open the app to set up your routine", "", null, null, false, "", false)
        }
        val look = com.rachitratnammudaliar.target.data.Prefs.get(context).widgetLook.value
        return (if (look.showCount) view else view.copy(progress = "")).copy(showSkip = look.showSkip) to look.alpha
    }

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        // The night check notification, if the 23:00 alarm was late or missed.
        runCatching { com.rachitratnammudaliar.target.routine.RoutineTick.nightCheck(context) }
        val first = frame(context)
        provideContent {
            val tick = androidx.glance.currentState(RefreshKey) ?: 0L
            val f by androidx.compose.runtime.produceState(first, tick) { value = runCatching { frame(context) }.getOrDefault(value) }
            androidx.compose.runtime.CompositionLocalProvider(LocalGlass provides glass(f.second)) { RoutineContent(f.first) }
        }
    }
}

class RoutineWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = RoutineWidget()
}

@Composable
private fun Pill(label: String, action: Action, filled: Boolean, modifier: GlanceModifier = GlanceModifier) {
    // Icon-only pills (▶ ■ ⏭) are narrower, so three fit side by side at 2×2.
    val side = if (label.length <= 2) 9.dp else 12.dp
    Box(
        modifier = modifier.semantics {
            contentDescription = when (label) {
                "⏭" -> "Skip or reschedule"
                "▶" -> "Start timer"
                "■" -> "Stop timer"
                else -> label
            }
        }.background(if (filled) R_ACCENT else R_CARD).cornerRadius(16.dp).padding(horizontal = side, vertical = 6.dp).clickable(action),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, maxLines = 1, style = TextStyle(color = if (filled) R_ON_ACCENT else R_INK, fontWeight = FontWeight.Medium, fontSize = 13.sp))
    }
}

@Composable
private fun RoutineContent(v: RoutineView) {
    val context = LocalContext.current
    val openApp = actionStartActivity(Intent(context, MainActivity::class.java))
    val openNight = actionStartActivity(Intent(context, NightCheckActivity::class.java))
    val params = actionParametersOf(StepKey to (v.step?.name ?: ""), ClassKey to (v.classId ?: -1L))
    val done = actionRunCallback<RoutineDoneAction>(params)
    val skip = actionStartActivity(
        Intent(context, SkipActivity::class.java)
            // A different address per step, so Android never hands back the menu for an earlier step.
            .setData(android.net.Uri.parse("target://skip/${v.step?.name}/${v.classId ?: 0}/${v.title.hashCode()}"))
            .putExtra(SkipActivity.STEP, v.step?.name)
            .putExtra(SkipActivity.CLASS_ID, v.classId ?: -1L)
            .putExtra(SkipActivity.TITLE, v.title)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_MULTIPLE_TASK),
    )
    val study = actionRunCallback<RoutineStudyAction>()
    Column(GlanceModifier.fillMaxSize().background(LocalGlass.current).cornerRadius(28.dp).padding(12.dp)) {
        Column(GlanceModifier.fillMaxWidth().defaultWeight().clickable(if (v.night) openNight else openApp)) {
            val head = listOfNotNull(v.progress.takeIf { it.isNotEmpty() }?.let { "$it done" }, v.countdown.takeIf { it.isNotEmpty() }?.let { "📝 $it" }).joinToString(" · ")
            if (head.isNotEmpty()) Text(head, maxLines = 1, style = TextStyle(color = R_MUTED, fontSize = 11.sp))
            Text(v.title, maxLines = 2, style = TextStyle(color = R_INK, fontWeight = FontWeight.Bold, fontSize = 16.sp))
            if (v.detail.isNotEmpty()) Text(v.detail, maxLines = if (v.rest) 2 else 1, style = TextStyle(color = R_MUTED, fontSize = 12.sp))
        }
        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            when {
                v.night && v.detail.contains("left") -> Pill("Start", openNight, filled = true)
                v.rest && v.step != null -> Pill(if (v.step == Step.FAMILY) "✓ Called" else "🙏 Prayed", done, filled = true)
                v.rest -> Pill("+ Bonus tick", actionStartActivity(Intent(context, MainActivity::class.java).putExtra(MainActivity.EXTRA_SCREEN, "history")), filled = false)
                v.step == Step.LITHUANIAN -> {
                    val mondly = context.packageManager.getLaunchIntentForPackage(DayPlan.MONDLY)
                        ?: Intent(Intent.ACTION_VIEW, android.net.Uri.parse("market://details?id=${DayPlan.MONDLY}"))
                    Pill("Mondly", actionStartActivity(mondly.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)), filled = true)
                    Spacer(GlanceModifier.width(4.dp))
                    Pill(if (v.lithuanianRunning) "■" else "▶", actionRunCallback<RoutineLithuanianAction>(), filled = false)
                    if (v.showSkip && !v.lithuanianRunning) {
                        Spacer(GlanceModifier.width(4.dp))
                        Pill("⏭", skip, filled = false)
                    }
                }
                v.step == Step.STUDY -> {
                    Pill(if (v.studyRunning) "■ Stop" else "▶ Start", study, filled = true)
                    if (v.showSkip) {
                        Spacer(GlanceModifier.width(6.dp))
                        Pill("⏭", skip, filled = false)
                    }
                }
                v.step == Step.WAKE -> {
                    Pill("✓ Done", done, filled = true)
                    Spacer(GlanceModifier.width(6.dp))
                    val at = v.wakeTargetId?.let { Intent(context, DoneAtActivity::class.java).putExtra("targetId", it) }
                        ?: Intent(context, MainActivity::class.java).putExtra(MainActivity.EXTRA_SCREEN, "today")
                    Pill("At…", actionStartActivity(at), filled = false)
                }
                v.step == Step.SLEEP -> Unit
                v.step != null -> {
                    Pill("✓ Done", done, filled = true)
                    if (v.showSkip) {
                        Spacer(GlanceModifier.width(6.dp))
                        Pill("⏭", skip, filled = false)
                    }
                }
            }
        }
        if (!v.night && v.step != Step.STUDY && v.studyLine.isNotEmpty()) {
            Spacer(GlanceModifier.height(6.dp))
            Row(GlanceModifier.fillMaxWidth().background(R_CARD).cornerRadius(14.dp).padding(horizontal = 10.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(v.studyLine, maxLines = 1, style = TextStyle(color = R_INK, fontSize = 12.sp), modifier = GlanceModifier.defaultWeight())
                Text(if (v.studyRunning) "■" else "▶", style = TextStyle(color = R_ACCENT, fontWeight = FontWeight.Bold, fontSize = 15.sp), modifier = GlanceModifier.padding(horizontal = 6.dp).clickable(study))
            }
        }
    }
}

private suspend fun afterTap(context: Context) {
    // Redraw straight away; the alarms can follow.
    RoutineWidget().redraw(context)
    CapsuleWidget().redraw(context)
    TargetWidget.refresh(context)
    Alarms.reschedule(context)
}

class RoutineDoneAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val step = Step.entries.firstOrNull { it.name == parameters[StepKey] } ?: return
        RoutineRepo.done(context, step, parameters[ClassKey]?.takeIf { it > 0 })
        afterTap(context)
    }
}

class RoutineSkipAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val step = Step.entries.firstOrNull { it.name == parameters[StepKey] } ?: return
        RoutineRepo.skip(context, step, parameters[ClassKey]?.takeIf { it > 0 })
        afterTap(context)
    }
}

class RoutineLithuanianAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        RoutineRepo.toggleLithuanian(context)
        afterTap(context)
    }
}

class RoutineStudyAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        RoutineRepo.toggleStudy(context)
        afterTap(context)
    }
}
