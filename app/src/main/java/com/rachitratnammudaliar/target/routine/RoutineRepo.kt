package com.rachitratnammudaliar.target.routine

import android.content.Context
import com.rachitratnammudaliar.target.data.AppDatabase
import com.rachitratnammudaliar.target.data.DayActions
import com.rachitratnammudaliar.target.data.Entry
import com.rachitratnammudaliar.target.data.Habit
import com.rachitratnammudaliar.target.data.Prefs
import com.rachitratnammudaliar.target.data.kindValue
import com.rachitratnammudaliar.target.domain.ClassSlot
import com.rachitratnammudaliar.target.domain.DayInput
import com.rachitratnammudaliar.target.domain.Kind
import com.rachitratnammudaliar.target.domain.LogType
import com.rachitratnammudaliar.target.domain.Routine
import com.rachitratnammudaliar.target.domain.RoutineConfig
import com.rachitratnammudaliar.target.domain.RoutineNow
import com.rachitratnammudaliar.target.domain.Status
import com.rachitratnammudaliar.target.domain.Step
import com.rachitratnammudaliar.target.ui.TargetState
import java.time.LocalDate
import java.time.LocalTime

/** Today as the routine sees it, read from the database and settings. */
data class RoutineSnapshot(
    val input: DayInput,
    val config: RoutineConfig,
    val now: RoutineNow,
    /** Targets due today, by routine step. */
    val targets: Map<Step, List<Habit>>,
    val done: Int,
    val due: Int,
    val studyGoal: Int,
    val studyRunning: Boolean,
    /** Night check: targets and lessons still without an answer today. */
    val openCount: Int,
)

object RoutineRepo {
    /** Minutes now, counting after-midnight hours as late last night. */
    fun minutesNow(time: LocalTime = LocalTime.now()) = time.hour * 60 + time.minute

    /** The day the routine is about: before 04:00 it is still last night. */
    fun routineDay(now: LocalTime = LocalTime.now(), today: LocalDate = LocalDate.now()): LocalDate =
        if (minutesNow(now) < Routine.NIGHT_ENDS) today.minusDays(1) else today

    private fun amountMinutes(state: TargetState, t: Habit?, day: LocalDate): Int {
        t ?: return 0
        val s = state.dayState(t, day, day)
        return ((s.amount ?: 0.0) * (if (t.unit == "min") 1.0 else 60.0)).toInt()
    }

    suspend fun load(context: Context, time: LocalTime = LocalTime.now(), today: LocalDate = LocalDate.now()): RoutineSnapshot {
        val db = AppDatabase.get(context)
        val prefs = Prefs.get(context)
        val day = routineDay(time, today)
        val state = TargetState(db.dao().targets(), db.dao().logs(), prefs.rulesFrom)
        val due = state.dueOn(day, today)
        val byStep = due.mapNotNull { t -> Step.ofTarget(t.name)?.let { it to t } }.groupBy({ it.first }, { it.second })
        val (skippedOnly, skippedClassesOnly) = prefs.skipped(day)
        // "Later" from the widget: the step is out of the way until its time comes back.
        val nowMillis = System.currentTimeMillis()
        val snoozed = prefs.snoozed(day).filterValues { it > nowMillis }.keys
        val skippedSteps = skippedOnly + Step.entries.filter { it.name in snoozed }
        val skippedClasses = skippedClassesOnly + snoozed.mapNotNull { it.removePrefix("class:").takeIf { k -> k != it }?.toLongOrNull() }

        fun settled(t: Habit) = state.dayState(t, day, today).status != Status.PENDING
        val doneSteps = Step.entries.filter { s ->
            s in skippedSteps || byStep[s]?.let { list -> list.isNotEmpty() && list.all { settled(it) } } ?: false
        }.toSet() + Step.entries.filter { s -> s != Step.CLASS && s != Step.STUDY && s != Step.WORK && byStep[s].isNullOrEmpty() }

        val marks = db.academic().lessonMarks().filter { it.epochDay == day.toEpochDay() }.map { it.lessonId }.toSet()
        val modes = prefs.modes.value
        val classes = if (modes.onVacation(day)) emptyList() else db.academic().lessons()
            .filter { !it.archived && it.weekday == day.dayOfWeek.value }
            .map { ClassSlot(it.id, it.title, it.place, it.startMinutes, it.endMinutes, it.id in marks || it.id in skippedClasses) }

        val running = prefs.studyTimerStart
        val runningMin = if (running > 0) ((System.currentTimeMillis() - running) / 60_000L).toInt().coerceAtLeast(0) else 0
        val study = byStep[Step.STUDY]?.firstOrNull()
        val work = byStep[Step.WORK]?.firstOrNull()
        val nowMin = minutesNow(time).let { if (day != today) it + 24 * 60 else it }
        val input = DayInput(
            day = day,
            now = nowMin.coerceAtMost(28 * 60),
            classes = classes,
            done = doneSteps,
            studyMinutes = amountMinutes(state, study, day) + runningMin,
            workMinutes = amountMinutes(state, work, day),
            vacation = modes.onVacation(day),
            exam = modes.examMode,
        )
        val config = prefs.routine.value
        val now = Routine.now(input.copy(now = minutesNow(time)), config)
        val score = state.dayScore(day, today)
        val open = due.count { Step.ofTarget(it.name) != Step.SLEEP && !settled(it) } + classes.count { !it.answered }
        return RoutineSnapshot(input, config, now, byStep, score.done, score.due, Routine.studyGoal(input, config), running > 0, open)
    }

    /** Done from the widget. Wake-up saves the time now; a class counts as attended; study starts or stops the timer. */
    suspend fun done(context: Context, step: Step, classId: Long?) {
        val db = AppDatabase.get(context)
        val day = routineDay()
        val snap = load(context)
        when (step) {
            Step.CLASS -> classId?.let { DayActions.answerLesson(db, it, day, true) }
            Step.STUDY -> toggleStudy(context)
            Step.WAKE, Step.SLEEP -> snap.targets[step].orEmpty().forEach { t ->
                if (t.kindValue() == Kind.BY_TIME) DayActions.logTime(db, t, LocalDate.now(), minutesNow()) else DayActions.mark(db, t.id, day, Status.DONE)
            }
            else -> snap.targets[step].orEmpty().forEach { DayActions.mark(db, it.id, day, Status.DONE) }
        }
    }

    /** Skipped from the widget: the routine moves on, and the night check asks about it. */
    fun skip(context: Context, step: Step, classId: Long?) {
        Prefs.get(context).skip(routineDay(), step, classId)
    }

    /** "Later": the step leaves the widget for an hour, then comes back. */
    fun later(context: Context, step: Step, classId: Long?, minutes: Int = 60) {
        val key = if (classId != null) "class:$classId" else step.name
        Prefs.get(context).snooze(routineDay(), key, System.currentTimeMillis() + minutes * 60_000L)
    }

    /** "Rest day" or "Not needed today": the step's targets are skipped, so they don't count against the day. */
    suspend fun restDay(context: Context, step: Step, classId: Long?) {
        val db = AppDatabase.get(context)
        val day = routineDay()
        if (classId != null) {
            DayActions.skipLesson(db, classId, day)
            return
        }
        load(context).targets[step].orEmpty().forEach { DayActions.mark(db, it.id, day, Status.SKIPPED) }
        if (load(context).targets[step].isNullOrEmpty()) skip(context, step, null)
    }

    /** The widget's study timer: start, or stop and add the time to today's self-study target. */
    suspend fun toggleStudy(context: Context) {
        val prefs = Prefs.get(context)
        val started = prefs.studyTimerStart
        if (started == 0L) {
            prefs.studyTimerStart = System.currentTimeMillis()
            return
        }
        prefs.studyTimerStart = 0L
        val minutes = ((System.currentTimeMillis() - started) / 60_000L).toInt()
        if (minutes < 1) return
        val db = AppDatabase.get(context)
        val day = routineDay()
        val target = load(context).targets[Step.STUDY]?.firstOrNull() ?: return
        val value = if (target.unit == "min") minutes.toDouble() else Math.round(minutes / 60.0 * 100) / 100.0
        db.dao().insert(Entry(targetId = target.id, epochDay = day.toEpochDay(), type = LogType.AMOUNT.name, value = value))
    }
}
