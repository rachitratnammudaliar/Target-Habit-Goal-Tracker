package com.rachitratnammudaliar.target.routine

import android.content.Context
import androidx.room.withTransaction
import com.rachitratnammudaliar.target.data.AppDatabase
import com.rachitratnammudaliar.target.data.DayActions
import com.rachitratnammudaliar.target.data.Entry
import com.rachitratnammudaliar.target.data.Habit
import com.rachitratnammudaliar.target.data.Prefs
import com.rachitratnammudaliar.target.domain.Area
import com.rachitratnammudaliar.target.domain.DayKind
import com.rachitratnammudaliar.target.domain.DayPlan
import com.rachitratnammudaliar.target.domain.Days
import com.rachitratnammudaliar.target.domain.Kind
import com.rachitratnammudaliar.target.domain.LogType
import com.rachitratnammudaliar.target.domain.SkipNote
import com.rachitratnammudaliar.target.domain.SkipReason
import com.rachitratnammudaliar.target.domain.Status
import com.rachitratnammudaliar.target.domain.Step
import com.rachitratnammudaliar.target.domain.TargetMeta
import com.rachitratnammudaliar.target.notify.Usage
import com.rachitratnammudaliar.target.ui.TargetState
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate

/**
 * Target 3.5: puts the day's plan into the targets. A rest day or a focus day skips what doesn't count (so it never
 * hurts a streak, and ticking it still counts as a bonus); exam focus brings in the 8-hour study target; Mondly time
 * is added to Lithuanian. Safe to call often: it only writes when something changed.
 */
object DayPlanner {
    private val lock = Mutex()

    /** One-time setup for 3.5: the family call at 20 minutes, the Lithuanian target, this term's rest days, exam focus and exams. */
    suspend fun setup(context: Context) {
        val prefs = Prefs.get(context)
        if (prefs.setup35) return
        // Only once Target 3.0's areas are set up (they hold the family call), so the setup never races "Add my targets".
        if (prefs.metas.value.isEmpty()) return
        val db = AppDatabase.get(context)
        val dao = db.dao()
        val metas = prefs.metas.value.toMutableMap()
        db.withTransaction {
            val all = dao.targets()
            all.filter { !it.archived && Step.ofTarget(it.name) == Step.FAMILY && it.kind == Kind.AMOUNT.name && it.unit == "min" }.forEach { t ->
                dao.update(t.copy(name = DayPlan.FAMILY_TARGET, goalValue = DayPlan.FAMILY_MINUTES.toDouble(), minValue = 0.0))
            }
            if (all.none { !it.archived && Step.ofTarget(it.name) == Step.LITHUANIAN }) {
                val id = dao.insert(
                    Habit(
                        name = DayPlan.LITHUANIAN_TARGET, emoji = "🇱🇹", kind = Kind.AMOUNT.name, goalValue = DayPlan.LITHUANIAN_MINUTES.toDouble(),
                        unit = "min", days = Days.ALL, step = 10.0, startDay = LocalDate.now().toEpochDay(), sortOrder = dao.maxSort() + 1,
                    ),
                )
                if (metas.isNotEmpty()) metas[id] = TargetMeta(Area.STUDY, "Lithuanian")
            }
        }
        prefs.setMetas(metas)
        if (LocalDate.now().isAfter(DayPlan.TERM_EXAM_TO)) {
            prefs.setup35 = true
            return
        }
        val plans = prefs.plans.value
        prefs.setPlans(
            plans.copy(
                restDays = plans.restDays + DayPlan.TERM_REST,
                examFrom = plans.examFrom ?: DayPlan.TERM_EXAM_FROM,
                examTo = plans.examTo ?: DayPlan.TERM_EXAM_TO,
            ),
        )
        val modes = prefs.modes.value
        val missing = DayPlan.TERM_EXAMS.filter { e -> modes.exams.none { it.day == e.day } }
        if (missing.isNotEmpty()) prefs.setModes(modes.copy(exams = (modes.exams + missing).sortedBy { it.day }))
        val routine = prefs.routine.value
        if (routine.studyExam < DayPlan.EXAM_STUDY) prefs.setRoutine(routine.copy(studyExam = DayPlan.EXAM_STUDY))
        prefs.setup35 = true
    }

    /** Puts today's plan into the targets. [day] is the routine's day (before 04:00 it is still last night). */
    suspend fun apply(context: Context, day: LocalDate = RoutineRepo.routineDay()) = lock.withLock {
        runCatching { setup(context) }
        val prefs = Prefs.get(context)
        val db = AppDatabase.get(context)
        val dao = db.dao()
        val plans = prefs.plans.value

        // Exam focus switches exam mode on when it starts and off after it ends, once each, so a hand switch still wins.
        val window = when {
            plans.inExam(day) -> "on:${plans.examFrom}"
            plans.examTo != null && day.isAfter(plans.examTo) -> "off:${plans.examTo}"
            else -> ""
        }
        if (window.isNotEmpty() && prefs.examWindowState != window) {
            prefs.setModes(prefs.modes.value.copy(examMode = window.startsWith("on")))
            prefs.examWindowState = window
        }

        // The exam study target lives for the exam focus window only.
        val exam = dao.targets().firstOrNull { it.name == DayPlan.EXAM_TARGET }
        if (plans.inExam(day) && (exam == null || exam.archived)) {
            if (exam == null) {
                val from = plans.examFrom ?: day
                val id = dao.insert(
                    Habit(
                        name = DayPlan.EXAM_TARGET, emoji = "📚", kind = Kind.AMOUNT.name, goalValue = DayPlan.EXAM_STUDY / 60.0,
                        unit = "h", days = Days.ALL, step = 0.5, startDay = minOf(from, day).toEpochDay(), sortOrder = dao.maxSort() + 1,
                    ),
                )
                val metas = prefs.metas.value
                if (metas.isNotEmpty()) prefs.setMetas(metas + (id to TargetMeta(Area.STUDY, "Self-study")))
            } else dao.update(exam.copy(archived = false))
        } else if (!plans.inExam(day) && plans.examTo != null && day.isAfter(plans.examTo) && exam != null && !exam.archived) {
            dao.update(exam.copy(archived = true))
        }

        // Rest and focus: skip what doesn't count today, and take back what an earlier plan for today skipped.
        val kind = DayPlan.kind(plans, day)
        val key = "$kind:${DayPlan.RULES_VERSION}:${if (kind == DayKind.FOCUS) plans.focusIds.sorted().joinToString("+") else ""}"
        val (oldKey, oldIds) = prefs.planSkips(day)
        if (oldKey != key) {
            val today = LocalDate.now()
            val state = TargetState(dao.targets(), dao.logs(), prefs.rulesFrom)
            val due = state.dueOn(day, today)
            fun status(t: Habit) = state.dayState(t, day, today).status
            // What an earlier plan for today skipped and is still untouched.
            val ours = due.filter { it.id in oldIds && status(it) == Status.SKIPPED }.map { it.id }.toSet()
            val put = due.filter { t ->
                DayPlan.setAside(kind, t.id, t.name, plans.focusIds) && (status(t) == Status.PENDING || t.id in ours)
            }.map { it.id }.toSet()
            (ours - put).forEach { DayActions.mark(db, it, day, Status.PENDING) }
            (put - ours).forEach { DayActions.mark(db, it, day, Status.SKIPPED) }
            prefs.setPlanSkips(day, key, put)
        }

        addMondly(context, day)
    }

    /** Mondly time since midnight goes into the Lithuanian target; only the new minutes are added. Today only. */
    private suspend fun addMondly(context: Context, day: LocalDate) {
        if (day != LocalDate.now()) return
        val usage = Usage.foregroundToday(context) { it == DayPlan.MONDLY || it.contains("mondly", ignoreCase = true) } ?: return
        val prefs = Prefs.get(context)
        val add = DayPlan.mondlyToAdd(DayPlan.mondlyMinutes(usage), prefs.mondlyAdded(day))
        if (add <= 0) return
        val dao = AppDatabase.get(context).dao()
        val target = dao.targets().firstOrNull { !it.archived && Step.ofTarget(it.name) == Step.LITHUANIAN } ?: return
        val value = if (target.unit == "min") add.toDouble() else Math.round(add / 60.0 * 100) / 100.0
        dao.insert(Entry(targetId = target.id, epochDay = day.toEpochDay(), type = LogType.AMOUNT.name, value = value))
        prefs.setMondlyAdded(day, prefs.mondlyAdded(day) + add)
    }

    // --- Changing the plan ---

    suspend fun setRest(context: Context, day: LocalDate, on: Boolean) {
        val prefs = Prefs.get(context)
        val p = prefs.plans.value
        prefs.setPlans(p.copy(restDays = if (on) p.restDays + day.toEpochDay() else p.restDays - day.toEpochDay()))
        apply(context, day)
    }

    suspend fun setFocus(context: Context, day: LocalDate, ids: Set<Long>) {
        val prefs = Prefs.get(context)
        val p = prefs.plans.value
        prefs.setPlans(if (ids.isEmpty()) p.copy(focusDay = null, focusIds = emptySet()) else p.copy(focusDay = day.toEpochDay(), focusIds = ids.take(DayPlan.FOCUS_MAX).toSet()))
        apply(context, day)
    }

    fun note(context: Context, what: String, reason: SkipReason, day: LocalDate = RoutineRepo.routineDay()) {
        Prefs.get(context).logSkip(SkipNote(day, what, reason))
    }
}
