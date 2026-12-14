package com.rachitratnammudaliar.target.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FocusTest {
    @Test
    fun metasRoundTrip() {
        val map = mapOf(3L to TargetMeta(Area.BODY, "Move"), 9L to TargetMeta(Area.PEOPLE, "Parents | Family"))
        val back = Metas.decode(Metas.encode(map))
        assertEquals(2, back.size)
        assertEquals(Area.BODY, back[3L]!!.area)
        assertEquals("Parents   Family", back[9L]!!.group)
        assertTrue(Metas.decode("bad\n1|NOPE|x").isEmpty())
    }

    @Test
    fun startingTargetsCoverEverySixAreas() {
        val areas = DefaultTargets.all.map { it.area }.toSet()
        assertEquals(Area.entries.filter { it != Area.HOLD }.toSet(), areas)
        assertFalse(Area.HOLD in areas)
        assertEquals(DefaultTargets.all.size, DefaultTargets.all.map { it.name }.toSet().size)
    }

    @Test
    fun startingTargetsFollowTheAgreedRules() {
        val byName = DefaultTargets.all.associateBy { it.name }
        // Wake window ends at 08:30 and bed time is 23:30.
        assertEquals(8 * 60 + 30, byName.getValue("Wake up between 07:30 and 08:30").timeMinutes)
        assertEquals(23 * 60 + 30, byName.getValue("In bed by 23:30").timeMinutes)
        // Parents: 40 minutes combined.
        assertEquals(40.0, byName.getValue("Mom and Dad, 40 min").goalValue, 0.0)
        // Study: 4 h goal with a 3 h floor Monday to Thursday, 6 h Friday, 2 h at the weekend.
        val weekday = byName.getValue("Self-study, 4 h (at least 3)")
        assertEquals(4.0, weekday.goalValue, 0.0)
        assertEquals(3.0, weekday.minValue, 0.0)
        assertEquals(15, weekday.days)
        assertEquals(6.0, byName.getValue("Self-study, Friday 6 h").goalValue, 0.0)
        assertEquals(Days.WEEKEND, byName.getValue("Self-study, weekend 2 h").days)
        // Work and outreach: 1 h on weekdays, 2 h at the weekend.
        assertEquals(Days.WEEKDAYS, byName.getValue("Work and outreach, 1 h").days)
        assertEquals(2.0, byName.getValue("Work and outreach, 2 h").goalValue, 0.0)
        // Steps and distance are one combined target.
        assertEquals(HealthSource.MOVEMENT, byName.getValue("12,000 steps or 8 km").health)
        // Time targets carry a time; amounts carry a goal.
        DefaultTargets.all.filter { it.kind == Kind.BY_TIME }.forEach { assertTrue(it.timeMinutes > 0) }
        DefaultTargets.all.filter { it.kind == Kind.AMOUNT }.forEach { assertTrue(it.goalValue > 0 && it.unit.isNotEmpty()) }
    }

    @Test
    fun areaFraction() {
        assertEquals(0f, AreaCount(0, 0).fraction, 0f)
        assertEquals(0.5f, AreaCount(1, 2).fraction, 0f)
    }
}
