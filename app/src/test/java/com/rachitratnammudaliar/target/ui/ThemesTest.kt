package com.rachitratnammudaliar.target.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.rachitratnammudaliar.target.data.Entry
import com.rachitratnammudaliar.target.data.Habit
import com.rachitratnammudaliar.target.ui.theme.ThemeMode
import com.rachitratnammudaliar.target.ui.theme.Tokens
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class ThemesTest {
    private fun ratio(a: Color, b: Color): Double {
        val hi = maxOf(a.luminance(), b.luminance()).toDouble()
        val lo = minOf(a.luminance(), b.luminance()).toDouble()
        return (hi + 0.05) / (lo + 0.05)
    }

    @Test
    fun atLeastFiveNewThemesAndOldNamesStayTheSame() {
        val names = ThemeMode.entries.map { it.name }
        assertTrue(names.containsAll(listOf("DARK", "LIGHT", "SYSTEM")))
        assertTrue(ThemeMode.entries.count { it.tokens != null } - 2 >= 5)
        assertEquals(names.size, names.distinct().size)
        assertEquals(ThemeMode.entries.size, ThemeMode.entries.map { it.label }.distinct().size)
    }

    @Test
    fun everyThemeIsReadable() {
        ThemeMode.entries.mapNotNull { m -> m.tokens?.let { m to it } }.forEach { (m, t: Tokens) ->
            val n = m.name
            assertTrue("$n ink on background", ratio(t.ink, t.bg) >= 4.5)
            assertTrue("$n ink on card", ratio(t.ink, t.card) >= 4.5)
            assertTrue("$n muted on card", ratio(t.muted, t.card) >= 4.5)
            assertTrue("$n text on accent", ratio(t.onAccent, t.accent) >= 4.5)
            assertTrue("$n accent on card", ratio(t.accent, t.card) >= 3.0)
            assertTrue("$n lesson text", ratio(t.lessonInk, t.lessonFrom) >= 4.5 && ratio(t.lessonInk, t.lessonTo) >= 4.5)
            listOf("done" to t.done, "partly" to t.partly, "missed" to t.missed, "rest" to t.rest).forEach { (what, c) ->
                assertTrue("$n $what on card", ratio(c, t.card) >= 3.0)
            }
            // A rest day must not look like a perfect day or a normal bar.
            assertTrue("$n rest differs from done and accent", t.rest != t.done && t.rest != t.accent)
        }
    }

    @Test
    fun aDayWhereEverythingIsSkippedIsARestDay() {
        val today = LocalDate.ofEpochDay(20010)
        val a = Habit(id = 1, name = "Run", startDay = 20000)
        val b = Habit(id = 2, name = "Read", startDay = 20000)
        fun skip(id: Long, day: Long = 20010) = Entry(targetId = id, epochDay = day, type = "SKIP")

        assertTrue(TargetState(listOf(a, b), listOf(skip(1), skip(2))).isRestDay(today, today))
        assertEquals(false, TargetState(listOf(a, b), listOf(skip(1))).isRestDay(today, today))
        assertEquals(false, TargetState(listOf(a, b), emptyList()).isRestDay(today, today))
        assertEquals(false, TargetState(emptyList(), emptyList()).isRestDay(today, today))
        // Tomorrow is never a rest day, and a rest day does not leak to the day before.
        assertEquals(false, TargetState(listOf(a, b), listOf(skip(1, 20011), skip(2, 20011))).isRestDay(today.plusDays(1), today))
        assertEquals(false, TargetState(listOf(a, b), listOf(skip(1), skip(2))).isRestDay(today.minusDays(1), today))
    }
}
