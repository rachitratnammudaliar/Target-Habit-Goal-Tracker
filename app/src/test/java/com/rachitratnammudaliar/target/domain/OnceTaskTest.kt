package com.rachitratnammudaliar.target.domain

import com.rachitratnammudaliar.target.backup.Backup
import com.rachitratnammudaliar.target.data.Habit
import com.rachitratnammudaliar.target.data.goal
import com.rachitratnammudaliar.target.ui.scheduleLabel
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class OnceTaskTest {
    private val task = Habit(id = 1, name = "Print the lab report", startDay = 20010, schedule = "CUSTOM", everyDays = Goals.ONCE_EVERY)

    @Test
    fun aOneOffTaskIsDueOnItsDayOnly() {
        val g = task.goal()
        val today = LocalDate.ofEpochDay(20009)
        assertEquals(Status.OFF, DayRules.state(g, emptyList(), LocalDate.ofEpochDay(20009), today).status)
        assertEquals(Status.PENDING, DayRules.state(g, emptyList(), LocalDate.ofEpochDay(20010), today).status)
        assertEquals(Status.OFF, DayRules.state(g, emptyList(), LocalDate.ofEpochDay(20011), today).status)
        assertEquals(Status.OFF, DayRules.state(g, emptyList(), LocalDate.ofEpochDay(20040), today).status)
    }

    @Test
    fun itIsLabelledAndSurvivesABackup() {
        assertEquals("Only once", scheduleLabel(task))
        val back = Backup.decode(Backup.encode(Backup.Contents(targets = listOf(task), entries = emptyList()))).targets.single()
        assertEquals(Goals.ONCE_EVERY, back.everyDays)
        assertEquals(20010L, back.startDay)
    }
}
