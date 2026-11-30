package com.rachitratnammudaliar.target.data

import androidx.room.withTransaction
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

    /** "Are you at the lesson?" Yes = DONE, No = MISSED, null = no answer (pending). */
    suspend fun answerLesson(db: AppDatabase, lessonId: Long, day: LocalDate, attended: Boolean?) {
        val a = db.academic()
        if (attended == null) a.clearMark(lessonId, day.toEpochDay())
        else a.putMark(LessonMark(lessonId = lessonId, epochDay = day.toEpochDay(), status = if (attended) "DONE" else "MISSED"))
    }
}
