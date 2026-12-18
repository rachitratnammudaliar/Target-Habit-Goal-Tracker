package com.rachitratnammudaliar.target.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.withTransaction
import com.rachitratnammudaliar.target.backup.Backup
import com.rachitratnammudaliar.target.backup.BackupStore
import com.rachitratnammudaliar.target.data.AppDatabase
import com.rachitratnammudaliar.target.data.Entry
import com.rachitratnammudaliar.target.data.Habit
import com.rachitratnammudaliar.target.data.goal
import com.rachitratnammudaliar.target.data.kindValue
import com.rachitratnammudaliar.target.data.healthValue
import com.rachitratnammudaliar.target.data.toLog
import com.rachitratnammudaliar.target.data.toItem
import com.rachitratnammudaliar.target.domain.Amounts
import com.rachitratnammudaliar.target.domain.DayRules
import com.rachitratnammudaliar.target.domain.DayState
import com.rachitratnammudaliar.target.domain.Goal
import com.rachitratnammudaliar.target.domain.Status
import com.rachitratnammudaliar.target.data.Prefs
import com.rachitratnammudaliar.target.domain.Exam
import com.rachitratnammudaliar.target.domain.Goals
import com.rachitratnammudaliar.target.domain.Modes
import com.rachitratnammudaliar.target.domain.HealthSource
import com.rachitratnammudaliar.target.domain.Kind
import com.rachitratnammudaliar.target.domain.Log
import com.rachitratnammudaliar.target.domain.LogType
import com.rachitratnammudaliar.target.health.Health
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.LocalTime

/** Everything the screens show, kept together so every number agrees. */
data class TargetState(val targets: List<Habit>, val entries: List<Entry>, val rulesFrom: LocalDate = LocalDate.MIN) {
    val active: List<Habit> = targets.filter { !it.archived }
    private val byTarget: Map<Long, List<Entry>> = entries.groupBy { it.targetId }
    private val logsByTarget: Map<Long, Map<LocalDate, List<Log>>> =
        byTarget.mapValues { (_, l) -> l.map { it.toLog() }.groupBy { it.date } }

    fun target(id: Long): Habit? = targets.firstOrNull { it.id == id }
    fun entries(id: Long): List<Entry> = byTarget[id].orEmpty()
    fun logsByDay(id: Long): Map<LocalDate, List<Log>> = logsByTarget[id].orEmpty()
    fun logs(id: Long, day: LocalDate): List<Log> = logsByDay(id)[day].orEmpty()
    fun entries(id: Long, day: LocalDate): List<Entry> = entries(id).filter { it.epochDay == day.toEpochDay() }

    /** Active targets with their logs, for day scores. */
    val goals: List<Pair<Goal, Map<LocalDate, List<Log>>>> get() = active.map { it.goal() to logsByDay(it.id) }
    val usesHealth: Boolean get() = active.any { it.healthValue() != HealthSource.NONE }

    /** 2.0 day rules: see [DayRules]. */
    fun dayState(t: Habit, day: LocalDate, today: LocalDate): DayState = DayRules.state(t.goal(), logs(t.id, day), day, today, rulesFrom)
    fun dayScore(day: LocalDate, today: LocalDate): DayRules.DayScore = DayRules.dayScore(goals, day, today, rulesFrom)
    fun streak(t: Habit, today: LocalDate): Int = DayRules.currentStreak(t.goal(), logsByDay(t.id), today, rulesFrom)
    /** Targets due on [day] (scheduled, from their start), in their order. */
    fun dueOn(day: LocalDate, today: LocalDate): List<Habit> = active.filter { dayState(it, day, today).status != Status.OFF }
    /**
     * A rest day: something is due and every target due that day is skipped. Setting one skips them all,
     * and skipping them all by hand counts too.
     */
    fun isRestDay(day: LocalDate, today: LocalDate): Boolean {
        if (day.isAfter(today)) return false
        val due = dueOn(day, today)
        return due.isNotEmpty() && due.all { dayState(it, day, today).status == Status.SKIPPED }
    }
    /** Past days still to mark, newest first. */
    fun toMark(today: LocalDate): List<Pair<Habit, LocalDate>> =
        DayRules.toMark(active.map { Triple(it, it.goal(), logsByDay(it.id)) }, today, rulesFrom)
}

sealed interface TapResult {
    data class Done(val undo: () -> Unit) : TapResult
    data class Undone(val undo: () -> Unit) : TapResult
    /** The amount itself reaches the goal (Samsung Health or entered), so it stays Done. */
    data class StillDone(val amount: Double?) : TapResult
}

/** Courses, timetable, study time and goals, kept together like [TargetState]. */
data class AcademicState(
    val courses: List<com.rachitratnammudaliar.target.data.Course>,
    val assessments: List<com.rachitratnammudaliar.target.data.Assessment>,
    val lessons: List<com.rachitratnammudaliar.target.data.Lesson>,
    val marks: List<com.rachitratnammudaliar.target.data.LessonMark>,
    val study: List<com.rachitratnammudaliar.target.data.StudySession>,
    val goals: List<com.rachitratnammudaliar.target.data.GoalEntity>,
    val picks: List<com.rachitratnammudaliar.target.data.StudyPick> = emptyList(),
) {
    val activeCourses = courses.filter { !it.archived }
    fun course(id: Long?) = courses.firstOrNull { it.id == id }
    fun table(courseId: Long) = assessments.filter { it.courseId == courseId }.sortedWith(compareBy({ it.sortOrder }, { it.id }))
    fun summary(c: com.rachitratnammudaliar.target.data.Course) =
        com.rachitratnammudaliar.target.domain.Grades.summary(table(c.id).map { it.toItem() }, c.target, c.floor)
    fun mark(lessonId: Long, day: LocalDate): String? = marks.firstOrNull { it.lessonId == lessonId && it.epochDay == day.toEpochDay() }?.status
    fun lessonsOn(day: LocalDate) = lessons.filter { !it.archived && it.weekday == day.dayOfWeek.value }.sortedBy { it.startMinutes }
    /** Everything to study on [day]: several subjects, and several topics under a subject. */
    fun picks(day: LocalDate) = picks.filter { it.epochDay == day.toEpochDay() }.sortedBy { it.id }
    /** Minutes of [courseId] studied on [day], counting a running timer up to [nowMillis]. */
    fun studiedMinutes(courseId: Long, day: LocalDate, nowMillis: Long): Int =
        study.filter { it.courseId == courseId && it.epochDay == day.toEpochDay() }
            .sumOf { ((it.endMillis ?: nowMillis) - it.startMillis).coerceAtLeast(0L) / 60_000L }.toInt()
    val running: com.rachitratnammudaliar.target.data.StudySession? get() = study.firstOrNull { it.endMillis == null }

    companion object {
        val EMPTY = AcademicState(emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), emptyList())
    }
}

class TargetViewModel(app: Application) : AndroidViewModel(app) {
    private val db = AppDatabase.get(app)
    private val dao = db.dao()
    val health = Health(app)

    val prefs = Prefs.get(app)

    private val ac = db.academic()

    val academic: StateFlow<AcademicState> = combine(
        combine(ac.observeCourses(), ac.observeAssessments(), ac.observeLessons()) { c, a, l -> Triple(c, a, l) },
        combine(ac.observeLessonMarks(), ac.observeStudy(), ac.observeGoals()) { m, st, g -> Triple(m, st, g) },
        ac.observePicks(),
    ) { x, y, p -> AcademicState(x.first, x.second, x.third, y.first, y.second, y.third, p) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AcademicState.EMPTY)

    private fun replan() = com.rachitratnammudaliar.target.notify.Alarms.rescheduleAsync(getApplication())

    /* ---------- Target 3.5: rest days, focus, exam focus ---------- */

    val plans: StateFlow<com.rachitratnammudaliar.target.domain.DayPlans> = prefs.plans
    private val _skipLog = kotlinx.coroutines.flow.MutableStateFlow(prefs.skipLog)
    val skipLog: StateFlow<List<com.rachitratnammudaliar.target.domain.SkipNote>> = _skipLog

    private fun afterPlan() {
        _skipLog.value = prefs.skipLog
        replan()
        com.rachitratnammudaliar.target.widget.TargetWidget.refresh(getApplication())
    }

    /** Puts today's plan into the targets (rest, focus, exam focus, Mondly). Runs when the app opens. */
    fun applyPlans() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { runCatching { com.rachitratnammudaliar.target.routine.DayPlanner.apply(getApplication()) } }
            afterPlan()
        }
    }

    fun setRestToday(on: Boolean) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { com.rachitratnammudaliar.target.routine.DayPlanner.setRest(getApplication(), com.rachitratnammudaliar.target.routine.RoutineRepo.routineDay(), on) }
            afterPlan()
        }
    }

    fun setFocusToday(ids: Set<Long>) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { com.rachitratnammudaliar.target.routine.DayPlanner.setFocus(getApplication(), com.rachitratnammudaliar.target.routine.RoutineRepo.routineDay(), ids) }
            afterPlan()
        }
    }

    /** Exam focus dates; null clears it. */
    fun setExamWindow(from: LocalDate?, to: LocalDate?) {
        prefs.setPlans(prefs.plans.value.copy(examFrom = from, examTo = to))
        prefs.examWindowState = ""
        if (from == null) prefs.setModes(prefs.modes.value.copy(examMode = false))
        applyPlans()
    }

    /* ---------- Timetable ---------- */

    fun saveLesson(l: com.rachitratnammudaliar.target.data.Lesson) {
        viewModelScope.launch { if (l.id == 0L) ac.insert(l) else ac.update(l); replan() }
    }
    fun deleteLesson(id: Long) { viewModelScope.launch { ac.deleteLesson(id); replan() } }
    /** "Are you at the lesson?" Yes, No, or null to clear the answer. */
    /** Skips a lesson on purpose: it is not attended and not missed, and counts nowhere. */
    fun skipLesson(lessonId: Long, day: LocalDate) {
        viewModelScope.launch { com.rachitratnammudaliar.target.data.DayActions.skipLesson(db, lessonId, day) }
    }

    fun answerLesson(lessonId: Long, day: LocalDate, attended: Boolean?) {
        viewModelScope.launch { com.rachitratnammudaliar.target.data.DayActions.answerLesson(db, lessonId, day, attended) }
    }

    /* ---------- Courses ---------- */

    fun saveCourse(c: com.rachitratnammudaliar.target.data.Course, onSaved: (Long) -> Unit = {}) {
        viewModelScope.launch {
            val id = if (c.id == 0L) ac.insert(c.copy(sortOrder = (ac.courses().maxOfOrNull { it.sortOrder } ?: 0) + 1)) else { ac.update(c); c.id }
            onSaved(id)
        }
    }
    fun deleteCourse(id: Long) { viewModelScope.launch { ac.deleteCourse(id); replan() } }
    /** A pasted Moodle table, confirmed: the course and its rows in one go. */
    fun importCourse(c: com.rachitratnammudaliar.target.data.Course, rows: List<com.rachitratnammudaliar.target.domain.PasteImport.Row>, onSaved: (Long) -> Unit = {}) {
        viewModelScope.launch {
            val id = ac.insertCourse(
                c.copy(sortOrder = (ac.courses().maxOfOrNull { it.sortOrder } ?: 0) + 1),
                rows.map { com.rachitratnammudaliar.target.data.Assessment(courseId = 0, name = it.name, details = it.details, weight = it.weight, isExam = it.isExam) },
            )
            onSaved(id)
        }
    }
    /** Adds pasted rows to an existing course, after its current rows. */
    fun addRows(courseId: Long, rows: List<com.rachitratnammudaliar.target.domain.PasteImport.Row>) {
        viewModelScope.launch {
            val start = (ac.assessments(courseId).maxOfOrNull { it.sortOrder } ?: -1) + 1
            ac.insertAssessments(rows.mapIndexed { i, r -> com.rachitratnammudaliar.target.data.Assessment(courseId = courseId, name = r.name, details = r.details, weight = r.weight, isExam = r.isExam, sortOrder = start + i) })
        }
    }
    fun saveAssessment(a: com.rachitratnammudaliar.target.data.Assessment) {
        viewModelScope.launch {
            if (a.id == 0L) ac.insert(a.copy(sortOrder = (ac.assessments(a.courseId).maxOfOrNull { it.sortOrder } ?: -1) + 1)) else ac.update(a)
            replan()
        }
    }
    fun deleteAssessment(id: Long) { viewModelScope.launch { ac.deleteAssessment(id); replan() } }
    /** New weights for a course's rows (basis points, same order), e.g. after "scale to 100%". */
    fun setWeights(rows: List<com.rachitratnammudaliar.target.data.Assessment>) { viewModelScope.launch { ac.updateAssessments(rows) } }

    /* ---------- Study timer ---------- */

    /** Starts the timer for [courseId]; a timer already running for another course is stopped first. */
    fun startStudy(courseId: Long) {
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            ac.runningSession()?.let { ac.update(it.copy(endMillis = now)) }
            ac.insert(com.rachitratnammudaliar.target.data.StudySession(courseId = courseId, startMillis = now, epochDay = LocalDate.now().toEpochDay()))
            com.rachitratnammudaliar.target.notify.StudyAlert.schedule(getApplication(), prefs.studyAlertMinutes)
            com.rachitratnammudaliar.target.notify.StudyNotice.refresh(getApplication())
        }
    }
    fun stopStudy() {
        viewModelScope.launch {
            ac.runningSession()?.let { ac.update(it.copy(endMillis = System.currentTimeMillis())) }
            com.rachitratnammudaliar.target.notify.StudyAlert.cancel(getApplication())
            com.rachitratnammudaliar.target.notify.StudyNotice.refresh(getApplication())
        }
    }
    /** Time studied added by hand, for a session the timer didn't catch. */
    fun addStudy(courseId: Long, day: LocalDate, minutes: Int) {
        if (minutes <= 0) return
        viewModelScope.launch {
            val start = day.atTime(12, 0).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
            ac.insert(com.rachitratnammudaliar.target.data.StudySession(courseId = courseId, startMillis = start, endMillis = start + minutes * 60_000L, epochDay = day.toEpochDay()))
        }
    }
    fun deleteSession(id: Long) { viewModelScope.launch { ac.deleteSession(id) } }

    /* ---------- Study pick: one subject and topic a day ---------- */

    /** Adds a topic under a subject for [day]. The same topic twice on one day is added once. */
    fun addPick(day: LocalDate, courseId: Long, topic: String) {
        val clean = topic.trim().take(com.rachitratnammudaliar.target.backup.Backup.MAX_TOPIC)
        if (clean.isEmpty()) return
        viewModelScope.launch {
            val same = ac.picks().any { it.epochDay == day.toEpochDay() && it.courseId == courseId && it.topic.equals(clean, ignoreCase = true) }
            if (!same) ac.putPick(com.rachitratnammudaliar.target.data.StudyPick(epochDay = day.toEpochDay(), courseId = courseId, topic = clean))
        }
    }
    /** Ticks a topic done, or takes the tick back. Ticking stops the timer if it is running for this subject. */
    fun tickPick(id: Long) {
        viewModelScope.launch {
            val p = ac.pickById(id) ?: return@launch
            if (p.doneAt == null) {
                val running = ac.runningSession()
                if (running != null && running.courseId == p.courseId) {
                    ac.update(running.copy(endMillis = System.currentTimeMillis()))
                    com.rachitratnammudaliar.target.notify.StudyAlert.cancel(getApplication())
                    com.rachitratnammudaliar.target.notify.StudyNotice.refresh(getApplication())
                }
                ac.putPick(p.copy(doneAt = System.currentTimeMillis()))
            } else ac.putPick(p.copy(doneAt = null))
        }
    }
    fun removePick(id: Long) { viewModelScope.launch { ac.deletePick(id) } }

    /** Study timer: remind me after this many minutes (0 = no reminder). */
    fun setStudyAlert(minutes: Int) { prefs.studyAlertMinutes = minutes; _studyAlert.value = minutes }
    private val _studyAlert = MutableStateFlow(prefs.studyAlertMinutes)
    val studyAlert: StateFlow<Int> = _studyAlert.asStateFlow()

    /* ---------- Exam prep, vacation and push mode ---------- */

    val modes: StateFlow<Modes> = prefs.modes

    // --- Target 3.0: areas and groups ---
    val metas: StateFlow<Map<Long, com.rachitratnammudaliar.target.domain.TargetMeta>> = prefs.metas

    /** Adds the agreed starting targets, each with its area and group, once. Nothing is added if they exist already. */
    /** 3.1.2: Prayer becomes Morning prayer, and a Night prayer is added. Safe to run again; keeps the history. */
    fun splitPrayer() {
        viewModelScope.launch {
            val metas = prefs.metas.value
            if (metas.isEmpty()) return@launch
            val all = dao.targets()
            if (all.any { it.name == "Night prayer" || it.name == "Morning prayer" }) return@launch
            val prayer = all.firstOrNull { it.name == "Prayer" && metas[it.id]?.area == com.rachitratnammudaliar.target.domain.Area.FAITH } ?: return@launch
            val map = metas.toMutableMap()
            db.withTransaction {
                dao.update(prayer.copy(name = "Morning prayer"))
                val id = dao.insert(prayer.copy(id = 0, name = "Night prayer", sortOrder = dao.maxSort() + 1, startDay = LocalDate.now().toEpochDay()))
                map[id] = metas.getValue(prayer.id)
            }
            prefs.setMetas(map)
            replan()
        }
    }

    fun seedDefaults(onDone: () -> Unit = {}) {
        viewModelScope.launch {
            if (prefs.metas.value.isNotEmpty()) return@launch
            val today = LocalDate.now().toEpochDay()
            val base = dao.maxSort()
            val map = mutableMapOf<Long, com.rachitratnammudaliar.target.domain.TargetMeta>()
            db.withTransaction {
                com.rachitratnammudaliar.target.domain.DefaultTargets.all.forEachIndexed { i, s ->
                    val id = dao.insert(
                        Habit(
                            name = s.name, emoji = s.emoji, kind = s.kind.name, goalValue = s.goalValue, minValue = s.minValue,
                            timeMinutes = s.timeMinutes, unit = s.unit, days = s.days, health = s.health.name, step = s.step,
                            startDay = today, sortOrder = base + 1 + i, timed = s.kind == Kind.BY_TIME,
                        ),
                    )
                    map[id] = com.rachitratnammudaliar.target.domain.TargetMeta(s.area, s.group)
                }
            }
            prefs.setMetas(map)
            replan()
            onDone()
        }
    }

    // --- Target 3.0: Hold the line ---
    val slips: StateFlow<List<com.rachitratnammudaliar.target.domain.Slip>> = prefs.slips
    val examFreezesWork: StateFlow<Boolean> = prefs.examFreezesWork
    fun setExamFreezesWork(on: Boolean) = prefs.setExamFreezesWork(on)
    val holdStart: LocalDate get() = prefs.holdStart

    /** Log a slip for [day]; one per kind and day, a new one replaces the old. Returns the removed copy through [onLogged] for undo. */
    fun logSlip(slip: com.rachitratnammudaliar.target.domain.Slip, onLogged: (undo: () -> Unit) -> Unit = {}) {
        val before = prefs.slips.value
        val after = before.filterNot { it.kind == slip.kind && it.day == slip.day } + slip
        prefs.setSlips(after)
        onLogged { prefs.setSlips(before) }
    }

    fun removeSlip(slip: com.rachitratnammudaliar.target.domain.Slip) {
        prefs.setSlips(prefs.slips.value.filterNot { it == slip })
    }

    private fun setModes(m: Modes) { prefs.setModes(m); replan() }

    fun setExamMode(on: Boolean) = setModes(prefs.modes.value.copy(examMode = on))

    fun addExam(name: String, day: LocalDate) {
        val clean = name.trim().take(60)
        if (clean.isEmpty()) return
        val m = prefs.modes.value
        setModes(m.copy(exams = (m.exams.filterNot { it.name.equals(clean, ignoreCase = true) && it.day == day } + Exam(clean, day)).sortedBy { it.day }, examMode = true))
    }

    fun removeExam(exam: Exam) = setModes(prefs.modes.value.let { m -> m.copy(exams = m.exams - exam) })

    /**
     * Starts a vacation from [from] to [to]: lessons stop, and every target not in [keep] is paused for those days
     * (a target with its own pause is left alone). Kitchtally is a separate app and is not touched.
     */
    fun startVacation(from: LocalDate, to: LocalDate, keep: Set<Long>) {
        val end = maxOf(from, to)
        setModes(prefs.modes.value.copy(vacationFrom = from, vacationTo = end))
        viewModelScope.launch {
            val paused = mutableListOf<Long>()
            dao.targets().filter { !it.archived && it.id !in keep && (it.pauseEnd == 0L || it.pauseEnd < from.toEpochDay()) }.forEach { t ->
                dao.update(t.copy(pauseStart = from.toEpochDay(), pauseEnd = end.toEpochDay()))
                paused += t.id
            }
            prefs.vacationPaused = paused.joinToString(",")
            replan()
        }
    }

    /** Ends the vacation today: lessons are back, and the targets it paused count again from today. */
    fun endVacation(today: LocalDate) {
        val m = prefs.modes.value
        val from = m.vacationFrom
        val to = m.vacationTo
        val ids = prefs.vacationPaused.split(',').mapNotNull { it.toLongOrNull() }.toSet()
        prefs.vacationPaused = ""
        setModes(m.copy(vacationFrom = null, vacationTo = null))
        if (from == null || to == null) return
        viewModelScope.launch {
            ids.forEach { id ->
                val t = dao.target(id) ?: return@forEach
                if (t.pauseStart == from.toEpochDay() && t.pauseEnd == to.toEpochDay()) {
                    dao.update(if (t.pauseStart >= today.toEpochDay()) t.copy(pauseStart = 0, pauseEnd = 0) else t.copy(pauseEnd = today.minusDays(1).toEpochDay()))
                }
            }
            replan()
        }
    }

    fun saveVacationPlan(plan: List<String>) = setModes(prefs.modes.value.copy(vacationPlan = plan.ifEmpty { com.rachitratnammudaliar.target.domain.Vacations.DEFAULT_PLAN }))

    /** Ticks a vacation plan block for [day], or takes the tick back. Older days' ticks are dropped. */
    fun tickVacation(index: Int, day: LocalDate) {
        val m = prefs.modes.value
        val now = m.doneOn(day)
        setModes(m.copy(vacationDoneDay = day, vacationDone = if (index in now) now - index else now + index))
    }

    fun setPushOn(on: Boolean) = setModes(prefs.modes.value.copy(pushOn = on))
    fun togglePushMust(id: Long) = setModes(prefs.modes.value.let { m -> m.copy(pushMust = if (id in m.pushMust) m.pushMust - id else m.pushMust + id) })
    fun setPushFrom(minutes: Int) = setModes(prefs.modes.value.copy(pushFromMinutes = minutes % (24 * 60)))
    fun setPushEvery(minutes: Int) = setModes(prefs.modes.value.copy(pushEveryMinutes = minutes))

    /** Long-term goals the person turned the daily question off for. */
    private val _checkinOff = MutableStateFlow(prefs.checkinOff.split(',').mapNotNull { it.toLongOrNull() }.toSet())
    val checkinOff: StateFlow<Set<Long>> = _checkinOff.asStateFlow()
    fun stopAsking(goalId: Long) {
        val next = _checkinOff.value + goalId
        prefs.checkinOff = next.joinToString(",")
        _checkinOff.value = next
    }

    /* ---------- Goals ---------- */

    fun saveGoal(g: com.rachitratnammudaliar.target.data.GoalEntity) {
        viewModelScope.launch { if (g.id == 0L) ac.insert(g.copy(sortOrder = (ac.goals().maxOfOrNull { it.sortOrder } ?: 0) + 1)) else ac.update(g) }
    }
    fun deleteGoal(id: Long) { viewModelScope.launch { ac.deleteGoal(id) } }

    val state: StateFlow<TargetState?> = combine(dao.observeTargets(), dao.observeLogs()) { t, l -> TargetState(t, l, prefs.rulesFrom) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** "Synced 10:42", an error, or "" before the first sync. */
    private val _syncNote = MutableStateFlow("")
    val syncNote: StateFlow<String> = _syncNote.asStateFlow()

    private val _healthConnected = MutableStateFlow(false)
    val healthConnected: StateFlow<Boolean> = _healthConnected.asStateFlow()

    fun saveTarget(target: Habit, onSaved: (Long) -> Unit = {}) {
        replanSoon()
        viewModelScope.launch {
            val id = if (target.id == 0L) dao.insert(target.copy(sortOrder = dao.maxSort() + 1)) else {
                dao.update(target)
                target.id
            }
            onSaved(id)
            if (target.healthValue() != HealthSource.NONE) syncHealth()
        }
    }

    fun deleteTarget(target: Habit) {
        replanSoon()
        viewModelScope.launch { dao.delete(target) }
    }

    fun setArchived(target: Habit, archived: Boolean) {
        viewModelScope.launch { dao.update(target.copy(archived = archived)) }
    }

    /** Moves a target up or down the Today list. */
    fun move(state: TargetState, target: Habit, by: Int) {
        val list = state.active.toMutableList()
        val i = list.indexOfFirst { it.id == target.id }
        val j = i + by
        if (i < 0 || j !in list.indices) return
        list.add(j, list.removeAt(i))
        viewModelScope.launch { db.withTransaction { list.forEachIndexed { index, t -> dao.update(t.copy(sortOrder = index)) } } }
    }

    /** Logs something and returns its id through [onLogged], for Undo. */
    private fun add(entry: Entry, onLogged: (Long) -> Unit) {
        viewModelScope.launch { onLogged(dao.insert(entry)) }
    }

    /** CHECK: done, or undone if it already was. [onDone] gets whether it's now done and an Undo action. */
    fun toggleDone(target: Habit, day: LocalDate, onDone: (done: Boolean, undo: () -> Unit) -> Unit = { _, _ -> }) {
        viewModelScope.launch {
            val existing = dao.entryOfType(target.id, day.toEpochDay(), LogType.DONE.name)
            if (existing != null) {
                dao.deleteOfType(target.id, day.toEpochDay(), LogType.DONE.name)
                onDone(false) { viewModelScope.launch { dao.insert(existing.copy(id = 0)) } }
            } else {
                val id = dao.insert(Entry(targetId = target.id, epochDay = day.toEpochDay(), type = LogType.DONE.name))
                onDone(true) { deleteEntry(id) }
            }
        }
    }

    /**
     * BY_TIME: done at [minutes] after midnight on [day], replacing an earlier time for that day. The
     * day's target time is saved with it, so changing the target later never rewrites this day.
     */
    fun logTime(target: Habit, pickedDay: LocalDate, pickedMinutes: Int, onLogged: (Long) -> Unit = {}) {
        viewModelScope.launch {
            // 02:00 on a "in bed by 23:45" target is after midnight: late, for the night it belongs to.
            val allLogs = dao.logs().filter { it.targetId == target.id }.map { it.toLog() }
            val goal = target.goal()
            val (day, minutes) = Goals.pickAdjust(goal, pickedDay, LocalDate.now(), pickedMinutes) { n -> Goals.targetTime(goal, allLogs.filter { it.date == n }, n) }
            val d = day.toEpochDay()
            if (dao.entryOfType(target.id, d, LogType.TARGET.name) == null) {
                val logs = dao.logs().filter { it.targetId == target.id && it.epochDay == d }.map { it.toLog() }
                dao.insert(Entry(targetId = target.id, epochDay = d, type = LogType.TARGET.name, value = Goals.targetTime(target.goal(), logs, day).toDouble()))
            }
            dao.deleteOfType(target.id, d, LogType.TIME.name)
            onLogged(dao.insert(Entry(targetId = target.id, epochDay = d, type = LogType.TIME.name, value = minutes.toDouble())))
        }
    }

    /** BY_TIME: a different target time just for [day] (a class moved the library to 11:00), or back to normal with null. */
    fun setDayTarget(target: Habit, day: LocalDate, minutes: Int?) {
        viewModelScope.launch {
            dao.deleteOfType(target.id, day.toEpochDay(), LogType.TARGET.name)
            if (minutes != null) dao.insert(Entry(targetId = target.id, epochDay = day.toEpochDay(), type = LogType.TARGET.name, value = minutes.toDouble()))
        }
    }

    /** A note for the day, or none if [text] is blank. */
    fun setNote(target: Habit, day: LocalDate, text: String) {
        viewModelScope.launch {
            dao.deleteOfType(target.id, day.toEpochDay(), LogType.NOTE.name)
            val clean = text.trim().take(300)
            if (clean.isNotEmpty()) dao.insert(Entry(targetId = target.id, epochDay = day.toEpochDay(), type = LogType.NOTE.name, note = clean))
        }
    }

    /** Pauses from [from] to [to], both included; those days count as skipped. */
    fun pause(target: Habit, from: LocalDate, to: LocalDate) {
        replanSoon()
        viewModelScope.launch { dao.update(target.copy(pauseStart = from.toEpochDay(), pauseEnd = maxOf(from, to).toEpochDay())) }
    }

    /** Ends a pause: from today on it counts again; days already paused stay skipped. */
    fun resume(target: Habit, today: LocalDate) {
        viewModelScope.launch {
            val t = dao.target(target.id) ?: return@launch
            dao.update(if (t.pauseStart >= today.toEpochDay()) t.copy(pauseStart = 0, pauseEnd = 0) else t.copy(pauseEnd = today.minusDays(1).toEpochDay()))
        }
    }

    private val _checkins = kotlinx.coroutines.flow.MutableStateFlow(com.rachitratnammudaliar.target.domain.Checkins.decode(prefs.goalCheckins))
    /** Daily yes/no answers for long-term goals. */
    val checkins: kotlinx.coroutines.flow.StateFlow<List<com.rachitratnammudaliar.target.domain.Checkin>> = _checkins

    fun answerCheckin(goalId: Long, day: LocalDate, did: Boolean, note: String) {
        val next = com.rachitratnammudaliar.target.domain.Checkins.answer(_checkins.value, com.rachitratnammudaliar.target.domain.Checkin(goalId, day.toEpochDay(), did, note.trim().take(120)))
        prefs.goalCheckins = com.rachitratnammudaliar.target.domain.Checkins.encode(next)
        _checkins.value = next
    }

    /** Fresh start: deletes what was achieved (logs, study time, lesson answers, study picks). Targets, goals, courses, grades and settings stay. */
    fun startFresh(onDone: () -> Unit = {}) {
        viewModelScope.launch {
            dao.deleteAllLogs()
            ac.deleteAllSessions()
            ac.deleteAllMarks()
            ac.deleteAllPicks()
            prefs.goalCheckins = ""
            _checkins.value = emptyList()
            prefs.askedFreshStart = true
            onDone()
        }
    }

    /** Deletes everything logged before [day], for all targets. Returns how many entries went. */
    fun clearHistoryBefore(day: LocalDate, onDone: (Int) -> Unit) {
        viewModelScope.launch { onDone(dao.deleteLogsBefore(day.toEpochDay())) }
    }

    /** Deletes one target's history, keeping the target. */
    fun clearHistory(target: Habit, onDone: (Int) -> Unit) {
        viewModelScope.launch { onDone(dao.deleteLogsFor(target.id)) }
    }

    /** AMOUNT: adds [amount] by hand. */
    fun addAmount(target: Habit, day: LocalDate, amount: Double, onLogged: (Long) -> Unit = {}) {
        if (amount <= 0) return
        add(Entry(targetId = target.id, epochDay = day.toEpochDay(), type = LogType.AMOUNT.name, value = amount), onLogged)
    }

    /** Skips a day (rest, ill, travelling) so it doesn't count, or un-skips it. */
    fun toggleSkip(target: Habit, day: LocalDate) {
        viewModelScope.launch {
            if (dao.entryOfType(target.id, day.toEpochDay(), LogType.SKIP.name) != null) {
                dao.deleteOfType(target.id, day.toEpochDay(), LogType.SKIP.name)
            } else {
                dao.insert(Entry(targetId = target.id, epochDay = day.toEpochDay(), type = LogType.SKIP.name))
            }
        }
    }

    /** Clears what was logged by hand that day (Samsung Health's total stays; it comes back on sync). */
    fun clearDay(target: Habit, day: LocalDate) {
        viewModelScope.launch {
            listOf(LogType.DONE, LogType.TIME, LogType.AMOUNT).forEach { dao.deleteOfType(target.id, day.toEpochDay(), it.name) }
        }
    }

    /** The hand marks: setting one replaces the others for that day. */
    private val marks = listOf(LogType.DONE, LogType.PARTLY, LogType.MISSED, LogType.SKIP)

    /**
     * Marks [day] by hand. [Status.PENDING] clears the mark (and a logged time), back to "to mark".
     * [value] goes with Partly done: how much, or null for no number.
     */
    fun mark(target: Habit, day: LocalDate, status: Status, value: Double? = null) {
        viewModelScope.launch { markNow(target, day, status, value) }
    }

    /**
     * Makes [day] a rest day: every target in [due] is skipped, which never breaks a streak.
     * [onDone] gets an undo that puts each target back as it was.
     */
    fun restDay(due: List<Habit>, day: LocalDate, onDone: (undo: () -> Unit) -> Unit) {
        viewModelScope.launch {
            val d = day.toEpochDay()
            val ids = due.map { it.id }.toSet()
            val kinds = marks + LogType.TIME
            val before = dao.logs().filter { it.targetId in ids && it.epochDay == d && LogType.fromName(it.type) in kinds }
            due.forEach { markNow(it, day, Status.SKIPPED) }
            val undo: () -> Unit = {
                viewModelScope.launch {
                    db.withTransaction {
                        ids.forEach { id -> kinds.forEach { dao.deleteOfType(id, d, it.name) } }
                        before.forEach { dao.insert(it.copy(id = 0)) }
                    }
                }
            }
            onDone(undo)
        }
    }

    /** Takes the rest day back: the targets due that day go to not done yet, and a planned rest day is unplanned. */
    fun endRestDay(due: List<Habit>, day: LocalDate) {
        val p = prefs.plans.value
        if (p.rest(day)) prefs.setPlans(p.copy(restDays = p.restDays - day.toEpochDay()))
        viewModelScope.launch { due.filter { dayStatus(it, day) == Status.SKIPPED }.forEach { markNow(it, day, Status.PENDING) } }
    }

    private suspend fun dayStatus(t: Habit, day: LocalDate): Status =
        DayRules.state(t.goal(), dao.logs().filter { it.targetId == t.id && it.epochDay == day.toEpochDay() }.map { it.toLog() }, day, LocalDate.now(), prefs.rulesFrom).status

    private suspend fun markNow(target: Habit, day: LocalDate, status: Status, value: Double? = null) =
        com.rachitratnammudaliar.target.data.DayActions.mark(db, target.id, day, status, value)

    /**
     * The circle: one tap marks Done, tapping again undoes. A time target done today saves the time
     * (on time or late). [onResult] says what happened, with an Undo that puts the day back as it was.
     */
    fun tapCircle(target: Habit, day: LocalDate, today: LocalDate, onResult: (TapResult) -> Unit = {}) {
        viewModelScope.launch {
            val d = day.toEpochDay()
            val before = dao.logs().filter { it.targetId == target.id && it.epochDay == d }
            val state = DayRules.state(target.goal(), before.map { it.toLog() }, day, today, prefs.rulesFrom)
            val undo: () -> Unit = {
                viewModelScope.launch {
                    db.withTransaction {
                        (marks + LogType.TIME).forEach { dao.deleteOfType(target.id, d, it.name) }
                        before.filter { LogType.fromName(it.type) in marks + LogType.TIME }.forEach { dao.insert(it.copy(id = 0)) }
                    }
                }
            }
            if (state.status == Status.DONE) {
                markNow(target, day, Status.PENDING)
                val after = DayRules.state(target.goal(), dao.logs().filter { it.targetId == target.id && it.epochDay == d }.map { it.toLog() }, day, today, prefs.rulesFrom)
                onResult(if (after.status == Status.DONE) TapResult.StillDone(state.amount) else TapResult.Undone(undo))
            } else {
                if (target.kindValue() == Kind.BY_TIME && day == today) {
                    db.withTransaction { marks.forEach { dao.deleteOfType(target.id, d, it.name) } }
                    logTimeNow(target, day, nowMinutes())
                } else {
                    markNow(target, day, Status.DONE)
                }
                onResult(TapResult.Done(undo))
            }
        }
    }

    private suspend fun logTimeNow(target: Habit, day: LocalDate, minutes: Int) {
        val d = day.toEpochDay()
        if (dao.entryOfType(target.id, d, LogType.TARGET.name) == null) {
            val logs = dao.logs().filter { it.targetId == target.id && it.epochDay == d }.map { it.toLog() }
            dao.insert(Entry(targetId = target.id, epochDay = d, type = LogType.TARGET.name, value = Goals.targetTime(target.goal(), logs, day).toDouble()))
        }
        dao.deleteOfType(target.id, d, LogType.TIME.name)
        dao.insert(Entry(targetId = target.id, epochDay = d, type = LogType.TIME.name, value = minutes.toDouble()))
    }

    /** AMOUNT entered by hand for [day]: replaces what was added by hand before (Samsung Health's total stays apart). */
    fun setAmount(target: Habit, day: LocalDate, amount: Double) {
        viewModelScope.launch {
            val d = day.toEpochDay()
            db.withTransaction {
                dao.deleteOfType(target.id, d, LogType.AMOUNT.name)
                // A hand Partly mark would hide the new amount; the amount decides now.
                dao.deleteOfType(target.id, d, LogType.PARTLY.name)
                if (amount > 0) dao.insert(Entry(targetId = target.id, epochDay = d, type = LogType.AMOUNT.name, value = Amounts.round(amount)))
            }
        }
    }

    private fun replanSoon() {
        viewModelScope.launch { kotlinx.coroutines.delay(500); replan() }
    }

    /** Minutes after midnight right now. */
    fun nowMinutes(): Int = LocalTime.now().let { it.hour * 60 + it.minute }

    fun deleteEntry(id: Long) {
        viewModelScope.launch { dao.deleteEntry(id) }
    }

    /** Reads the last [days] days from Samsung Health (through Health Connect) for targets linked to it. */
    fun syncHealth(days: Long = 7) {
        viewModelScope.launch {
            if (health.status() != Health.Status.AVAILABLE) {
                _healthConnected.value = false
                return@launch
            }
            val connected = withContext(Dispatchers.IO) { health.hasAll() }
            _healthConnected.value = connected
            if (!connected) return@launch
            val linked = dao.targets().filter { !it.archived && it.kind == Kind.AMOUNT.name && it.healthValue() != HealthSource.NONE }
            if (linked.isEmpty()) return@launch
            val today = LocalDate.now()
            var failed = false
            withContext(Dispatchers.IO) {
                for (d in 0 until days) {
                    val day = today.minusDays(d)
                    linked.filter { Goals.isScheduled(it.goal(), day) }.forEach { t ->
                        val total = health.total(t.healthValue(), day)
                        if (total == null) failed = true else dao.putHealth(t.id, day.toEpochDay(), total)
                    }
                }
            }
            val now = LocalTime.now()
            _syncNote.value = if (failed) "Couldn't read some data from Samsung Health" else "Synced %02d:%02d".format(now.hour, now.minute)
        }
    }

    fun refreshHealthStatus() {
        viewModelScope.launch { _healthConnected.value = health.status() == Health.Status.AVAILABLE && withContext(Dispatchers.IO) { health.hasAll() } }
    }

    suspend fun exportTo(uri: Uri): Int = withContext(Dispatchers.IO) {
        val contents = BackupStore(db).read()
        val text = Backup.encode(contents)
        getApplication<Application>().contentResolver.openOutputStream(uri, "wt")?.use { it.write(text.toByteArray()) }
            ?: throw IllegalStateException("Couldn't write the file")
        Prefs.get(getApplication()).lastExport = LocalDate.now()
        contents.targets.size
    }

    suspend fun importFrom(uri: Uri): Int = withContext(Dispatchers.IO) {
        val text = getApplication<Application>().contentResolver.openInputStream(uri)?.use { it.readBytes().decodeToString() }
            ?: throw IllegalStateException("Couldn't read the file")
        BackupStore(db).add(Backup.decode(text)).first
    }
}
