package com.rachitratnammudaliar.target.ui

import android.app.Application
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performTextInput
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureRoboImage
import com.github.takahirom.roborazzi.captureScreenRoboImage
import com.rachitratnammudaliar.target.data.AppDatabase
import com.rachitratnammudaliar.target.data.Assessment
import com.rachitratnammudaliar.target.data.Course
import com.rachitratnammudaliar.target.data.DemoData
import com.rachitratnammudaliar.target.data.GoalEntity
import com.rachitratnammudaliar.target.data.Lesson
import com.rachitratnammudaliar.target.data.Prefs
import com.rachitratnammudaliar.target.data.StudySession
import com.rachitratnammudaliar.target.ui.theme.AppTheme
import com.rachitratnammudaliar.target.ui.theme.ThemeMode
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import java.time.LocalTime

/** Courses, paste import, exam focus, Goals, Week and the review, driven by taps, with screenshots. */
@OptIn(ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class ScreensUiTest {
    @get:Rule val compose = createComposeRule()
    private val app: Application = ApplicationProvider.getApplicationContext()
    private lateinit var db: AppDatabase
    private val today = LocalDate.now()

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(app, AppDatabase::class.java).allowMainThreadQueries().build()
        AppDatabase.useForTests(db)
        Prefs.resetForTests(app, rulesFrom = today.minusDays(30))
    }

    // The database isn't closed after each test: the screen's view model may still be reading it for a
    // moment, and an in-memory database is simply dropped. The app itself never closes its database.

    private fun show(start: String = "today") {
        val vm = TargetViewModel(app)
        compose.setContent { AppTheme(ThemeMode.DARK) { AppRoot(startScreen = start, vm = vm) } }
        compose.waitForIdle()
    }

    private fun eventually(what: String, check: () -> Boolean) {
        repeat(200) {
            shadowOf(android.os.Looper.getMainLooper()).idle()
            compose.waitForIdle()
            if (check()) return
            Thread.sleep(25)
        }
        throw AssertionError("Timed out waiting for $what")
    }

    private fun waitFor(text: String) = eventually(text) { compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty() }

    private fun programming(examGraded: Boolean = false, allButExam: Boolean = false) = runBlocking {
        db.academic().insertCourse(
            Course(name = "Programming", semester = "Autumn 2026"),
            listOf(
                Assessment(courseId = 0, name = "As1", details = "Operators, Expressions", weight = 500, status = "GRADED", score = 900, deadlineDay = today.minusDays(20).toEpochDay()),
                Assessment(courseId = 0, name = "As2", details = "Loops", weight = 1000, status = "GRADED", score = 800, provisional = true),
                Assessment(courseId = 0, name = "LW1", details = "Classes", weight = 2500, status = "GRADED", score = 1000, flag = "GREEN", flagNote = "Great feedback"),
                Assessment(courseId = 0, name = "Project", weight = 2000, status = if (allButExam) "GRADED" else "DONE", score = if (allButExam) 850 else null, deadlineDay = today.plusDays(1).toEpochDay()),
                Assessment(courseId = 0, name = "Exam", weight = 4000, isExam = true, status = if (examGraded) "GRADED" else "NOT_STARTED", score = if (examGraded) 700 else null),
            ),
        )
    }

    @Test
    fun coursesListAndSemesterAverage() {
        programming()
        runBlocking { db.academic().insertCourse(Course(name = "Maths"), listOf(Assessment(courseId = 0, name = "Test", weight = 5000, status = "GRADED", score = 750), Assessment(courseId = 0, name = "Exam", weight = 5000, isExam = true))) }
        show("courses")
        waitFor("Semester average")
        // Programming: 3.75 over 40% = 9.375 so far; Maths 7.5 so far: (9.375 + 7.5) / 2 = 8.4375 → 8.44.
        compose.onNodeWithText("8.44").assertIsDisplayed()
        compose.onNodeWithText("Provisional: some grades aren't final").assertIsDisplayed()
        compose.onRoot().captureRoboImage("build/screenshots/courses.png")
    }

    @Test
    fun courseDetailShowsWhatYouNeedAndTheWorking() {
        val id = programming()
        show("courses")
        waitFor("Programming")
        compose.onNodeWithText("Programming").performClick()
        waitFor("What you need")
        compose.onNodeWithText("Not reachable now. The best you can still get is 9.75").assertIsDisplayed()
        compose.onNodeWithText("7.09 average on the remaining 60%").assertIsDisplayed()
        compose.onNodeWithText("Show the working").performClick()
        waitFor("earned = 9 × 5% + 8 × 10% + 10 × 25% = 3.75")
        compose.onRoot().captureRoboImage("build/screenshots/course-detail.png")
        assertEquals(true, id > 0)
    }

    @Test
    fun examFocusMode() {
        programming(allButExam = true)
        show("courses")
        waitFor("Exam focus")
        compose.onNodeWithText("Programming").performClick()
        waitFor("Focus on the final exam")
        // Earned 3.75 + 1.7 = 5.45 with 40% left: for 8, (8 − 5.45) ÷ 0.4 = 6.375 → 6.38.
        compose.onNodeWithText("6.38 on the exam").assertIsDisplayed()
        compose.onRoot().captureRoboImage("build/screenshots/exam-focus.png")
    }

    @Test
    fun pasteImportBuildsTheTableAfterConfirming() {
        show("courses")
        waitFor("Paste from Moodle")
        compose.onNodeWithText("Paste from Moodle").performClick()
        waitFor("Course name")
        compose.onNodeWithText("Course name").performTextInput("Databases")
        compose.onNodeWithText("Evaluation System text").performTextInput("Evaluation System\nAs1 Operators, Expressions (5%) 3 week\nLW1 SQL (55%) 6 week\nExam (40%)")
        waitFor("3 rows")
        compose.onRoot().captureRoboImage("build/screenshots/paste-import.png")
        assertEquals(0, runBlocking { db.academic().courses().size })
        compose.onNodeWithText("Create the course with 3 rows").performClick()
        eventually("the course") { runBlocking { db.academic().courses().size == 1 } }
        val rows = runBlocking { db.academic().assessments() }
        assertEquals(listOf("As1" to 500, "LW1" to 5500, "Exam" to 4000), rows.map { it.name to it.weight })
        assertEquals(listOf(false, false, true), rows.map { it.isExam })
    }

    @Test
    fun scaleWeightsTo100() {
        runBlocking { db.academic().insertCourse(Course(name = "Law"), listOf(Assessment(courseId = 0, name = "A", weight = 3000), Assessment(courseId = 0, name = "B", weight = 3000))) }
        show("courses")
        waitFor("Law")
        compose.onNodeWithText("Law").performClick()
        waitFor("Weights total 60%")
        compose.onNodeWithText("Scale to 100%").performClick()
        eventually("weights") { runBlocking { db.academic().assessments().map { it.weight } == listOf(5000, 5000) } }
    }

    @Test
    fun goalsAreComputed() {
        programming()
        runBlocking {
            db.academic().insert(GoalEntity(title = "Semester average 9 or higher", horizon = "LONG", type = "SEMESTER_AVERAGE", threshold = 900, startDay = today.toEpochDay()))
            db.academic().insert(GoalEntity(title = "Every target done today", horizon = "DAILY", type = "PERFECT_DAY", startDay = today.toEpochDay()))
        }
        show("goals")
        waitFor("Semester average 9 or higher")
        compose.onNodeWithText("9.38 of 9 · provisional").assertIsDisplayed()
        compose.onRoot().captureRoboImage("build/screenshots/goals.png")
    }

    @Test
    fun addSheet() {
        show("today")
        compose.onNodeWithContentDescription("Add").performClick()
        waitFor("Course from Moodle")
        captureScreenRoboImage("build/screenshots/add-sheet.png")
    }

    @Test
    fun weekAndReview() {
        runBlocking {
            DemoData.seed(db, today)
            val c = db.academic().insertCourse(Course(name = "Programming"), emptyList())
            val start = today.atTime(9, 0).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
            db.academic().insert(StudySession(courseId = c, startMillis = start - 86_400_000L, endMillis = start - 86_400_000L + 90 * 60_000L, epochDay = today.minusDays(1).toEpochDay()))
        }
        show("week")
        waitFor("Targets done per day")
        compose.onRoot().captureRoboImage("build/screenshots/week.png")
        compose.onNodeWithText("Sunday review").performClick()
        waitFor("One change for next week")
        compose.onRoot().captureRoboImage("build/screenshots/review.png")
    }

    @Test
    fun lessonPromptYes() {
        val now = LocalTime.now()
        val start = (now.hour * 60 + now.minute - 5).coerceAtLeast(0)
        val id = runBlocking { db.academic().insert(Lesson(title = "Programming lecture", weekday = today.dayOfWeek.value, startMinutes = start, endMinutes = (start + 90).coerceAtMost(1439), place = "A-101")) }
        show("today")
        waitFor("Are you at the lesson?")
        compose.onRoot().captureRoboImage("build/screenshots/lesson-card.png")
        compose.onNodeWithText("Yes").performClick()
        eventually("the answer") { runBlocking { db.academic().lessonMarks().singleOrNull()?.let { it.lessonId == id && it.status == "DONE" } == true } }
    }

    @Test
    fun timetableAndReliability() {
        runBlocking { db.academic().insert(Lesson(title = "Programming lecture", weekday = 1, startMinutes = 510, endMinutes = 600, place = "A-101")) }
        show("timetable")
        waitFor("Monday")
        compose.onRoot().captureRoboImage("build/screenshots/timetable.png")
    }

    @Test
    fun reliabilityCheck() {
        show("reliability")
        waitFor("Battery")
        compose.onRoot().captureRoboImage("build/screenshots/reliability.png")
    }

    /** The largest text size Android offers (200%): nothing should be cut off or overlap. */
    @Test
    fun largeTextToday() {
        org.robolectric.RuntimeEnvironment.setFontScale(2.0f)
        runBlocking { DemoData.seed(db, today) }
        show("today")
        waitFor("to go")
        compose.onRoot().captureRoboImage("build/screenshots/today-large-text.png")
        compose.onNode(androidx.compose.ui.test.hasScrollAction()).performScrollToNode(hasText("Wake up", substring = true))
        compose.onRoot().captureRoboImage("build/screenshots/today-large-text-rows.png")
    }

    @Test
    fun largeTextCourse() {
        org.robolectric.RuntimeEnvironment.setFontScale(2.0f)
        programming()
        show("courses")
        waitFor("Programming")
        compose.onNodeWithText("Programming").performClick()
        waitFor("What you need")
        compose.onRoot().captureRoboImage("build/screenshots/course-large-text.png")
    }
}
