package com.rachitratnammudaliar.target.routine

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.rachitratnammudaliar.target.data.AppDatabase
import com.rachitratnammudaliar.target.data.DayActions
import com.rachitratnammudaliar.target.data.Entry
import com.rachitratnammudaliar.target.data.Prefs
import com.rachitratnammudaliar.target.data.kindValue
import com.rachitratnammudaliar.target.domain.Kind
import com.rachitratnammudaliar.target.domain.LogType
import com.rachitratnammudaliar.target.domain.Status
import com.rachitratnammudaliar.target.domain.Step
import com.rachitratnammudaliar.target.notify.Alarms
import com.rachitratnammudaliar.target.ui.TargetState
import com.rachitratnammudaliar.target.ui.theme.AppTheme
import com.rachitratnammudaliar.target.ui.theme.LocalTokens
import com.rachitratnammudaliar.target.widget.TargetWidget
import kotlinx.coroutines.launch
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.roundToInt

/** One question of the night check: a target or a lesson still without an answer today. */
data class NightCard(
    val key: String,
    val title: String,
    val line: String,
    val targetId: Long? = null,
    val lessonId: Long? = null,
    /** AMOUNT targets: how much is logged, its unit and the step for − and +. */
    val amount: Double? = null,
    val unit: String = "",
    val step: Double = 0.5,
)

/**
 * The night check: a card for each target and lesson not answered today. Swipe right for Done, left for
 * Missed, up for Partly (for a lesson: attended, missed, skipped), or use the buttons. Amounts can be fixed
 * on the card first, like the hours studied.
 */
class NightCheckActivity : ComponentActivity() {
    private var cards by mutableStateOf<List<NightCard>?>(null)
    private lateinit var day: LocalDate

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        day = RoutineRepo.routineDay()
        RoutineTick.cancel(this, RoutineTick.NIGHT_NOTE)
        lifecycleScope.launch { cards = load() }
        val prefs = Prefs.get(this)
        setContent {
            val theme by prefs.theme.collectAsStateWithLifecycle()
            AppTheme(theme) {
                Screen(cards, day, onAnswer = { card, answer -> answer(card, answer) }, onAmount = { card, value -> setAmount(card, value) }, onClose = { finish() })
            }
        }
    }

    private suspend fun load(): List<NightCard> {
        val db = AppDatabase.get(this)
        val prefs = Prefs.get(this)
        val today = LocalDate.now()
        val state = TargetState(db.dao().targets(), db.dao().logs(), prefs.rulesFrom)
        val targets = state.dueOn(day, today)
            .filter { Step.ofTarget(it.name) != Step.SLEEP && state.dayState(it, day, today).status == Status.PENDING }
            .sortedBy { Step.ofTarget(it.name)?.ordinal ?: Step.entries.size }
            .map { t ->
                val s = state.dayState(t, day, today)
                val amount = if (t.kindValue() == Kind.AMOUNT) s.amount ?: 0.0 else null
                NightCard("t${t.id}", "${t.emoji} ${t.name}", if (amount != null) "Logged so far" else "Did you do it today?", targetId = t.id, amount = amount, unit = t.unit, step = if (t.step > 0) t.step else 0.5)
            }
        val marks = db.academic().lessonMarks().filter { it.epochDay == day.toEpochDay() }.map { it.lessonId }.toSet()
        val lessons = if (com.rachitratnammudaliar.target.domain.DayPlan.noClasses(prefs.modes.value, prefs.plans.value, day)) emptyList() else db.academic().lessons()
            .filter { !it.archived && it.weekday == day.dayOfWeek.value && it.id !in marks }
            .sortedBy { it.startMinutes }
            .map { NightCard("l${it.id}", "🎓 ${it.title}", "Were you at the lesson?", lessonId = it.id) }
        return lessons + targets
    }

    enum class Answer { DONE, PARTLY, MISSED }

    private fun answer(card: NightCard, a: Answer) {
        cards = cards?.filterNot { it.key == card.key }
        lifecycleScope.launch {
            val db = AppDatabase.get(this@NightCheckActivity)
            card.lessonId?.let { id ->
                when (a) {
                    Answer.DONE -> DayActions.answerLesson(db, id, day, true)
                    Answer.MISSED -> DayActions.answerLesson(db, id, day, false)
                    Answer.PARTLY -> DayActions.skipLesson(db, id, day)
                }
            }
            card.targetId?.let { id ->
                val status = when (a) { Answer.DONE -> Status.DONE; Answer.PARTLY -> Status.PARTLY; Answer.MISSED -> Status.MISSED }
                DayActions.mark(db, id, day, status, card.amount)
            }
            TargetWidget.refresh(applicationContext)
            Alarms.reschedule(applicationContext)
        }
    }

    /** Sets the day's hand-logged amount to [value], replacing what was added before. */
    private fun setAmount(card: NightCard, value: Double) {
        val id = card.targetId ?: return
        val v = value.coerceAtLeast(0.0)
        cards = cards?.map { if (it.key == card.key) it.copy(amount = v) else it }
        lifecycleScope.launch {
            val dao = AppDatabase.get(this@NightCheckActivity).dao()
            dao.deleteOfType(id, day.toEpochDay(), LogType.AMOUNT.name)
            if (v > 0) dao.insert(Entry(targetId = id, epochDay = day.toEpochDay(), type = LogType.AMOUNT.name, value = v))
        }
    }
}

private fun number(v: Double): String = if (v == v.roundToInt().toDouble()) v.roundToInt().toString() else "%.2f".format(v).trimEnd('0').trimEnd('.')

@Composable
private fun Screen(
    cards: List<NightCard>?,
    day: LocalDate,
    onAnswer: (NightCard, NightCheckActivity.Answer) -> Unit,
    onAmount: (NightCard, Double) -> Unit,
    onClose: () -> Unit,
) {
    val t = LocalTokens.current
    Column(
        Modifier.fillMaxSize().background(t.bg).safeDrawingPadding().padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("🌙 Night check", color = t.ink, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                Text(if (day == LocalDate.now()) "Today" else "Last night", color = t.muted, fontSize = 14.sp)
            }
            TextButton(onClick = onClose) { Text("Close", color = t.accent) }
        }
        Spacer(Modifier.height(16.dp))
        when {
            cards == null -> Unit
            cards.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("All answered", color = t.ink, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(6.dp))
                    Text("Sleep well. In bed by 23:30 is checked from your phone in the morning.", color = t.muted, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(20.dp))
                    Button(onClick = onClose) { Text("Done") }
                }
            }
            else -> {
                Text("${cards.size} left", color = t.muted, fontSize = 14.sp)
                Spacer(Modifier.height(16.dp))
                SwipeCard(cards.first(), onAnswer, onAmount, Modifier.weight(1f))
                Spacer(Modifier.height(8.dp))
                Text("Swipe right: ${if (cards.first().lessonId != null) "Attended" else "Done"} · left: Missed · up: ${if (cards.first().lessonId != null) "Skipped" else "Partly"}", color = t.muted, fontSize = 12.sp, textAlign = TextAlign.Center)
            }
        }
    }
}

@Composable
private fun SwipeCard(card: NightCard, onAnswer: (NightCard, NightCheckActivity.Answer) -> Unit, onAmount: (NightCard, Double) -> Unit, modifier: Modifier = Modifier) {
    val t = LocalTokens.current
    val scope = rememberCoroutineScope()
    val x = remember(card.key) { Animatable(0f) }
    val y = remember(card.key) { Animatable(0f) }
    val limit = with(LocalDensity.current) { 120.dp.toPx() }
    val lesson = card.lessonId != null
    val labels = if (lesson) Triple("Attended", "Skipped", "Missed") else Triple("Done", "Partly", "Missed")
    val hint = when {
        x.value > limit / 2 -> labels.first
        x.value < -limit / 2 -> labels.third
        y.value < -limit / 2 -> labels.second
        else -> ""
    }
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Column(
            Modifier
                .weight(1f)
                .offset { IntOffset(x.value.roundToInt(), y.value.coerceAtMost(0f).roundToInt()) }
                .fillMaxWidth()
                .clip(RoundedCornerShape(28.dp))
                .background(t.card)
                .semantics { contentDescription = "${card.title}. Swipe right for ${labels.first}, left for ${labels.third}, up for ${labels.second}." }
                .pointerInput(card.key) {
                    detectDragGestures(
                        onDragEnd = {
                            val answer = when {
                                x.value > limit -> NightCheckActivity.Answer.DONE
                                x.value < -limit -> NightCheckActivity.Answer.MISSED
                                y.value < -limit && abs(x.value) < limit -> NightCheckActivity.Answer.PARTLY
                                else -> null
                            }
                            if (answer != null) onAnswer(card, answer)
                            else scope.launch { launch { x.animateTo(0f) }; y.animateTo(0f) }
                        },
                    ) { change, drag ->
                        change.consume()
                        scope.launch { x.snapTo(x.value + drag.x); y.snapTo(y.value + drag.y) }
                    }
                }
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(hint.ifEmpty { " " }, color = t.accent, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            Text(card.title, color = t.ink, fontSize = 26.sp, lineHeight = 34.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
            Spacer(Modifier.height(6.dp))
            Text(card.line, color = t.muted, textAlign = TextAlign.Center)
            card.amount?.let { a ->
                Spacer(Modifier.height(16.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    OutlinedButton(onClick = { onAmount(card, a - card.step) }) { Text("−") }
                    Text("${number(a)} ${card.unit}".trim(), color = t.ink, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                    OutlinedButton(onClick = { onAmount(card, a + card.step) }) { Text("+") }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
        Spacer(Modifier.height(20.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { onAnswer(card, NightCheckActivity.Answer.MISSED) }, modifier = Modifier.weight(1f).height(56.dp)) { Text(labels.third) }
            OutlinedButton(onClick = { onAnswer(card, NightCheckActivity.Answer.PARTLY) }, modifier = Modifier.weight(1f).height(56.dp)) { Text(labels.second) }
            Button(onClick = { onAnswer(card, NightCheckActivity.Answer.DONE) }, modifier = Modifier.weight(1f).height(56.dp), colors = ButtonDefaults.buttonColors(containerColor = t.done)) { Text(labels.first) }
        }
    }
}
