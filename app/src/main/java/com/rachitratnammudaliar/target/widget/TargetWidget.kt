package com.rachitratnammudaliar.target.widget

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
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
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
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
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.rachitratnammudaliar.target.MainActivity
import com.rachitratnammudaliar.target.R
import com.rachitratnammudaliar.target.data.AppDatabase
import com.rachitratnammudaliar.target.data.DayActions
import com.rachitratnammudaliar.target.data.Prefs
import com.rachitratnammudaliar.target.data.goal
import com.rachitratnammudaliar.target.data.kindValue
import com.rachitratnammudaliar.target.data.toLog
import com.rachitratnammudaliar.target.domain.DayRules
import com.rachitratnammudaliar.target.domain.Event
import com.rachitratnammudaliar.target.domain.EventKind
import com.rachitratnammudaliar.target.domain.Goals
import com.rachitratnammudaliar.target.domain.Kind
import com.rachitratnammudaliar.target.domain.DaySequence
import com.rachitratnammudaliar.target.domain.Status
import com.rachitratnammudaliar.target.notify.Alarms
import com.rachitratnammudaliar.target.notify.Notifier
import com.rachitratnammudaliar.target.ui.TargetState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime

/** One target on today's widget. */
internal data class Tile(
    val id: Long,
    val title: String,
    val line: String,
    val done: Boolean,
    /** A time target: it gets the "At…" button for choosing when it was done. */
    val timed: Boolean,
)

internal data class WidgetData(val tiles: List<Tile>, val done: Int, val due: Int)

private val BG = ColorProvider(day = Color(0xC7FFFFFF), night = Color(0xD9121214))
private val CARD = ColorProvider(day = Color(0x14000000), night = Color(0x1FFFFFFF))
private val INK = ColorProvider(day = Color(0xFF111111), night = Color(0xFFFFFFFF))
private val MUTED = ColorProvider(day = Color(0x99000000), night = Color(0xB3FFFFFF))
private val ACCENT = ColorProvider(day = Color(0xFF8E1B45), night = Color(0xFFFF6FA1))
private val ON_ACCENT = ColorProvider(day = Color(0xFFFFFFFF), night = Color(0xFF17080E))
private val DONE = ColorProvider(day = Color(0xFF1F6B45), night = Color(0xFF6FD3A0))

internal val TargetKey = ActionParameters.Key<Long>("targetId")

/** Today's targets, medium size: a tile each, with a circle to tap for done and "At…" for the time. */
class TargetWidget : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Single

    private suspend fun frame(context: Context) = load(context) to Prefs.get(context).widgetLook.value.alpha

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val first = frame(context)
        provideContent {
            // Reloads whenever the app or a tap asks for a redraw, even while this widget's session is still open.
            val tick = androidx.glance.currentState(RefreshKey) ?: 0L
            val f by androidx.compose.runtime.produceState(first, tick) { value = runCatching { frame(context) }.getOrDefault(value) }
            androidx.compose.runtime.CompositionLocalProvider(LocalGlass provides glass(f.second)) { WidgetContent(f.first) }
        }
    }

    companion object {
        /** Redraw every placed widget, from anywhere (the app, after a change). */
        fun refresh(context: Context) {
            val app = context.applicationContext
            CoroutineScope(Dispatchers.Default).launch {
                TargetWidget().redraw(app)
                CapsuleWidget().redraw(app)
                runCatching { RoutineWidget().redraw(app) }
                runCatching { com.rachitratnammudaliar.target.notify.Capsule.refresh(app) }
            }
        }

        internal suspend fun load(context: Context): WidgetData {
            val dao = AppDatabase.get(context).dao()
            val state = TargetState(dao.targets(), dao.logs(), Prefs.get(context).rulesFrom)
            val today = LocalDate.now()
            val metas = Prefs.get(context).metas.value
            // Skipped targets (paused by exam focus, a rest day or a ⏭) are left out, so the count is only what still counts.
            val ordered = state.dueOn(today, today).filter { state.dayState(it, today, today).status != Status.SKIPPED }.sortedBy { DaySequence.rank(it.kindValue() == Kind.BY_TIME, it.timeMinutes, metas[it.id]?.area, it.name) }
            val tiles = ordered.map { t ->
                val s = state.dayState(t, today, today)
                val kind = t.kindValue()
                val line = when {
                    kind == Kind.BY_TIME && s.time != null -> "Done at ${WidgetText.clock(s.time)}" + if (s.late) ", late" else ""
                    kind == Kind.BY_TIME -> "By ${WidgetText.clock(Goals.targetTime(t.goal(), state.logs(t.id, today), today))}"
                    kind == Kind.AMOUNT -> WidgetText.amount(s.amount ?: 0.0, t.goalValue, t.unit)
                    else -> s.status.label
                }
                Tile(t.id, "${t.emoji} ${t.name}", line, s.status == Status.DONE, kind == Kind.BY_TIME)
            }.sortedBy { it.done }
            return WidgetData(tiles, tiles.count { it.done }, tiles.size)
        }
    }
}

class TargetWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = TargetWidget()
}

@Composable
private fun WidgetContent(d: WidgetData) {
    val openApp = actionStartActivity(Intent(LocalContext.current, MainActivity::class.java))
    Column(
        modifier = GlanceModifier.fillMaxSize().background(LocalGlass.current).cornerRadius(28.dp).padding(12.dp),
    ) {
        Row(
            modifier = GlanceModifier.fillMaxWidth().clickable(openApp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Today", style = TextStyle(color = INK, fontWeight = FontWeight.Bold, fontSize = 15.sp), modifier = GlanceModifier.defaultWeight())
            Text("${d.done} of ${d.due} done", style = TextStyle(color = MUTED, fontSize = 12.sp))
        }
        Spacer(GlanceModifier.height(6.dp))
        if (d.tiles.isEmpty()) {
            Box(GlanceModifier.fillMaxSize().clickable(openApp), contentAlignment = Alignment.Center) {
                Text("Nothing due today", style = TextStyle(color = MUTED, fontSize = 13.sp))
            }
        } else {
            LazyColumn(modifier = GlanceModifier.fillMaxSize()) {
                items(d.tiles, { it.id }) { t -> TileRow(t, openApp) }
            }
        }
    }
}

@Composable
private fun TileRow(t: Tile, openApp: androidx.glance.action.Action) {
    Box(GlanceModifier.fillMaxWidth().padding(bottom = 5.dp)) {
        Row(
            modifier = GlanceModifier.fillMaxWidth().background(CARD).cornerRadius(16.dp).padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Image(
                provider = ImageProvider(if (t.done) R.drawable.widget_circle_done else R.drawable.widget_circle),
                contentDescription = if (t.done) "Done. Tap to undo" else "Tap to mark done",
                colorFilter = ColorFilter.tint(if (t.done) DONE else ACCENT),
                modifier = GlanceModifier.size(34.dp).padding(3.dp).clickable(actionRunCallback<TapCircleAction>(actionParametersOf(TargetKey to t.id))),
            )
            Spacer(GlanceModifier.width(8.dp))
            Column(modifier = GlanceModifier.defaultWeight().clickable(openApp)) {
                Text(t.title, maxLines = 1, style = TextStyle(color = INK, fontWeight = FontWeight.Medium, fontSize = 14.sp))
                Text(t.line, maxLines = 1, style = TextStyle(color = if (t.done) DONE else MUTED, fontSize = 12.sp))
            }
            if (t.timed) {
                Spacer(GlanceModifier.width(6.dp))
                val doneAt = actionStartActivity(Intent(LocalContext.current, DoneAtActivity::class.java).putExtra("targetId", t.id))
                Box(
                    modifier = GlanceModifier.background(ACCENT).cornerRadius(14.dp).padding(horizontal = 10.dp, vertical = 6.dp)
                        .clickable(doneAt),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("At…", style = TextStyle(color = ON_ACCENT, fontWeight = FontWeight.Medium, fontSize = 12.sp))
                }
            }
        }
    }
}

/** The circle: Done now, or undo when it is already done. A time target saves the time it was tapped. */
class TapCircleAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val id = parameters[TargetKey] ?: return
        val db = AppDatabase.get(context)
        val target = db.dao().target(id) ?: return
        val today = LocalDate.now()
        val logs = db.dao().logs().filter { it.targetId == id && it.epochDay == today.toEpochDay() }.map { it.toLog() }
        val state = DayRules.state(target.goal(), logs, today, today, Prefs.get(context).rulesFrom)
        when {
            state.status == Status.DONE -> DayActions.mark(db, id, today, Status.PENDING)
            target.kindValue() == Kind.BY_TIME -> LocalTime.now().let { DayActions.logTime(db, target, today, it.hour * 60 + it.minute) }
            else -> DayActions.mark(db, id, today, Status.DONE)
        }
        Notifier.cancel(context, Event(EventKind.TARGET, id, today, -1))
        TargetWidget().redraw(context)
        TargetWidget.refresh(context)
        Alarms.reschedule(context)
    }
}

/** A small home screen capsule: "3 of 12" and the next exam or the first open target. Tap to open the app. */
class CapsuleWidget : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Single

    private suspend fun frame(context: Context): Triple<String, String, Int> {
        val data = TargetWidget.load(context)
        val modes = Prefs.get(context).modes.value
        val today = LocalDate.now()
        val look = Prefs.get(context).widgetLook.value
        val autoTitle = com.rachitratnammudaliar.target.domain.CapsuleText.title(data.done, data.due, modes, today)
        val routine = runCatching { com.rachitratnammudaliar.target.routine.RoutineRepo.load(context) }.getOrNull()
        // "Next" follows the routine, like the routine widget, when there is one.
        val routineNext = (routine?.now as? com.rachitratnammudaliar.target.domain.RoutineNow.Do)?.let { "${it.step.emoji} ${it.title}" }
        val nextTitle = routineNext ?: data.tiles.firstOrNull { !it.done }?.title
        val autoDetail = com.rachitratnammudaliar.target.domain.CapsuleText.detail(modes, today, nextTitle)
        fun line(l: com.rachitratnammudaliar.target.domain.CapsuleLine, auto: String): String = when (l) {
            com.rachitratnammudaliar.target.domain.CapsuleLine.AUTO -> auto
            com.rachitratnammudaliar.target.domain.CapsuleLine.COUNT -> if (data.due == 0) "Nothing due" else "${data.done} of ${data.due} done"
            com.rachitratnammudaliar.target.domain.CapsuleLine.NEXT -> nextTitle?.let { "Next: $it" } ?: "All done today"
            com.rachitratnammudaliar.target.domain.CapsuleLine.STUDY -> routine?.let { "📚 ${com.rachitratnammudaliar.target.domain.Routine.hours(it.input.studyMinutes)} of ${com.rachitratnammudaliar.target.domain.Routine.hours(it.studyGoal)}" } ?: "📚 Study"
            com.rachitratnammudaliar.target.domain.CapsuleLine.CLASS -> routine?.input?.let { x ->
                x.classes.filter { !it.answered && it.end > x.now % (24 * 60) }.minByOrNull { it.start }
                    ?.let { "🎓 ${it.title} ${com.rachitratnammudaliar.target.domain.Routine.clock(it.start)}" }
            } ?: "No more classes today"
            com.rachitratnammudaliar.target.domain.CapsuleLine.NONE -> ""
        }
        val title = line(look.capsuleTop, autoTitle)
        val detail = line(look.capsuleBottom, autoDetail)
        return Triple(title, detail, look.alpha)
    }

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val first = frame(context)
        provideContent {
            val tick = androidx.glance.currentState(RefreshKey) ?: 0L
            val f by androidx.compose.runtime.produceState(first, tick) { value = runCatching { frame(context) }.getOrDefault(value) }
            androidx.compose.runtime.CompositionLocalProvider(LocalGlass provides glass(f.third)) { CapsuleContent(f.first, f.second) }
        }
    }
}

class CapsuleWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = CapsuleWidget()
}

@Composable
private fun CapsuleContent(title: String, detail: String) {
    val openApp = actionStartActivity(Intent(LocalContext.current, MainActivity::class.java))
    Column(
        GlanceModifier.fillMaxSize().background(LocalGlass.current).cornerRadius(28.dp).padding(horizontal = 18.dp, vertical = 8.dp).clickable(openApp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (title.isNotEmpty()) Text(title, style = TextStyle(color = INK, fontSize = 16.sp, fontWeight = FontWeight.Bold), maxLines = 1)
        if (detail.isNotEmpty()) Text(detail, style = TextStyle(color = MUTED, fontSize = 12.sp), maxLines = 1)
    }
}
