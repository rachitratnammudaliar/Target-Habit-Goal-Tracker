package com.rachitratnammudaliar.target.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset

/** Wall-clock times across time zones and the EU clock changes. */
class PlannerTest {
    private val vilnius = ZoneId.of("Europe/Vilnius")
    private val london = ZoneId.of("Europe/London")
    private val wake = TargetSlot(1, Days.ALL, LocalDate.of(2026, 1, 1), { 7 * 60 })
    private val none = NotifySettings(deadlinesOn = false, backupOn = false)

    private fun local(i: java.time.Instant, zone: ZoneId) = LocalDateTime.ofInstant(i, zone)

    @Test
    fun sameWallClockAfterATimeZoneChange() {
        // Monday 2 Nov 2026, 06:00 in Vilnius: next "07:00" is 07:00 Vilnius = 05:00 UTC.
        val now = LocalDateTime.of(2026, 11, 2, 6, 0).atZone(vilnius).toInstant()
        val inVilnius = Planner.upcoming(now, vilnius, listOf(wake), emptyList(), emptyList(), none).first()
        assertEquals(LocalDateTime.of(2026, 11, 2, 7, 0), local(inVilnius.second, vilnius))
        assertEquals(LocalDateTime.of(2026, 11, 2, 5, 0), local(inVilnius.second, ZoneOffset.UTC))
        // Same moment, phone now set to London (04:00 there): next "07:00" is 07:00 London = 07:00 UTC.
        val inLondon = Planner.upcoming(now, london, listOf(wake), emptyList(), emptyList(), none).first()
        assertEquals(LocalDateTime.of(2026, 11, 2, 7, 0), local(inLondon.second, london))
        assertEquals(LocalDateTime.of(2026, 11, 2, 7, 0), local(inLondon.second, ZoneOffset.UTC))
        assertEquals(LocalDate.of(2026, 11, 2), inLondon.first.day)
    }

    @Test
    fun aDailyTimeStaysPutAcrossTheSpringChange() {
        // EU summer time starts Sunday 29 March 2026: 07:00 stays 07:00, so that day is 23 hours after the last.
        val now = LocalDateTime.of(2026, 3, 28, 8, 0).atZone(vilnius).toInstant()
        val list = Planner.upcoming(now, vilnius, listOf(wake), emptyList(), emptyList(), none, days = 3).map { it.second }
        assertEquals(listOf(29, 30), list.map { local(it, vilnius).dayOfMonth })
        list.forEach { assertEquals(7, local(it, vilnius).hour) }
        val before = Planner.instant(LocalDate.of(2026, 3, 28), 420, vilnius)
        assertEquals(Duration.ofHours(23), Duration.between(before, list[0]))
    }

    @Test
    fun aTimeInTheSpringGapMovesLaterByAnHour() {
        // London: 01:00 → 02:00 on 29 March 2026, so 01:30 doesn't exist; it fires at 02:30.
        val i = Planner.instant(LocalDate.of(2026, 3, 29), 90, london)
        assertEquals(LocalDateTime.of(2026, 3, 29, 2, 30), local(i, london))
        // Vilnius: 03:00 → 04:00, so 03:30 fires at 04:30.
        assertEquals(LocalDateTime.of(2026, 3, 29, 4, 30), local(Planner.instant(LocalDate.of(2026, 3, 29), 210, vilnius), vilnius))
    }

    @Test
    fun aTimeInTheAutumnOverlapFiresOnce() {
        // Vilnius: 04:00 → 03:00 on 25 October 2026, so 03:30 happens twice. One event, at the first.
        val lesson = LessonSlot(5, weekday = 7, startMinutes = 210) // Sunday
        val now = LocalDateTime.of(2026, 10, 25, 0, 0).atZone(vilnius).toInstant()
        val events = Planner.upcoming(now, vilnius, emptyList(), listOf(lesson), emptyList(), none, days = 1)
        assertEquals(1, events.size)
        assertEquals(LocalDateTime.of(2026, 10, 25, 0, 30), local(events.single().second, ZoneOffset.UTC)) // 03:30 EEST
        // The next event after it is next Sunday, not the second 03:30.
        val next = Planner.upcoming(events.single().second, vilnius, emptyList(), listOf(lesson), emptyList(), none, days = 8)
        assertEquals(LocalDate.of(2026, 11, 1), next.first().first.day)
    }

    @Test
    fun aDailyTimeStaysPutAcrossTheAutumnChange() {
        val now = LocalDateTime.of(2026, 10, 24, 8, 0).atZone(london).toInstant()
        val list = Planner.upcoming(now, london, listOf(wake), emptyList(), emptyList(), none, days = 3).map { it.second }
        list.forEach { assertEquals(7, local(it, london).hour) }
        assertEquals(Duration.ofHours(25), Duration.between(Planner.instant(LocalDate.of(2026, 10, 24), 420, london), list[0]))
    }

    @Test
    fun scheduleRules() {
        val weekdays = TargetSlot(2, Days.WEEKDAYS, LocalDate.of(2026, 11, 4), { d -> if (d.dayOfWeek.value == 2) 600 else 540 }, pausedOn = { it == LocalDate.of(2026, 11, 5) })
        val now = LocalDateTime.of(2026, 11, 2, 0, 0).atZone(vilnius).toInstant() // Monday
        val days = Planner.upcoming(now, vilnius, listOf(weekdays), emptyList(), emptyList(), none, days = 9).map { it.first.day.dayOfMonth to it.first.minutes }
        // Starts Wednesday 4th, paused Thursday 5th, no weekend, Tuesday 10th has its own time.
        assertEquals(listOf(4 to 540, 6 to 540, 9 to 540, 10 to 600), days)
    }

    @Test
    fun deadlinesSummaryAndBackup() {
        val s = NotifySettings(summaryOn = true)
        val events = Planner.eventsOn(LocalDate.of(2026, 12, 1), emptyList(), emptyList(), listOf(DeadlineSlot(9, LocalDate.of(2026, 12, 2))), s)
        assertEquals(setOf(EventKind.DEADLINE, EventKind.SUMMARY, EventKind.BACKUP), events.map { it.kind }.toSet())
        // A deadline reminder is for the deadline day, but comes the evening before.
        assertEquals(LocalDate.of(2026, 12, 2), events.first { it.kind == EventKind.DEADLINE }.day)
        assertTrue(Planner.eventsOn(LocalDate.of(2026, 12, 2), emptyList(), emptyList(), listOf(DeadlineSlot(9, LocalDate.of(2026, 12, 2))), NotifySettings(backupOn = false)).isEmpty())
    }

    @Test
    fun quietHoursAndTheDailyCap() {
        val s = NotifySettings(quietStart = 22 * 60 + 30, quietEnd = 7 * 60, dailyCap = 3)
        assertTrue(Planner.quiet(23 * 60, s))
        assertTrue(Planner.quiet(6 * 60 + 59, s))
        assertFalse(Planner.quiet(7 * 60, s))
        assertFalse(Planner.quiet(22 * 60 + 29, s))
        assertTrue(Planner.quiet(13 * 60, NotifySettings(quietStart = 12 * 60, quietEnd = 14 * 60)))
        assertFalse(Planner.quiet(3 * 60, NotifySettings(quietStart = -1)))
        assertEquals(Planner.Decision.SEND, Planner.decide(8 * 60, 2, s))
        assertEquals(Planner.Decision.CAPPED, Planner.decide(8 * 60, 3, s))
        assertEquals(Planner.Decision.QUIET, Planner.decide(23 * 60, 0, s))
    }

    @Test
    fun everyThreeDaysRemindsOnlyOnItsDays() {
        val start = LocalDate.of(2026, 11, 29)
        val shower = TargetSlot(3, Days.ALL, start, { 20 * 60 }, everyDays = 3)
        val s = NotifySettings(deadlinesOn = false, backupOn = false)
        val days = (0..6).map { start.plusDays(it.toLong()) }.filter { d -> Planner.eventsOn(d, listOf(shower), emptyList(), emptyList(), s).isNotEmpty() }
        assertEquals(listOf(start, start.plusDays(3), start.plusDays(6)), days)
    }

    @Test
    fun aTimeAfterMidnightHappensTheNextMorning() {
        val zone = ZoneId.of("Europe/Vilnius")
        assertEquals(java.time.ZonedDateTime.of(2026, 11, 29, 2, 0, 0, 0, zone).toInstant(), Planner.instant(LocalDate.of(2026, 11, 28), 26 * 60, zone))
        assertEquals(java.time.ZonedDateTime.of(2026, 11, 28, 23, 45, 0, 0, zone).toInstant(), Planner.instant(LocalDate.of(2026, 11, 28), 23 * 60 + 45, zone))
    }
}
