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
        }
    }
}
