package com.rachitratnammudaliar.target.backup

import com.rachitratnammudaliar.target.data.Assessment
import com.rachitratnammudaliar.target.data.Course
import com.rachitratnammudaliar.target.data.Entry
import com.rachitratnammudaliar.target.data.Flag
import com.rachitratnammudaliar.target.data.GoalEntity
import com.rachitratnammudaliar.target.data.Habit
import com.rachitratnammudaliar.target.data.Lesson
import com.rachitratnammudaliar.target.data.LessonMark
import com.rachitratnammudaliar.target.data.StudyPick
import com.rachitratnammudaliar.target.data.StudySession
import com.rachitratnammudaliar.target.domain.AssessmentStatus
import com.rachitratnammudaliar.target.domain.DayTimes
import com.rachitratnammudaliar.target.domain.Days
import com.rachitratnammudaliar.target.domain.Grades
import com.rachitratnammudaliar.target.domain.HealthSource
import com.rachitratnammudaliar.target.domain.Goals
import com.rachitratnammudaliar.target.domain.Kind
import com.rachitratnammudaliar.target.domain.LogType
import com.rachitratnammudaliar.target.domain.Times
import org.json.JSONArray
import org.json.JSONObject

/**
 * Plain JSON backups. Every row is numbered within the file ("ref") and rows refer to each other by
 * those numbers, so a backup can be added to a phone that already has data.
 *
 * Version 3 (app 2.0.0) adds courses, grading tables, lessons, lesson answers, study time and goals,
 * and reads version 1 and 2 files, which only have targets and logs.
 */
object Backup {
    private const val FORMAT = "target-backup"
    const val VERSION = 3
    private const val NOT_A_BACKUP = "This file isn't a Target backup."

    data class Contents(
        val targets: List<Habit>,
        val entries: List<Entry>,
        val courses: List<Course> = emptyList(),
        val assessments: List<Assessment> = emptyList(),
        val lessons: List<Lesson> = emptyList(),
        val lessonMarks: List<LessonMark> = emptyList(),
        val study: List<StudySession> = emptyList(),
        val goals: List<GoalEntity> = emptyList(),
        val picks: List<StudyPick> = emptyList(),
    )

    fun encode(targets: List<Habit>, entries: List<Entry>): String = encode(Contents(targets, entries))

    fun encode(c: Contents): String {
        val targetIds = c.targets.map { it.id }.toSet()
        val courseIds = c.courses.map { it.id }.toSet()
        val lessonIds = c.lessons.map { it.id }.toSet()
        fun JSONObject.putRef(key: String, id: Long?, known: Set<Long>) = put(key, if (id != null && id in known) id else JSONObject.NULL)
        fun JSONObject.putOpt(key: String, v: Any?) = put(key, v ?: JSONObject.NULL)

        val t = JSONArray()
        c.targets.forEach { h ->
            t.put(
                JSONObject()
                    .put("ref", h.id).put("name", h.name).put("emoji", h.emoji).put("kind", h.kind)
                    .put("goalValue", h.goalValue).put("timeMinutes", h.timeMinutes).put("unit", h.unit)
                    .put("days", h.days).put("health", h.health).put("step", h.step).put("startDay", h.startDay)
                    .put("sortOrder", h.sortOrder).put("archived", h.archived).put("notes", h.notes).put("createdAt", h.createdAt)
                    .put("dayTimes", h.dayTimes).put("weeklyTimes", h.weeklyTimes).put("pauseStart", h.pauseStart).put("pauseEnd", h.pauseEnd).put("weekTotal", h.weekTotal)
                    .put("minValue", h.minValue).put("schedule", h.schedule).put("notify", h.notify).put("timed", h.timed).put("everyDays", h.everyDays),
            )
        }
        val l = JSONArray()
        c.entries.filter { it.targetId in targetIds }.forEach { e ->
            l.put(JSONObject().put("target", e.targetId).put("epochDay", e.epochDay).put("type", e.type).put("value", e.value).put("createdAt", e.createdAt).put("note", e.note))
        }
        val courses = JSONArray()
        c.courses.forEach { x ->
            courses.put(JSONObject().put("ref", x.id).put("name", x.name).put("semester", x.semester).put("target", x.target).put("floor", x.floor).put("sortOrder", x.sortOrder).put("archived", x.archived).put("createdAt", x.createdAt))
        }
        val assessments = JSONArray()
        c.assessments.filter { it.courseId in courseIds }.forEach { a ->
            assessments.put(
                JSONObject().put("course", a.courseId).put("name", a.name).put("details", a.details).put("weight", a.weight).putOpt("deadlineDay", a.deadlineDay)
                    .put("status", a.status).putOpt("score", a.score).put("provisional", a.provisional).put("isExam", a.isExam)
                    .put("flag", a.flag).put("flagNote", a.flagNote).put("sortOrder", a.sortOrder),
            )
        }
        val lessons = JSONArray()
        c.lessons.forEach { x ->
            lessons.put(
                JSONObject().put("ref", x.id).putRef("course", x.courseId, courseIds).put("title", x.title).put("weekday", x.weekday)
                    .put("startMinutes", x.startMinutes).put("endMinutes", x.endMinutes).put("place", x.place).put("archived", x.archived).put("createdAt", x.createdAt),
            )
        }
        val marks = JSONArray()
        c.lessonMarks.filter { it.lessonId in lessonIds }.forEach { m ->
            marks.put(JSONObject().put("lesson", m.lessonId).put("epochDay", m.epochDay).put("status", m.status).put("createdAt", m.createdAt))
        }
        val study = JSONArray()
        c.study.filter { it.courseId in courseIds }.forEach { s ->
            study.put(JSONObject().put("course", s.courseId).put("startMillis", s.startMillis).putOpt("endMillis", s.endMillis).put("epochDay", s.epochDay))
        }
        val picks = JSONArray()
        c.picks.filter { it.courseId in courseIds }.forEach { p ->
            picks.put(JSONObject().put("epochDay", p.epochDay).put("course", p.courseId).put("topic", p.topic).put("doneAt", p.doneAt ?: JSONObject.NULL))
        }
        val goals = JSONArray()
        c.goals.forEach { g ->
            goals.put(
                JSONObject().put("title", g.title).put("horizon", g.horizon).put("type", g.type).put("threshold", g.threshold)
                    .putRef("course", g.courseId, courseIds).putRef("target", g.targetId, targetIds)
                    .put("startDay", g.startDay).putOpt("endDay", g.endDay).put("sortOrder", g.sortOrder).put("archived", g.archived).put("createdAt", g.createdAt),
            )
        }
        return JSONObject().put("format", FORMAT).put("version", VERSION)
            .put("targets", t).put("logs", l).put("courses", courses).put("assessments", assessments)
            .put("lessons", lessons).put("lessonMarks", marks).put("study", study).put("goals", goals)
            .put("picks", picks)
            .toString(2)
    }

    /** Throws IllegalArgumentException if it isn't a Target backup. Broken rows are skipped. */
    fun decode(text: String): Contents {
        val root = try {
            JSONObject(text)
        } catch (e: Exception) {
            throw IllegalArgumentException(NOT_A_BACKUP)
        }
        if (root.optString("format") != FORMAT) throw IllegalArgumentException(NOT_A_BACKUP)
        fun rows(key: String): List<JSONObject> = root.optJSONArray(key)?.let { a -> (0 until a.length()).mapNotNull { a.optJSONObject(it) } }.orEmpty()
        fun JSONObject.longOrNull(key: String): Long? = if (!has(key) || isNull(key)) null else optLong(key)
        fun JSONObject.intOrNull(key: String): Int? = if (!has(key) || isNull(key)) null else optInt(key)

        val targets = mutableListOf<Habit>()
        rows("targets").forEachIndexed { i, o ->
            val name = o.optString("name").trim()
            if (name.isEmpty() || !o.has("ref")) return@forEachIndexed
            fun num(key: String, fallback: Double, max: Double = 10_000_000.0) = o.optDouble(key, fallback).let { if (it.isNaN() || it < 0) fallback else it.coerceAtMost(max) }
            targets += Habit(
                id = o.optLong("ref"),
                name = name.take(60),
                emoji = o.optString("emoji", "🎯").ifBlank { "🎯" }.take(8),
                kind = Kind.fromName(o.optString("kind")).name,
                goalValue = num("goalValue", 1.0).takeIf { it > 0 } ?: 1.0,
                timeMinutes = o.optInt("timeMinutes", 420).coerceIn(0, Times.MAX - 1),
                unit = o.optString("unit").take(20),
                days = o.optInt("days", Days.ALL).coerceIn(0, Days.ALL).takeIf { it != 0 } ?: Days.ALL,
                health = HealthSource.fromName(o.optString("health")).name,
                step = num("step", 1.0).takeIf { it > 0 } ?: 1.0,
                startDay = o.optLong("startDay", 0),
                sortOrder = o.optInt("sortOrder", i),
                archived = o.optBoolean("archived", false),
                notes = o.optString("notes").take(500),
                createdAt = o.optLong("createdAt", System.currentTimeMillis()),
                dayTimes = DayTimes.format(DayTimes.parse(o.optString("dayTimes"))),
                weeklyTimes = o.optInt("weeklyTimes", 0).coerceIn(0, 7),
                pauseStart = o.optLong("pauseStart", 0).coerceAtLeast(0),
                pauseEnd = o.optLong("pauseEnd", 0).coerceAtLeast(0),
                weekTotal = o.optBoolean("weekTotal", false),
                minValue = num("minValue", 0.0),
                schedule = o.optString("schedule", "CUSTOM").takeIf { it in SCHEDULES } ?: "CUSTOM",
                notify = o.optBoolean("notify", false),
                timed = o.optBoolean("timed", Kind.fromName(o.optString("kind")) == Kind.BY_TIME),
                everyDays = o.optInt("everyDays", 0).let { if (it in 2..30 || it == Goals.ONCE_EVERY) it else 0 },
            )
        }
        val targetRefs = targets.map { it.id }.toSet()
        val entries = mutableListOf<Entry>()
        rows("logs").forEach { o ->
            val ref = o.optLong("target", -1)
            val value = o.optDouble("value", Double.NaN)
            if (ref !in targetRefs || !o.has("epochDay") || value.isNaN() || value < 0) return@forEach
            entries += Entry(
                targetId = ref,
                epochDay = o.getLong("epochDay"),
                type = LogType.fromName(o.optString("type")).name,
                value = value,
                createdAt = o.optLong("createdAt", System.currentTimeMillis()),
                note = o.optString("note").take(300),
            )
        }

        val courses = rows("courses").mapIndexedNotNull { i, o ->
            val name = o.optString("name").trim()
            if (name.isEmpty() || !o.has("ref")) return@mapIndexedNotNull null
            Course(
                id = o.optLong("ref"), name = name.take(80), semester = o.optString("semester").take(40),
                target = o.optInt("target", Grades.DEFAULT_TARGET).coerceIn(0, Grades.TEN),
                floor = o.optInt("floor", Grades.DEFAULT_FLOOR).coerceIn(0, Grades.TEN),
                sortOrder = o.optInt("sortOrder", i), archived = o.optBoolean("archived", false),
                createdAt = o.optLong("createdAt", System.currentTimeMillis()),
            )
        }
        val courseRefs = courses.map { it.id }.toSet()
        val assessments = rows("assessments").mapIndexedNotNull { i, o ->
            val name = o.optString("name").trim()
            val weight = o.optInt("weight", -1)
            val course = o.optLong("course", -1)
            if (name.isEmpty() || course !in courseRefs || weight !in 0..Grades.FULL) return@mapIndexedNotNull null
            Assessment(
                courseId = course, name = name.take(60), details = o.optString("details").take(120), weight = weight,
                deadlineDay = o.longOrNull("deadlineDay"),
                status = AssessmentStatus.fromName(o.optString("status")).name,
                score = o.intOrNull("score")?.takeIf { it in 0..Grades.TEN },
                provisional = o.optBoolean("provisional", false), isExam = o.optBoolean("isExam", false),
                flag = Flag.fromName(o.optString("flag")).name, flagNote = o.optString("flagNote").take(300),
                sortOrder = o.optInt("sortOrder", i),
            )
        }
        val lessons = rows("lessons").mapNotNull { o ->
            val title = o.optString("title").trim()
            val weekday = o.optInt("weekday", 0)
            val start = o.optInt("startMinutes", -1)
            val end = o.optInt("endMinutes", -1)
            if (title.isEmpty() || !o.has("ref") || weekday !in 1..7 || start !in 0..1439 || end !in 0..1439) return@mapNotNull null
            Lesson(
                id = o.optLong("ref"), courseId = o.longOrNull("course")?.takeIf { it in courseRefs }, title = title.take(80),
                weekday = weekday, startMinutes = start, endMinutes = end, place = o.optString("place").take(60),
                archived = o.optBoolean("archived", false), createdAt = o.optLong("createdAt", System.currentTimeMillis()),
            )
        }
        val lessonRefs = lessons.map { it.id }.toSet()
        val marks = rows("lessonMarks").mapNotNull { o ->
            val lesson = o.optLong("lesson", -1)
            val status = o.optString("status")
            if (lesson !in lessonRefs || !o.has("epochDay") || status !in MARKS) return@mapNotNull null
            LessonMark(lessonId = lesson, epochDay = o.getLong("epochDay"), status = status, createdAt = o.optLong("createdAt", System.currentTimeMillis()))
        }.distinctBy { it.lessonId to it.epochDay }
        val study = rows("study").mapNotNull { o ->
            val course = o.optLong("course", -1)
            val start = o.optLong("startMillis", -1)
            val end = o.longOrNull("endMillis")
            if (course !in courseRefs || start < 0 || !o.has("epochDay") || (end != null && end < start)) return@mapNotNull null
            StudySession(courseId = course, startMillis = start, endMillis = end, epochDay = o.getLong("epochDay"))
        }
        val goals = rows("goals").mapIndexedNotNull { i, o ->
            val title = o.optString("title").trim()
            if (title.isEmpty() || !o.has("type") || !o.has("startDay")) return@mapIndexedNotNull null
            GoalEntity(
                title = title.take(80), horizon = o.optString("horizon").takeIf { it in HORIZONS } ?: "LONG", type = o.optString("type").take(40),
                threshold = o.optInt("threshold", 0).coerceAtLeast(0),
                courseId = o.longOrNull("course")?.takeIf { it in courseRefs }, targetId = o.longOrNull("target")?.takeIf { it in targetRefs },
                startDay = o.getLong("startDay"), endDay = o.longOrNull("endDay"), sortOrder = o.optInt("sortOrder", i),
                archived = o.optBoolean("archived", false), createdAt = o.optLong("createdAt", System.currentTimeMillis()),
            )
        }
        val picks = rows("picks").mapNotNull { o ->
            val course = o.optLong("course", -1)
            val topic = o.optString("topic").trim()
            if (course !in courseRefs || topic.isEmpty() || !o.has("epochDay")) return@mapNotNull null
            StudyPick(epochDay = o.getLong("epochDay"), courseId = course, topic = topic.take(MAX_TOPIC), doneAt = o.longOrNull("doneAt"))
        }.distinctBy { Triple(it.epochDay, it.courseId, it.topic.lowercase()) }
        return Contents(targets, entries, courses, assessments, lessons, marks, study, goals, picks)
    }

    const val MAX_TOPIC = 80
    private val SCHEDULES = setOf("WEEKDAY", "WEEKEND", "CUSTOM")
    private val MARKS = setOf("DONE", "MISSED", "SKIPPED")
    private val HORIZONS = setOf("DAILY", "LONG")
}
