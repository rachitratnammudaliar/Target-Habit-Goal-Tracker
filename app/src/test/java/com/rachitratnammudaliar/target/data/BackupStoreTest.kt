package com.rachitratnammudaliar.target.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.rachitratnammudaliar.target.backup.Backup
import com.rachitratnammudaliar.target.backup.BackupStore
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Exporting from one phone and importing on another that already has data keeps every link. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BackupStoreTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private fun db() = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()

    @Test
    fun importRemapsEveryReference() = runBlocking {
        val from = db()
        val to = db()
        try {
            val run = from.dao().insert(Habit(name = "Run", kind = "AMOUNT", goalValue = 10.0, minValue = 2.0))
            from.dao().insert(Entry(targetId = run, epochDay = 20010, type = "PARTLY", value = 3.0))
            val course = from.academic().insertCourse(Course(name = "Programming"), listOf(Assessment(courseId = 0, name = "As1", weight = 500, status = "GRADED", score = 900), Assessment(courseId = 0, name = "Exam", weight = 9500, isExam = true)))
            val lesson = from.academic().insert(Lesson(courseId = course, title = "Lecture", weekday = 1, startMinutes = 510, endMinutes = 600))
            from.academic().putMark(LessonMark(lessonId = lesson, epochDay = 20010, status = "DONE"))
            from.academic().insert(StudySession(courseId = course, startMillis = 0, endMillis = 3_600_000, epochDay = 20010))
            from.academic().insert(GoalEntity(title = "Run streak", horizon = "LONG", type = "TARGET_HIT_RATE", threshold = 8000, targetId = run, courseId = course, startDay = 20000))

            // The other phone already has a target and a course, so the ids from the file are taken.
            to.dao().insert(Habit(name = "Wake up"))
            to.academic().insertCourse(Course(name = "Maths"), listOf(Assessment(courseId = 0, name = "Exam", weight = 10000)))

            val file = Backup.encode(BackupStore(from).read())
            assertEquals(1 to 1, BackupStore(to).add(Backup.decode(file)))

            val newRun = to.dao().targets().single { it.name == "Run" }
            assertEquals(2.0, newRun.minValue, 0.0)
            assertEquals("PARTLY", to.dao().logs().single { it.targetId == newRun.id }.type)
            val newCourse = to.academic().courses().single { it.name == "Programming" }
            assertEquals(listOf("As1", "Exam"), to.academic().assessments(newCourse.id).map { it.name })
            val newLesson = to.academic().lessons().single()
            assertEquals(newCourse.id, newLesson.courseId)
            assertEquals(newLesson.id, to.academic().lessonMarks().single().lessonId)
            assertEquals(newCourse.id, to.academic().studySessions().single().courseId)
            val goal = to.academic().goals().single()
            assertEquals(newRun.id, goal.targetId)
            assertEquals(newCourse.id, goal.courseId)
            assertEquals(2, to.academic().courses().size)
        } finally {
            from.close()
            to.close()
        }
    }
}
