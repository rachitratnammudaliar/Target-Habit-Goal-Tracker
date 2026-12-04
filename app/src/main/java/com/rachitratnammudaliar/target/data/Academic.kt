package com.rachitratnammudaliar.target.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.rachitratnammudaliar.target.domain.AssessmentStatus
import com.rachitratnammudaliar.target.domain.GradeItem
import com.rachitratnammudaliar.target.domain.Grades
import kotlinx.coroutines.flow.Flow

// Added in database version 4 (app 2.0.0): courses, grading tables, timetable, study time and goals.

/** A course with its own grading table. Grades are in hundredths of a point (10 = 1000). */
@Entity(tableName = "courses")
data class Course(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    /** Free text such as "Autumn 2026"; the semester average covers the courses that aren't archived. */
    val semester: String = "",
    val target: Int = Grades.DEFAULT_TARGET,
    val floor: Int = Grades.DEFAULT_FLOOR,
    val sortOrder: Int = 0,
    val archived: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
)

/** A row of a grading table: As1, LW1, Exam. Weight in basis points (5% = 500), score in hundredths. */
@Entity(
    tableName = "assessments",
    foreignKeys = [ForeignKey(entity = Course::class, parentColumns = ["id"], childColumns = ["courseId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("courseId")],
)
data class Assessment(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val courseId: Long,
    val name: String,
    /** "Operators, Expressions": the rest of a pasted Moodle row. */
    val details: String = "",
    val weight: Int,
    /** Epoch day, or null with no deadline. */
    val deadlineDay: Long? = null,
    val status: String = AssessmentStatus.NOT_STARTED.name,
    val score: Int? = null,
    val provisional: Boolean = false,
    val isExam: Boolean = false,
    /** NONE, GREEN or RED, with [flagNote]. */
    val flag: String = Flag.NONE.name,
    val flagNote: String = "",
    val sortOrder: Int = 0,
)

enum class Flag { NONE, GREEN, RED;
    companion object { fun fromName(name: String) = entries.firstOrNull { it.name == name } ?: NONE }
}

fun Assessment.toItem() = GradeItem(name, weight, AssessmentStatus.fromName(status), score, provisional, isExam)

/** A weekly lesson. Times are wall-clock minutes after midnight, in whatever time zone the phone is in. */
@Entity(
    tableName = "lessons",
    foreignKeys = [ForeignKey(entity = Course::class, parentColumns = ["id"], childColumns = ["courseId"], onDelete = ForeignKey.SET_NULL)],
    indices = [Index("courseId")],
)
data class Lesson(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val courseId: Long? = null,
    val title: String,
    /** ISO day of the week: Monday = 1 … Sunday = 7. */
    val weekday: Int,
    val startMinutes: Int,
    val endMinutes: Int,
    val place: String = "",
    val archived: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
)

/** The answer to "Are you at the lesson?" for one day: DONE or MISSED. No row means pending. */
@Entity(
    tableName = "lesson_marks",
    foreignKeys = [ForeignKey(entity = Lesson::class, parentColumns = ["id"], childColumns = ["lessonId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index(value = ["lessonId", "epochDay"], unique = true)],
)
data class LessonMark(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val lessonId: Long,
    val epochDay: Long,
    val status: String,
    val createdAt: Long = System.currentTimeMillis(),
)

/** Time studied for a course. [endMillis] is null while the timer runs, so a killed app loses nothing. */
@Entity(
    tableName = "study_sessions",
    foreignKeys = [ForeignKey(entity = Course::class, parentColumns = ["id"], childColumns = ["courseId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("courseId"), Index("epochDay")],
)
data class StudySession(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val courseId: Long,
    val startMillis: Long,
    val endMillis: Long? = null,
    /** The local day it started on, so hours land on the day you studied even after a time zone change. */
    val epochDay: Long,
)

/**
 * The one subject and topic to study on a day (app 2.2.0). One row per day; choosing again replaces it.
 * [doneAt] is null until it is ticked.
 */
@Entity(
    tableName = "study_picks",
    foreignKeys = [ForeignKey(entity = Course::class, parentColumns = ["id"], childColumns = ["courseId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index(value = ["epochDay"], unique = true), Index("courseId")],
)
data class StudyPick(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val epochDay: Long,
    val courseId: Long,
    val topic: String,
    val doneAt: Long? = null,
)

/**
 * A daily or long-term goal. Progress is always computed from courses and targets, never typed in.
 * [threshold] is in hundredths (grades: 8 = 800; percentages: 80% = 8000 basis points; hours: 10 h = 1000).
 */
@Entity(tableName = "goals")
data class GoalEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    /** DAILY or LONG. */
    val horizon: String,
    val type: String,
    val threshold: Int = 0,
    val courseId: Long? = null,
    val targetId: Long? = null,
    val startDay: Long,
    val endDay: Long? = null,
    val sortOrder: Int = 0,
    val archived: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
)

@Dao
interface AcademicDao {
    @Query("SELECT * FROM courses ORDER BY sortOrder, createdAt")
    fun observeCourses(): Flow<List<Course>>

    @Query("SELECT * FROM assessments ORDER BY courseId, sortOrder, id")
    fun observeAssessments(): Flow<List<Assessment>>

    @Query("SELECT * FROM lessons ORDER BY weekday, startMinutes")
    fun observeLessons(): Flow<List<Lesson>>

    @Query("SELECT * FROM lesson_marks")
    fun observeLessonMarks(): Flow<List<LessonMark>>

    @Query("SELECT * FROM study_sessions ORDER BY startMillis DESC")
    fun observeStudy(): Flow<List<StudySession>>

    @Query("SELECT * FROM study_picks ORDER BY epochDay DESC")
    fun observePicks(): Flow<List<StudyPick>>

    @Query("SELECT * FROM goals ORDER BY sortOrder, createdAt")
    fun observeGoals(): Flow<List<GoalEntity>>

    @Query("SELECT * FROM courses") suspend fun courses(): List<Course>
    @Query("SELECT * FROM assessments") suspend fun assessments(): List<Assessment>
    @Query("SELECT * FROM assessments WHERE courseId = :courseId ORDER BY sortOrder, id") suspend fun assessments(courseId: Long): List<Assessment>
    @Query("SELECT * FROM lessons") suspend fun lessons(): List<Lesson>
    @Query("SELECT * FROM lesson_marks") suspend fun lessonMarks(): List<LessonMark>
    @Query("SELECT * FROM study_sessions") suspend fun studySessions(): List<StudySession>
    @Query("SELECT * FROM goals") suspend fun goals(): List<GoalEntity>
    @Query("SELECT * FROM lessons WHERE id = :id") suspend fun lesson(id: Long): Lesson?
    @Query("SELECT * FROM study_sessions WHERE endMillis IS NULL LIMIT 1") suspend fun runningSession(): StudySession?

    @Insert suspend fun insert(course: Course): Long
    @Update suspend fun update(course: Course)
    @Query("DELETE FROM courses WHERE id = :id") suspend fun deleteCourse(id: Long)

    @Insert suspend fun insert(assessment: Assessment): Long
    @Insert suspend fun insertAssessments(assessments: List<Assessment>)
    @Update suspend fun update(assessment: Assessment)
    @Update suspend fun updateAssessments(assessments: List<Assessment>)
    @Query("DELETE FROM assessments WHERE id = :id") suspend fun deleteAssessment(id: Long)

    @Insert suspend fun insert(lesson: Lesson): Long
    @Update suspend fun update(lesson: Lesson)
    @Query("DELETE FROM lessons WHERE id = :id") suspend fun deleteLesson(id: Long)

    /** One answer per lesson per day; answering again replaces it. */
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putMark(mark: LessonMark): Long
    @Query("DELETE FROM lesson_marks WHERE lessonId = :lessonId AND epochDay = :day") suspend fun clearMark(lessonId: Long, day: Long)

    @Insert suspend fun insert(session: StudySession): Long
    @Update suspend fun update(session: StudySession)
    @Query("DELETE FROM study_sessions WHERE id = :id") suspend fun deleteSession(id: Long)

    @Query("SELECT * FROM study_picks") suspend fun picks(): List<StudyPick>
    @Query("SELECT * FROM study_picks WHERE epochDay = :day") suspend fun pick(day: Long): StudyPick?
    /** One pick per day: choosing again replaces it. */
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putPick(pick: StudyPick): Long
    /** Fresh start: study time, lesson answers and study picks go; courses, grades and goals stay. */
    @Query("DELETE FROM study_sessions") suspend fun deleteAllSessions()
    @Query("DELETE FROM lesson_marks") suspend fun deleteAllMarks()
    @Query("DELETE FROM study_picks") suspend fun deleteAllPicks()

    @Query("DELETE FROM study_picks WHERE epochDay = :day") suspend fun clearPick(day: Long)

    @Insert suspend fun insert(goal: GoalEntity): Long
    @Update suspend fun update(goal: GoalEntity)
    @Query("DELETE FROM goals WHERE id = :id") suspend fun deleteGoal(id: Long)

    /** Adds a course with its grading table, as confirmed after a paste import. */
    @Transaction
    suspend fun insertCourse(course: Course, assessments: List<Assessment>): Long {
        val id = insert(course)
        insertAssessments(assessments.mapIndexed { i, a -> a.copy(id = 0, courseId = id, sortOrder = i) })
        return id
    }
}
