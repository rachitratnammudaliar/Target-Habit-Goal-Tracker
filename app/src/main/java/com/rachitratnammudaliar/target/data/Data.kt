package com.rachitratnammudaliar.target.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.Update
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.rachitratnammudaliar.target.domain.DayTimes
import com.rachitratnammudaliar.target.domain.Days
import com.rachitratnammudaliar.target.domain.Goal
import com.rachitratnammudaliar.target.domain.HealthSource
import com.rachitratnammudaliar.target.domain.Kind
import com.rachitratnammudaliar.target.domain.Log
import com.rachitratnammudaliar.target.domain.LogType
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

/** A daily target: "Wake up by 7:00", "Run 10 km", "Gym". */
@Entity(tableName = "targets")
data class Habit(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val emoji: String = "🎯",
    val kind: String = Kind.CHECK.name,
    /** AMOUNT: the number to reach. */
    val goalValue: Double = 1.0,
    /** BY_TIME: minutes after midnight. */
    val timeMinutes: Int = 7 * 60,
    /** AMOUNT: "km", "steps", "pages". */
    val unit: String = "",
    /** Days of the week as bits, Monday = 1 … Sunday = 64. */
    val days: Int = Days.ALL,
    /** AMOUNT: filled in from Samsung Health through Health Connect. */
    val health: String = HealthSource.NONE.name,
    /** AMOUNT: what one tap of ＋ adds. */
    val step: Double = 1.0,
    /** The first day it counts, as an epoch day. */
    val startDay: Long = LocalDate.now().toEpochDay(),
    val sortOrder: Int = 0,
    /** Stopped: kept with its history, but no longer shown or counted. */
    val archived: Boolean = false,
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    // Added in database version 2 (app 1.1.0).
    /** BY_TIME: a different time on some weekdays, as "1=540;2=600" (see DayTimes). */
    val dayTimes: String = "",
    /** CHECK and AMOUNT: this many times a week on any days; 0 = on the set days. */
    val weeklyTimes: Int = 0,
    /** Paused from this epoch day to [pauseEnd]; 0 = not paused. */
    val pauseStart: Long = 0,
    val pauseEnd: Long = 0,
    /** AMOUNT: [goalValue] is a total for the week (15 hours of study), not a daily amount. */
    val weekTotal: Boolean = false,
    // Added in database version 4 (app 2.0.0).
    /** AMOUNT: the minimum version ("run 10 km, at least 2 km"); reaching it is Partly done. 0 = none. */
    val minValue: Double = 0.0,
    /** Which days: WEEKDAY (Mon–Fri), WEEKEND (Sat–Sun) or CUSTOM ([days]). */
    val schedule: String = "CUSTOM",
    /** Remind at the target's time. Off for targets made before 2.0.0, so updating doesn't start new alerts. */
    val notify: Boolean = false,
    /** Has a time of day ([timeMinutes]): always for BY_TIME; optional for the others, for the reminder. */
    val timed: Boolean = false,
    // Added in database version 5 (app 2.1.0).
    /** Every this many days from [startDay] ("shower every 3rd day"), whatever the weekday. 0 = on the days in [days]. */
    val everyDays: Int = 0,
)

/** One thing logged for a target on a day. */
@Entity(
    tableName = "logs",
    foreignKeys = [ForeignKey(entity = Habit::class, parentColumns = ["id"], childColumns = ["targetId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("targetId"), Index("epochDay")],
)
data class Entry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val targetId: Long,
    val epochDay: Long,
    val type: String,
    /** TIME: minutes after midnight. AMOUNT and HEALTH: the amount. DONE and SKIP: 1. */
    val value: Double = 1.0,
    val createdAt: Long = System.currentTimeMillis(),
    // Added in database version 2 (app 1.1.0): the text of a NOTE.
    val note: String = "",
)

fun Habit.kindValue(): Kind = Kind.fromName(kind)
fun Habit.healthValue(): HealthSource = HealthSource.fromName(health)
fun Habit.goal(): Goal = Goal(
    kindValue(), goalValue, timeMinutes, days, LocalDate.ofEpochDay(startDay), healthValue(),
    dayTimes = DayTimes.parse(dayTimes),
    weeklyTimes = weeklyTimes,
    pauseStart = if (pauseEnd > 0) LocalDate.ofEpochDay(pauseStart) else null,
    pauseEnd = if (pauseEnd > 0) LocalDate.ofEpochDay(pauseEnd) else null,
    weekTotal = weekTotal,
    minValue = minValue,
    everyDays = everyDays,
)
fun Habit.pausedOn(day: LocalDate): Boolean = pauseEnd > 0 && day.toEpochDay() in pauseStart..pauseEnd
fun Entry.typeValue(): LogType = LogType.fromName(type)
fun Entry.date(): LocalDate = LocalDate.ofEpochDay(epochDay)
fun Entry.toLog(): Log = Log(typeValue(), date(), value)

@Dao
interface TargetDao {
    @Query("SELECT * FROM targets ORDER BY sortOrder, createdAt")
    fun observeTargets(): Flow<List<Habit>>

    @Query("SELECT * FROM logs ORDER BY epochDay DESC, createdAt DESC")
    fun observeLogs(): Flow<List<Entry>>

    @Query("SELECT * FROM targets")
    suspend fun targets(): List<Habit>

    @Query("SELECT * FROM logs")
    suspend fun logs(): List<Entry>

    @Query("SELECT * FROM targets WHERE id = :id")
    suspend fun target(id: Long): Habit?

    @Query("SELECT COUNT(*) FROM targets")
    suspend fun count(): Int

    @Query("SELECT COALESCE(MAX(sortOrder), 0) FROM targets")
    suspend fun maxSort(): Int

    @Insert
    suspend fun insert(target: Habit): Long

    @Update
    suspend fun update(target: Habit)

    @Delete
    suspend fun delete(target: Habit)

    @Insert
    suspend fun insert(entry: Entry): Long

    @Query("DELETE FROM logs WHERE id = :id")
    suspend fun deleteEntry(id: Long)

    /** Clears history before [day]; Samsung Health totals for those days go too. */
    @Query("DELETE FROM logs WHERE epochDay < :day")
    suspend fun deleteLogsBefore(day: Long): Int

    @Query("DELETE FROM logs")
    suspend fun deleteAllLogs(): Int

    @Query("DELETE FROM logs WHERE targetId = :targetId")
    suspend fun deleteLogsFor(targetId: Long): Int

    @Query("SELECT * FROM logs WHERE id = :id")
    suspend fun entry(id: Long): Entry?

    @Query("DELETE FROM logs WHERE targetId = :targetId AND epochDay = :day AND type = :type")
    suspend fun deleteOfType(targetId: Long, day: Long, type: String)

    @Query("SELECT * FROM logs WHERE targetId = :targetId AND epochDay = :day AND type = :type LIMIT 1")
    suspend fun entryOfType(targetId: Long, day: Long, type: String): Entry?

    /** Samsung Health's total for a day replaces the last one read. */
    @Transaction
    suspend fun putHealth(targetId: Long, day: Long, value: Double) {
        val old = entryOfType(targetId, day, "HEALTH")
        if (old?.value == value) return
        deleteOfType(targetId, day, "HEALTH")
        if (value > 0) insert(Entry(targetId = targetId, epochDay = day, type = "HEALTH", value = value))
    }

    @Transaction
    suspend fun insertWithEntries(target: Habit, entries: List<Entry>): Long {
        val id = insert(target)
        entries.forEach { insert(it.copy(id = 0, targetId = id)) }
        return id
    }
}

/** Version 1 -> 2 (app 1.0 -> 1.1.0): times per weekday, X times a week, pausing, and day notes. */
val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE targets ADD COLUMN dayTimes TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE targets ADD COLUMN weeklyTimes INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE targets ADD COLUMN pauseStart INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE targets ADD COLUMN pauseEnd INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE logs ADD COLUMN note TEXT NOT NULL DEFAULT ''")
    }
}

/**
 * Version 3 -> 4 (app 1.2.0 -> 2.0.0): minimum amounts, weekday and weekend schedules, reminders, and the
 * academic side: courses, grading tables, timetable, lesson answers, study time and goals. Only adds.
 */
val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE targets ADD COLUMN minValue REAL NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE targets ADD COLUMN schedule TEXT NOT NULL DEFAULT 'CUSTOM'")
        db.execSQL("ALTER TABLE targets ADD COLUMN notify INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE targets ADD COLUMN timed INTEGER NOT NULL DEFAULT 0")
        db.execSQL("UPDATE targets SET timed = 1 WHERE kind = 'BY_TIME'")
        SCHEMA_4_TABLES.forEach { db.execSQL(it) }
        db.execSQL(KEEP_SATISFIED_DAYS)
    }
}

/**
 * In 1.x, 80–99% of a daily amount was "Satisfied" and counted as a hit. In 2.0 only the full amount is
 * Done, so those past days get a DONE mark to keep their meaning. Weekly totals and weekly targets are
 * left alone. The amount is the larger of the hand-added total and the Samsung Health total, as in 1.x.
 */
internal const val KEEP_SATISFIED_DAYS = """
INSERT INTO logs (targetId, epochDay, type, value, createdAt, note)
SELECT d.targetId, d.epochDay, 'DONE', 1.0, 0, ''
FROM (
    SELECT l.targetId AS targetId, l.epochDay AS epochDay,
        MAX(COALESCE(SUM(CASE WHEN l.type = 'AMOUNT' THEN l.value END), 0), COALESCE(MAX(CASE WHEN l.type = 'HEALTH' THEN l.value END), 0)) AS amount,
        SUM(CASE WHEN l.type IN ('DONE', 'SKIP') THEN 1 ELSE 0 END) AS marked
    FROM logs l GROUP BY l.targetId, l.epochDay
) d
JOIN targets t ON t.id = d.targetId
WHERE t.kind = 'AMOUNT' AND t.weekTotal = 0 AND t.weeklyTimes = 0 AND t.goalValue > 0 AND d.marked = 0
    AND d.amount >= t.goalValue * 0.8 - 0.000000001 AND d.amount < t.goalValue - 0.000000001
"""

/** The new tables of version 4, exactly as Room creates them (checked against schemas/…/4.json). */
internal val SCHEMA_4_TABLES = listOf(
    "CREATE TABLE IF NOT EXISTS `courses` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `semester` TEXT NOT NULL, `target` INTEGER NOT NULL, `floor` INTEGER NOT NULL, `sortOrder` INTEGER NOT NULL, `archived` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL)",
    "CREATE TABLE IF NOT EXISTS `assessments` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `courseId` INTEGER NOT NULL, `name` TEXT NOT NULL, `details` TEXT NOT NULL, `weight` INTEGER NOT NULL, `deadlineDay` INTEGER, `status` TEXT NOT NULL, `score` INTEGER, `provisional` INTEGER NOT NULL, `isExam` INTEGER NOT NULL, `flag` TEXT NOT NULL, `flagNote` TEXT NOT NULL, `sortOrder` INTEGER NOT NULL, FOREIGN KEY(`courseId`) REFERENCES `courses`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
    "CREATE INDEX IF NOT EXISTS `index_assessments_courseId` ON `assessments` (`courseId`)",
    "CREATE TABLE IF NOT EXISTS `lessons` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `courseId` INTEGER, `title` TEXT NOT NULL, `weekday` INTEGER NOT NULL, `startMinutes` INTEGER NOT NULL, `endMinutes` INTEGER NOT NULL, `place` TEXT NOT NULL, `archived` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, FOREIGN KEY(`courseId`) REFERENCES `courses`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL )",
    "CREATE INDEX IF NOT EXISTS `index_lessons_courseId` ON `lessons` (`courseId`)",
    "CREATE TABLE IF NOT EXISTS `lesson_marks` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `lessonId` INTEGER NOT NULL, `epochDay` INTEGER NOT NULL, `status` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, FOREIGN KEY(`lessonId`) REFERENCES `lessons`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
    "CREATE UNIQUE INDEX IF NOT EXISTS `index_lesson_marks_lessonId_epochDay` ON `lesson_marks` (`lessonId`, `epochDay`)",
    "CREATE TABLE IF NOT EXISTS `study_sessions` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `courseId` INTEGER NOT NULL, `startMillis` INTEGER NOT NULL, `endMillis` INTEGER, `epochDay` INTEGER NOT NULL, FOREIGN KEY(`courseId`) REFERENCES `courses`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
    "CREATE INDEX IF NOT EXISTS `index_study_sessions_courseId` ON `study_sessions` (`courseId`)",
    "CREATE INDEX IF NOT EXISTS `index_study_sessions_epochDay` ON `study_sessions` (`epochDay`)",
    "CREATE TABLE IF NOT EXISTS `goals` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `title` TEXT NOT NULL, `horizon` TEXT NOT NULL, `type` TEXT NOT NULL, `threshold` INTEGER NOT NULL, `courseId` INTEGER, `targetId` INTEGER, `startDay` INTEGER NOT NULL, `endDay` INTEGER, `sortOrder` INTEGER NOT NULL, `archived` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL)",
)

/** Version 4 -> 5 (app 2.1.0): targets that repeat every few days. Only adds. */
val MIGRATION_4_5 = object : Migration(4, 5) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE targets ADD COLUMN everyDays INTEGER NOT NULL DEFAULT 0")
    }
}

/** Version 5 -> 6 (app 2.2.0): one subject and topic to study each day. Only adds. */
val MIGRATION_5_6 = object : Migration(5, 6) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS `study_picks` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `epochDay` INTEGER NOT NULL, `courseId` INTEGER NOT NULL, `topic` TEXT NOT NULL, `doneAt` INTEGER, FOREIGN KEY(`courseId`) REFERENCES `courses`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )")
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_study_picks_epochDay` ON `study_picks` (`epochDay`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_study_picks_courseId` ON `study_picks` (`courseId`)")
    }
}

/** Version 6 -> 7 (app 2.6.0): several subjects and topics to study each day. The one-per-day rule goes; nothing is lost. */
val MIGRATION_6_7 = object : Migration(6, 7) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("DROP INDEX IF EXISTS `index_study_picks_epochDay`")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_study_picks_epochDay` ON `study_picks` (`epochDay`)")
    }
}

/** Version 2 -> 3 (app 1.2.0): weekly totals, like 15 hours of study a week. */
val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE targets ADD COLUMN weekTotal INTEGER NOT NULL DEFAULT 0")
    }
}

@Database(
    entities = [Habit::class, Entry::class, Course::class, Assessment::class, Lesson::class, LessonMark::class, StudySession::class, GoalEntity::class, StudyPick::class],
    version = 7,
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun dao(): TargetDao
    abstract fun academic(): AcademicDao

    companion object {
        const val DATABASE_NAME = "target.db"
        val MIGRATIONS = arrayOf(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7)

        @Volatile
        private var instance: AppDatabase? = null

        /** Tests only: use [db] (an in-memory database) as the app's database. */
        @androidx.annotation.VisibleForTesting
        fun useForTests(db: AppDatabase) {
            instance = db
        }

        fun get(context: Context): AppDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, DATABASE_NAME)
                    .addMigrations(*MIGRATIONS)
                    .build().also { instance = it }
            }
    }
}
