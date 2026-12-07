package com.rachitratnammudaliar.target.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class QuotesTest {
    @Test fun theLineChangesEveryDayAndStaysTheSameAllDay() {
        val day = LocalDate.of(2026, 12, 7)
        assertEquals(Quotes.forDay(day), Quotes.forDay(day))
        (0L until Quotes.all.size.toLong()).forEach { n -> assertNotEquals(Quotes.forDay(day.plusDays(n)), Quotes.forDay(day.plusDays(n + 1))) }
    }

    @Test fun linesAreShortAndDistinct() {
        assertEquals(Quotes.all.size, Quotes.all.toSet().size)
        assertTrue(Quotes.all.all { it.length in 10..90 })
    }

    @Test fun datesBeforeTheEpochStillWork() {
        assertTrue(Quotes.forDay(LocalDate.of(1960, 1, 1)).isNotEmpty())
    }
}
