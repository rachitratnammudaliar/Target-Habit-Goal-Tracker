package com.rachitratnammudaliar.target.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * Data saved by every earlier version must survive the update to 2.0.0 unchanged. Room checks the
 * migrated schema against the one it expects when it opens the database, so a wrong migration fails here.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MigrationJvmTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val name = "migration-jvm.db"

    @Before fun clean() { context.deleteDatabase(name) }
    @After fun cleanUp() { context.deleteDatabase(name) }

    private fun createVersion1(extra: SQLiteDatabase.() -> Unit = {}) {
        SQLiteDatabase.openOrCreateDatabase(context.getDatabasePath(name).apply { parentFile?.mkdirs() }, null).use { db ->
            // The exact tables Room created in version 1.
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `targets` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `emoji` TEXT NOT NULL, " +
                    "`kind` TEXT NOT NULL, `goalValue` REAL NOT NULL, `timeMinutes` INTEGER NOT NULL, `unit` TEXT NOT NULL, `days` INTEGER NOT NULL, " +
                    "`health` TEXT NOT NULL, `step` REAL NOT NULL, `startDay` INTEGER NOT NULL, `sortOrder` INTEGER NOT NULL, `archived` INTEGER NOT NULL, " +
                    "`notes` TEXT NOT NULL, `createdAt` INTEGER NOT NULL)",
            )
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `logs` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `targetId` INTEGER NOT NULL, `epochDay` INTEGER NOT NULL, " +
                    "`type` TEXT NOT NULL, `value` REAL NOT NULL, `createdAt` INTEGER NOT NULL, " +
                    "FOREIGN KEY(`targetId`) REFERENCES `targets`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_logs_targetId` ON `logs` (`targetId`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_logs_epochDay` ON `logs` (`epochDay`)")
            db.execSQL("INSERT INTO targets VALUES (1, 'Wake up', '⏰', 'BY_TIME', 1.0, 420, '', 127, 'NONE', 1.0, 20000, 1, 0, '', 1)")
            db.execSQL("INSERT INTO logs VALUES (1, 1, 20001, 'TIME', 415.0, 2)")
            db.version = 1
            db.extra()
        }
    }

    /** Version 3 as 1.2.0 left it: built from version 1 with the old migrations, plus 1.2.0-only data. */
    private fun createVersion3() {
        createVersion1()
        SQLiteDatabase.openDatabase(context.getDatabasePath(name).path, null, SQLiteDatabase.OPEN_READWRITE).use { db ->
            listOf(
                "ALTER TABLE targets ADD COLUMN dayTimes TEXT NOT NULL DEFAULT ''",
                "ALTER TABLE targets ADD COLUMN weeklyTimes INTEGER NOT NULL DEFAULT 0",
                "ALTER TABLE targets ADD COLUMN pauseStart INTEGER NOT NULL DEFAULT 0",
                "ALTER TABLE targets ADD COLUMN pauseEnd INTEGER NOT NULL DEFAULT 0",
                "ALTER TABLE logs ADD COLUMN note TEXT NOT NULL DEFAULT ''",
                "ALTER TABLE targets ADD COLUMN weekTotal INTEGER NOT NULL DEFAULT 0",
                // A 1.2.0 study target: 15 hours a week, 3 times a week, paused for exams.
                "INSERT INTO targets VALUES (2, 'Study', '📚', 'AMOUNT', 15.0, 0, 'h', 31, 'NONE', 1.0, 20000, 2, 0, '', 3, '', 3, 20010, 20014, 1)",
                "INSERT INTO logs VALUES (2, 2, 20002, 'AMOUNT', 1.5, 4, '')",
                "INSERT INTO logs VALUES (3, 1, 20003, 'NOTE', 1.0, 5, 'Exam week')",
                "INSERT INTO logs VALUES (4, 1, 20004, 'SKIP', 1.0, 6, '')",
                // A daily 10 km run: 8.5 from Samsung Health was "Satisfied" in 1.x, 9 added by hand too,
                // 5 was "not quite", 10 was done, and an 8.2 day that was skipped stays skipped.
                "INSERT INTO targets VALUES (3, 'Run', '🏃', 'AMOUNT', 10.0, 0, 'km', 127, 'RUN_DISTANCE', 1.0, 20000, 3, 0, '', 4, '', 0, 0, 0, 0)",
                "INSERT INTO logs VALUES (5, 3, 20001, 'HEALTH', 8.5, 7, '')",
                "INSERT INTO logs VALUES (6, 3, 20002, 'AMOUNT', 4.0, 8, '')",
                "INSERT INTO logs VALUES (7, 3, 20002, 'AMOUNT', 5.0, 9, '')",
                "INSERT INTO logs VALUES (8, 3, 20003, 'HEALTH', 5.0, 10, '')",
                "INSERT INTO logs VALUES (9, 3, 20004, 'HEALTH', 10.0, 11, '')",
                "INSERT INTO logs VALUES (10, 3, 20005, 'HEALTH', 8.2, 12, '')",
                "INSERT INTO logs VALUES (11, 3, 20005, 'SKIP', 1.0, 13, '')",
            ).forEach { db.execSQL(it) }
            db.version = 3
        }
    }

    private fun open() = Room.databaseBuilder(context, AppDatabase::class.java, name)
        .addMigrations(*AppDatabase.MIGRATIONS).allowMainThreadQueries().build()

    @Test
    fun version1DataIsKept() {
        createVersion1()
        val room = open()
        try {
            runBlocking {
                val t = room.dao().targets().single()
                assertEquals("Wake up", t.name)
                assertEquals(420, t.timeMinutes)
                assertEquals("", t.dayTimes)
                assertEquals(0.0, t.minValue, 0.0)
                assertEquals("CUSTOM", t.schedule)
                assertEquals(false, t.notify)
                assertEquals(true, t.timed)
                assertEquals(415.0, room.dao().logs().single().value, 0.0)
            }
        } finally {
            room.close()
        }
    }

    @Test
    fun version3DataIsKeptIncludingHiddenFeatures() {
        createVersion3()
        val room = open()
        try {
            runBlocking {
                val study = room.dao().target(2)!!
                // Times-a-week and weekly totals are hidden in 2.0.0, but their data stays.
                assertEquals(3, study.weeklyTimes)
                assertEquals(true, study.weekTotal)
                assertEquals(20010L, study.pauseStart)
                assertEquals(20014L, study.pauseEnd)
                assertEquals(15.0, study.goalValue, 0.0)
                val logs = room.dao().logs().sortedBy { it.id }
                assertEquals(listOf("TIME", "AMOUNT", "NOTE", "SKIP"), logs.filter { it.targetId != 3L }.map { it.type })
                assertEquals("Exam week", logs[2].note)
                // 1.x "Satisfied" days (80–99%) got a Done mark; nothing else did.
                assertEquals(listOf(20001L, 20002L), logs.filter { it.type == "DONE" }.map { it.epochDay }.sorted())
                assertEquals(setOf(3L), logs.filter { it.type == "DONE" }.map { it.targetId }.toSet())
                // Time targets have a time; the others don't until one is set.
                assertEquals(true, room.dao().target(1)!!.timed)
                assertEquals(false, room.dao().target(3)!!.timed)

                // The new columns and tables work after the update.
                room.dao().update(study.copy(minValue = 2.0, schedule = "WEEKDAY", notify = true))
                assertEquals(2.0, room.dao().target(2)!!.minValue, 0.0)
                room.dao().insert(Entry(targetId = 1, epochDay = 20005, type = "PARTLY", value = 0.0))
                val a = room.academic()
                val course = a.insertCourse(Course(name = "Programming"), listOf(Assessment(courseId = 0, name = "As1", weight = 500), Assessment(courseId = 0, name = "Exam", weight = 9500, isExam = true)))
                assertEquals(listOf("As1", "Exam"), a.assessments(course).map { it.name })
                val lesson = a.insert(Lesson(courseId = course, title = "Lecture", weekday = 1, startMinutes = 510, endMinutes = 600))
                a.putMark(LessonMark(lessonId = lesson, epochDay = 20005, status = "DONE"))
                a.putMark(LessonMark(lessonId = lesson, epochDay = 20005, status = "MISSED"))
                assertEquals("MISSED", a.lessonMarks().single().status)
                a.insert(StudySession(courseId = course, startMillis = 1000, epochDay = 20005))
                assertEquals(1000L, a.runningSession()!!.startMillis)
                a.insert(GoalEntity(title = "Semester average 8+", horizon = "LONG", type = "SEMESTER_AVERAGE", threshold = 800, startDay = 20000))
                // Deleting a course takes its table and study time with it; its lessons stay, without a course.
                a.deleteCourse(course)
                assertEquals(0, a.assessments().size)
                assertEquals(0, a.studySessions().size)
                assertNull(a.lesson(lesson)!!.courseId)
            }
        } finally {
            room.close()
        }
    }

    /** The SQL in MIGRATION_3_4 must match what Room itself writes for a fresh install. */
    @Test
    fun migrationSqlMatchesTheExportedSchema() {
        val schema = JSONObject(File("schemas/com.rachitratnammudaliar.target.data.AppDatabase/4.json").readText()).getJSONObject("database")
        val expected = mutableListOf<String>()
        val entities = schema.getJSONArray("entities")
        for (i in 0 until entities.length()) {
            val e = entities.getJSONObject(i)
            val table = e.getString("tableName")
            if (table == "targets" || table == "logs") continue
            expected += e.getString("createSql").replace("\${TABLE_NAME}", table)
            val indices = e.optJSONArray("indices") ?: continue
            for (j in 0 until indices.length()) expected += indices.getJSONObject(j).getString("createSql").replace("\${TABLE_NAME}", table)
        }
        assertEquals(expected.sorted(), SCHEMA_4_TABLES.sorted())
    }

    @Test
    fun studyPicksMigrationMatchesTheExportedSchema() {
        val schema = JSONObject(File("schemas/com.rachitratnammudaliar.target.data.AppDatabase/6.json").readText()).getJSONObject("database")
        val entities = schema.getJSONArray("entities")
        val e = (0 until entities.length()).map { entities.getJSONObject(it) }.single { it.getString("tableName") == "study_picks" }
        val expected = mutableListOf(e.getString("createSql").replace("\${TABLE_NAME}", "study_picks"))
        val indices = e.getJSONArray("indices")
        for (j in 0 until indices.length()) expected += indices.getJSONObject(j).getString("createSql").replace("\${TABLE_NAME}", "study_picks")
        val src = File("src/main/java/com/rachitratnammudaliar/target/data/Data.kt").readText()
        val block = src.substringAfter("MIGRATION_5_6").substringBefore("/** Version 2 -> 3")
        expected.forEach { sql -> assertEquals(sql, true, block.contains(sql)) }
    }
}
