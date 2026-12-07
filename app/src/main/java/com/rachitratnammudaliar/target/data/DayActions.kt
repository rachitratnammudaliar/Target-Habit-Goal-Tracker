package com.rachitratnammudaliar.target.data

import androidx.room.withTransaction
import com.rachitratnammudaliar.target.domain.Goals
import com.rachitratnammudaliar.target.domain.LogType
import com.rachitratnammudaliar.target.domain.Status
import java.time.LocalDate

/** Marking a day, shared by the screens and the notification buttons. */
object DayActions {
    /** The hand marks: setting one replaces the others for that day. */
    val MARKS = listOf(LogType.DONE, LogType.PARTLY, LogType.MISSED, LogType.SKIP)

    /** Marks [day] by hand. [Status.PENDING] clears the mark (and a logged time). */
    suspend fun mark(db: AppDatabase, targetId: Long, day: LocalDate, status: Status, value: Double? = null) {
        val dao = db.dao()
        val d = day.toEpochDay()
        db.withTransaction {
            MARKS.forEach { dao.deleteOfType(targetId, d, it.name) }
            when (status) {
                Status.DONE -> dao.insert(Entry(targetId = targetId, epochDay = d, type = LogType.DONE.name))
                Status.PARTLY -> dao.insert(Entry(targetId = targetId, epochDay = d, type = LogType.PARTLY.name, value = (value ?: 0.0).coerceAtLeast(0.0)))
                Status.MISSED -> dao.insert(Entry(targetId = targetId, epochDay = d, type = LogType.MISSED.name))
                Status.SKIPPED -> dao.insert(Entry(targetId = targetId, epochDay = d, type = LogType.SKIP.name))
                Status.PENDING, Status.OFF -> dao.deleteOfType(targetId, d, LogType.TIME.name)
            }
        }
    }

    /**
     * A time target done at [pickedMinutes] after midnight on [pickedDay], replacing an earlier time for that
     * day and any hand mark. Like the app's own time picker: the day's target time is saved with it, and a time
     * after midnight counts for the night before. Used by the widget.
     */
    suspend fun logTime(db: AppDatabase, target: Habit, pickedDay: LocalDate, pickedMinutes: Int) {
        val dao = db.dao()
        val goal = target.goal()
        val all = dao.logs().filter { it.targetId == target.id }.map { it.toLog() }
        val (day, minutes) = Goals.pickAdjust(goal, pickedDay, LocalDate.now(), pickedMinutes) { n ->
            Goals.targetTime(goal, all.filter { it.date == n }, n)
        }
        val d = day.toEpochDay()
        db.withTransaction {
            MARKS.forEach { dao.deleteOfType(target.id, d, it.name) }
            if (dao.entryOfType(target.id, d, LogType.TARGET.name) == null) {
                val logs = all.filter { it.date == day }
                dao.insert(Entry(targetId = target.id, epochDay = d, type = LogType.TARGET.name, value = Goals.targetTime(goal, logs, day).toDouble()))
            }
            dao.deleteOfType(target.id, d, LogType.TIME.name)
            dao.insert(Entry(targetId = target.id, epochDay = d, type = LogType.TIME.name, value = minutes.toDouble()))
        }
    }

    /** A lesson skipped on purpose: no attendance, no miss. */
    suspend fun skipLesson(db: AppDatabase, lessonId: Long, day: LocalDate) {
        db.academic().putMark(LessonMark(lessonId = lessonId, epochDay = day.toEpochDay(), status = "SKIPPED"))
    }

    /** "Are you at the lesson?" Yes = DONE, No = MISSED, null = no answer (pending). */
    suspend fun answerLesson(db: AppDatabase, lessonId: Long, day: LocalDate, attended: Boolean?) {
        val a = db.academic()
        if (attended == null) a.clearMark(lessonId, day.toEpochDay())
        else a.putMark(LessonMark(lessonId = lessonId, epochDay = day.toEpochDay(), status = if (attended) "DONE" else "MISSED"))
    }
}
