package com.rachitratnammudaliar.target.data

import androidx.room.withTransaction
import com.rachitratnammudaliar.target.domain.Days
import com.rachitratnammudaliar.target.domain.HealthSource
import com.rachitratnammudaliar.target.domain.Kind
import java.time.DayOfWeek
import java.time.LocalDate

/** Sample data for screenshots and UI tests. Debug builds only; never added to a real phone by itself. */
object DemoData {
    suspend fun seed(db: AppDatabase, today: LocalDate = LocalDate.now()) {
        val dao = db.dao()
        if (dao.count() > 0) return
        val start = today.minusDays(20).toEpochDay()
        fun day(ago: Long) = today.minusDays(ago).toEpochDay()
        fun weekday(ago: Long) = today.minusDays(ago).dayOfWeek.value <= 5
        db.withTransaction {
            val wake = dao.insert(Habit(name = "Wake up", emoji = "⏰", kind = Kind.BY_TIME.name, timeMinutes = 7 * 60, days = Days.WEEKDAYS, schedule = "WEEKDAY", timed = true, notify = true, startDay = start, sortOrder = 1))
            val library = dao.insert(Habit(name = "At the library", emoji = "📚", kind = Kind.BY_TIME.name, timeMinutes = 9 * 60, days = Days.WEEKDAYS, schedule = "WEEKDAY", timed = true, notify = true, startDay = start, sortOrder = 2))
            val run = dao.insert(Habit(name = "Run", emoji = "🏃", kind = Kind.AMOUNT.name, goalValue = 10.0, minValue = 2.0, unit = "km", health = HealthSource.RUN_DISTANCE.name, days = Days.ALL, schedule = "CUSTOM", startDay = start, sortOrder = 3))
            val steps = dao.insert(Habit(name = "Steps", emoji = "👟", kind = Kind.AMOUNT.name, goalValue = 8000.0, unit = "steps", health = HealthSource.STEPS.name, days = Days.ALL, schedule = "CUSTOM", startDay = start, sortOrder = 4))
            val read = dao.insert(Habit(name = "Read", emoji = "📖", kind = Kind.CHECK.name, days = Days.ALL, schedule = "CUSTOM", startDay = start, sortOrder = 5))
            for (ago in 1L..20L) {
                if (weekday(ago)) {
                    dao.insert(Entry(targetId = wake, epochDay = day(ago), type = "TIME", value = (6 * 60 + 40 + (ago * 7 % 30)).toDouble()))
                    if (ago != 2L) dao.insert(Entry(targetId = library, epochDay = day(ago), type = "TIME", value = (8 * 60 + 45 + (ago * 11 % 25)).toDouble()))
                }
                dao.insert(Entry(targetId = steps, epochDay = day(ago), type = "HEALTH", value = 6500.0 + (ago * 937 % 4000)))
                when {
                    ago % 5 == 0L -> dao.insert(Entry(targetId = run, epochDay = day(ago), type = "SKIP"))
                    ago % 3 == 0L -> dao.insert(Entry(targetId = run, epochDay = day(ago), type = "HEALTH", value = 3.2))
                    ago != 1L -> dao.insert(Entry(targetId = run, epochDay = day(ago), type = "HEALTH", value = 10.4))
                }
                if (ago % 4 != 0L) dao.insert(Entry(targetId = read, epochDay = day(ago), type = "DONE"))
                if (ago == 8L) dao.insert(Entry(targetId = read, epochDay = day(ago), type = "MISSED"))
            }
            // Today: some done, some still to do.
            if (today.dayOfWeek != DayOfWeek.SATURDAY && today.dayOfWeek != DayOfWeek.SUNDAY) {
                dao.insert(Entry(targetId = wake, epochDay = today.toEpochDay(), type = "TIME", value = 412.0))
            }
            dao.insert(Entry(targetId = steps, epochDay = today.toEpochDay(), type = "HEALTH", value = 5420.0))
            dao.insert(Entry(targetId = run, epochDay = today.toEpochDay(), type = "HEALTH", value = 2.4))

            // A course with a pasted table, a lesson today, study time and two goals.
            val a = db.academic()
            val course = a.insertCourse(
                Course(name = "Programming", semester = "Autumn"),
                listOf(
                    Assessment(courseId = 0, name = "As1", details = "Operators, Expressions", weight = 500, status = "GRADED", score = 900),
                    Assessment(courseId = 0, name = "As2", details = "Loops", weight = 1000, status = "GRADED", score = 800, provisional = true),
                    Assessment(courseId = 0, name = "LW1", details = "Classes", weight = 2500, status = "GRADED", score = 1000, flag = "GREEN", flagNote = "Clean code"),
                    Assessment(courseId = 0, name = "Project", weight = 2000, status = "DONE", deadlineDay = today.plusDays(3).toEpochDay()),
                    Assessment(courseId = 0, name = "Exam", weight = 4000, isExam = true),
                ),
            )
            a.insertCourse(
                Course(name = "Databases", semester = "Autumn"),
                listOf(
                    Assessment(courseId = 0, name = "LW1", details = "SQL", weight = 3000, status = "GRADED", score = 850),
                    Assessment(courseId = 0, name = "LW2", details = "Normal forms", weight = 3000, status = "GRADED", score = 780),
                    Assessment(courseId = 0, name = "Exam", weight = 4000, isExam = true),
                ),
            )
            a.insert(Lesson(courseId = course, title = "Programming lecture", weekday = today.dayOfWeek.value, startMinutes = 8 * 60 + 30, endMinutes = 10 * 60, place = "A-101"))
            val zone = java.time.ZoneId.systemDefault()
            for (ago in 1L..6L) {
                val start = today.minusDays(ago).atTime(15, 0).atZone(zone).toInstant().toEpochMilli()
                a.insert(StudySession(courseId = course, startMillis = start, endMillis = start + (40 + ago * 10) * 60_000L, epochDay = today.minusDays(ago).toEpochDay()))
            }
            a.insert(GoalEntity(title = "Semester average 9 or higher", horizon = "LONG", type = "SEMESTER_AVERAGE", threshold = 900, startDay = start))
            a.insert(GoalEntity(title = "Every target done today", horizon = "DAILY", type = "PERFECT_DAY", startDay = start))
        }
    }
}
