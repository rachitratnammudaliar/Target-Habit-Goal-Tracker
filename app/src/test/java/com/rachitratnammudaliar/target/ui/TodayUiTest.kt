package com.rachitratnammudaliar.target.ui

import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import android.app.Application
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.printToString
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureRoboImage
import com.github.takahirom.roborazzi.captureScreenRoboImage
import com.rachitratnammudaliar.target.data.AppDatabase
import com.rachitratnammudaliar.target.data.DemoData
import com.rachitratnammudaliar.target.data.Entry
import com.rachitratnammudaliar.target.data.Habit
import com.rachitratnammudaliar.target.data.Prefs
import com.rachitratnammudaliar.target.domain.Days
import com.rachitratnammudaliar.target.domain.Kind
import com.rachitratnammudaliar.target.ui.theme.AppTheme
import com.rachitratnammudaliar.target.ui.theme.ThemeMode
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate

/** Today, driven like a person would: taps on the circle and the row, on a fresh in-memory database. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class TodayUiTest {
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

    private fun show(theme: ThemeMode = ThemeMode.DARK) {
        val vm = TargetViewModel(app)
        compose.setContent { AppTheme(theme) { AppRoot(vm = vm) } }
        compose.waitForIdle()
    }

    private fun selectedTabs(): String = listOf("Focus", "Today", "Week", "Scores").joinToString { n ->
        n + "=" + compose.onAllNodesWithText(n).fetchSemanticsNodes().map { it.config.getOrNull(SemanticsProperties.Selected) }
    }

    private fun gym(start: LocalDate = today) = runBlocking {
        db.dao().insert(Habit(name = "Gym", emoji = "🏋️", kind = Kind.CHECK.name, days = Days.ALL, startDay = start.toEpochDay()))
    }

    private fun types(id: Long, day: LocalDate = today) = runBlocking { db.dao().logs().filter { it.targetId == id && it.epochDay == day.toEpochDay() }.map { it.type }.sorted() }

    /** Waits for the database to catch up, running the main looper so view-model coroutines finish. */
    private fun eventually(what: String, check: () -> Boolean) {
        repeat(200) {
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
            compose.waitForIdle()
            if (check()) return
            Thread.sleep(25)
        }
        throw AssertionError("Timed out waiting for $what")
    }

    /** Finished targets sit below the ones still to do, so scroll to a row before looking for it. */
    private fun scrollTo(text: String) {
        compose.onNode(androidx.compose.ui.test.hasScrollAction()).performScrollToNode(androidx.compose.ui.test.hasText(text, substring = true))
    }

    private fun waitFor(text: String) = compose.waitUntil(5_000) { compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty() }

    @Test
    fun oneTapMarksDoneAndTappingAgainUndoes() {
        val id = gym()
        show()
        compose.onNodeWithContentDescription("Mark Gym done").performClick()
        eventually("Done") { types(id) == listOf("DONE") }
        compose.onNodeWithContentDescription("Undo done for Gym").performClick()
        eventually("undone, got ${'$'}{types(id)}") { types(id).isEmpty() }
    }

    @Test
    fun rowTextOpensPartlyMissedSkip() {
        val id = gym()
        show()
        compose.onNodeWithText("🏋️  Gym").performClick()
        compose.onNodeWithText("Partly done").assertIsDisplayed()
        compose.onNodeWithText("Skip this day").assertIsDisplayed()
        compose.onNodeWithText("Missed").performClick()
        eventually("Missed") { types(id) == listOf("MISSED") }
    }

    @Test
    fun perfectDayWhenEveryTargetIsDone() {
        val id = gym()
        runBlocking { db.dao().insert(Entry(targetId = id, epochDay = today.toEpochDay(), type = "DONE")) }
        show()
        waitFor("Perfect day")
        compose.onNodeWithContentDescription("1 of 1 done, perfect day").assertIsDisplayed()
    }

    @Test
    fun toMarkTrayListsUnmarkedPastDays() {
        val id = gym(start = today.minusDays(3))
        runBlocking { db.dao().insert(Entry(targetId = id, epochDay = today.minusDays(2).toEpochDay(), type = "DONE")) }
        show()
        waitFor("2 to mark")
        compose.onNodeWithText("2 to mark").performClick()
        // Marking yesterday from the tray with one tap.
        compose.onAllNodesWithText("Yesterday", substring = true).fetchSemanticsNodes().let { assertEquals(true, it.isNotEmpty()) }
    }

    @Test
    fun screenshotsDarkAndLight() {
        runBlocking { DemoData.seed(db, today) }
        show(ThemeMode.DARK)
        scrollTo("Wake up")
        compose.onRoot().captureRoboImage("build/screenshots/today-dark.png")
    }

    @Test
    fun screenshotLight() {
        runBlocking { DemoData.seed(db, today) }
        show(ThemeMode.LIGHT)
        scrollTo("Wake up")
        compose.onRoot().captureRoboImage("build/screenshots/today-light.png")
    }

    @OptIn(ExperimentalRoborazziApi::class)
    @Test
    fun screenshotSheetAndTray() {
        runBlocking { DemoData.seed(db, today) }
        show(ThemeMode.DARK)
        // The tray sits lower after the lesson has passed (the lesson card asks a question), so scroll to it.
        compose.waitForIdle()
        println("DEBUG-A " + selectedTabs())
        scrollTo("to mark")
        println("DEBUG-B " + selectedTabs() + " tray at " + compose.onAllNodesWithText("to mark", substring = true).fetchSemanticsNodes().map { it.boundsInRoot })
        compose.onNodeWithText("to mark", substring = true).performClick()
        compose.waitForIdle()
        println("DEBUG-C " + selectedTabs())
        compose.onRoot().captureRoboImage("build/screenshots/today-tray.png")
        scrollTo("Run")
        println("DEBUG-D " + selectedTabs())
        try { compose.onAllNodesWithText("🏃  Run")[0].performClick() } catch (e: AssertionError) {
            println("DEBUG-TREE " + compose.onRoot().printToString(maxDepth = 40)); throw e
        }
        compose.waitForIdle()
        captureScreenRoboImage("build/screenshots/status-sheet.png")
    }

    @Test
    fun screenshotPerfectDay() {
        val id = gym()
        runBlocking { db.dao().insert(Entry(targetId = id, epochDay = today.toEpochDay(), type = "DONE")) }
        show()
        waitFor("Perfect day")
        compose.onRoot().captureRoboImage("build/screenshots/perfect-day.png")
    }
}
