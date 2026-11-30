package com.rachitratnammudaliar.target.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.rachitratnammudaliar.target.domain.GradeItem
import kotlinx.coroutines.flow.Flow

/** Where an assessment stands. Stored by [name]. */
enum class AssessmentStatus(val label: String) {
    NOT_STARTED("Not started"),
    DONE("Done, not marked yet"),
    GRADED("Marked");

    companion object {
        fun fromName(name: String): AssessmentStatus = entries.firstOrNull { it.name == name } ?: NOT_STARTED
    }
}

/** Green: went well. Red: a problem to remember, such as a disagreement with the teacher. */
enum class AssessmentFlag(val label: String) {
    NONE("No flag"),
    GREEN("Green"),
    RED("Red");

    companion object {
        fun fromName(name: String): AssessmentFlag = entries.firstOrNull { it.name == name } ?: NONE
    }
}

/** A subject, such as Algorithms and Data Structures, with its own grading table. */
@Entity(tableName = "courses")
data class Course(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val semester: String = "",
    /** The grade I am aiming for, on the 10-point scale. */
    val targetGrade: Double = 10.0,
    /** The lowest grade I accept. The app shows what is needed to stay above it. */
    val floorGrade: Double = 8.0,
    val sortOrder: Int = 0,
    val archived: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
)

/** One graded piece of work in a course: As1, LW1, SW1, Exam. */
@Entity(
    tableName = "assessments",
    foreignKeys = [ForeignKey(entity = Course::class, parentColumns = ["id"], childColumns = ["courseId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("courseId")],
)
data class Assessment(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val courseId: Long,
    val name: String,
    /** Percent of the course grade. The weights of a course add up to 100. */
    val weight: Double,
    /** The deadline as an epoch day, 0 = none. */
    val deadlineDay: Long = 0,
    val status: String = AssessmentStatus.NOT_STARTED.name,
    /** The mark out of 10, null until it is marked. */
    val score: Double? = null,
    /** A mark the teacher may still change. */
    val provisional: Boolean = false,
    val flag: String = AssessmentFlag.NONE.name,
    val note: String = "",
    val isExam: Boolean = false,
    val sortOrder: Int = 0,
    val createdAt: Long = System.currentTimeMillis(),
)

fun Assessment.statusValue(): AssessmentStatus = AssessmentStatus.fromName(status)
fun Assessment.flagValue(): AssessmentFlag = AssessmentFlag.fromName(flag)
fun Assessment.toGradeItem(): GradeItem = GradeItem(weight = weight, score = score, provisional = provisional, isExam = isExam)

@Dao
interface AcademicDao {
    @Query("SELECT * FROM courses WHERE archived = 0 ORDER BY sortOrder, createdAt")
    fun observeCourses(): Flow<List<Course>>

    @Query("SELECT * FROM assessments ORDER BY courseId, sortOrder, createdAt")
    fun observeAssessments(): Flow<List<Assessment>>

    @Query("SELECT * FROM courses")
    suspend fun courses(): List<Course>

    @Query("SELECT * FROM assessments")
    suspend fun assessments(): List<Assessment>

    @Query("SELECT * FROM courses WHERE id = :id")
    suspend fun course(id: Long): Course?

    @Query("SELECT * FROM assessments WHERE courseId = :courseId ORDER BY sortOrder, createdAt")
    suspend fun assessmentsOf(courseId: Long): List<Assessment>

    @Query("SELECT COALESCE(MAX(sortOrder), 0) FROM courses")
    suspend fun maxCourseSort(): Int

    @Insert
    suspend fun insert(course: Course): Long

    @Update
    suspend fun update(course: Course)

    @Delete
    suspend fun delete(course: Course)

    @Insert
    suspend fun insert(assessment: Assessment): Long

    @Update
    suspend fun update(assessment: Assessment)

    @Delete
    suspend fun delete(assessment: Assessment)

    /** A new course with its whole grading table, for example from the Moodle paste. */
    @Transaction
    suspend fun insertCourseWithAssessments(course: Course, assessments: List<Assessment>): Long {
        val id = insert(course)
        assessments.forEachIndexed { index, a -> insert(a.copy(id = 0, courseId = id, sortOrder = index)) }
        return id
    }
}
