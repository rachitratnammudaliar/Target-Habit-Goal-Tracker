package com.rachitratnammudaliar.target.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PasteImportTest {
    @Test
    fun readsMoodleEvaluationSystemRows() {
        val text = """
            Evaluation System
            As1 Operators, Expressions (5%) 3 week
            As2 Loops and arrays (10%) 6 week
            LW1 Classes (15%) 8 week
            Mid-term test (30%) 10 week
            Exam (40%)
        """.trimIndent()
        val r = PasteImport.parse(text)
        assertEquals(listOf("As1", "As2", "LW1", "Mid-term test", "Exam"), r.items.map { it.name })
        assertEquals(listOf("Operators, Expressions", "Loops and arrays", "Classes", "", ""), r.items.map { it.details })
        assertEquals(listOf(500, 1000, 1500, 3000, 4000), r.items.map { it.weight })
        assertEquals(listOf(false, false, false, false, true), r.items.map { it.isExam })
        assertEquals(10000, r.total)
        assertTrue(r.totalOk)
        assertEquals(listOf("Evaluation System"), r.skipped)
    }

    @Test
    fun decimalCommasTabsAndTotalsLine() {
        val text = "LW1\tLab work\t(7,5%)\t2 week\nLW2 Lab work (7.5 %)\nFinal exam (85%)\nTotal (100%)\n\n"
        val r = PasteImport.parse(text)
        assertEquals(listOf("LW1", "LW2", "Final exam"), r.items.map { it.name })
        assertEquals(listOf(750, 750, 8500), r.items.map { it.weight })
        assertTrue(r.items.last().isExam)
        assertEquals(10000, r.total)
        assertTrue(r.skipped.isEmpty())
    }

    @Test
    fun reportsATotalThatIsNot100() {
        val r = PasteImport.parse("As1 Intro (5%)\nExam (40%)")
        assertEquals(4500, r.total)
        assertFalse(r.totalOk)
    }

    @Test
    fun ignoresLinesWithoutAWeight() {
        val r = PasteImport.parse("Course: Programming\nWeek 3\nAs1 Intro (20%)\nnot a row (abc%)")
        assertEquals(1, r.items.size)
        assertEquals(listOf("Course: Programming", "Week 3", "not a row (abc%)"), r.skipped)
    }

    @Test
    fun recognisesExams() {
        val names = listOf("Exam (40%)", "Final exam (40%)", "Egzaminas (40%)", "Examination (40%)", "Exam project (10%)", "Example task (5%)")
        assertEquals(listOf(true, true, true, true, false, false), names.map { PasteImport.parse(it).items.single().isExam })
    }

    @Test
    fun weightWithoutParentheses() {
        val r = PasteImport.parse("PD1 Presentation 20%")
        assertEquals("PD1", r.items.single().name)
        assertEquals("Presentation", r.items.single().details)
        assertEquals(2000, r.items.single().weight)
    }
}
