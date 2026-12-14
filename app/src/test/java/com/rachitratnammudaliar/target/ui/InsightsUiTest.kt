package com.rachitratnammudaliar.target.ui

import android.app.Application
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.rachitratnammudaliar.target.data.AppDatabase
import com.rachitratnammudaliar.target.data.Prefs
import com.rachitratnammudaliar.target.ui.theme.AppTheme
import com.rachitratnammudaliar.target.ui.theme.ThemeMode
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate

/** The Target 3.0 screens: Focus with its set-up card and Insights with its ranges, on an empty database. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class InsightsUiTest {
    @get:Rule val compose = createComposeRule()

    private val app: Application = ApplicationProvider.getApplicationContext()
    private val today = LocalDate.now()

    @Before
    fun setUp() {
        val db = Room.inMemoryDatabaseBuilder(app, AppDatabase::class.java).allowMainThreadQueries().build()
        AppDatabase.useForTests(db)
        Prefs.resetForTests(app, rulesFrom = today.minusDays(30))
    }

    private fun show(start: String) {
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

    private fun has(text: String) = compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()

    @Test
    fun focusOffersTheStartingTargetsOnAnEmptyPhone() {
        show("focus")
        eventually("the set-up card") { has("Add my targets") }
        compose.onNodeWithText("Add my targets").assertIsDisplayed()
        assertTrue(has("Score") || has("Nothing due"))
    }

    @Test
    fun addingTheStartingTargetsFillsTheAreas() {
        show("focus")
        eventually("the set-up card") { has("Add my targets") }
        compose.onNodeWithText("Add my targets").performClick()
        eventually("the areas") { has("Body") && has("Routine") }
    }

    @Test
    fun insightsShowsTheLifeScoreAndEveryRange() {
        show("insights")
        eventually("the life score") { has("Life score") }
        assertTrue(has("How each area is scored"))
        for (label in listOf("Today", "Week", "Custom", "Charts")) assertTrue("missing $label", has(label))
        compose.onNodeWithText("Custom").performClick()
        eventually("the custom ranges") { has("30 days") }
        compose.onNodeWithText("Week").performClick()
        eventually("the week range") { has("Last 7 days") }
    }

    @Test
    fun theChartsChipShowsTheOlderWeekGraphs() {
        show("week")
        eventually("the week graphs") { has("Targets done per day") }
    }
}
