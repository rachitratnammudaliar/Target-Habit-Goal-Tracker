package com.rachitratnammudaliar.target.domain

import org.junit.Assert.assertTrue
import org.junit.Test

class DaySequenceTest {
    private val wake = DaySequence.rank(true, 8 * 60 + 30, Area.ROUTINE)
    private val bed = DaySequence.rank(true, 23 * 60 + 30, Area.ROUTINE)
    private val prayer = DaySequence.rank(false, 0, Area.FAITH)
    private val steps = DaySequence.rank(false, 0, Area.BODY)
    private val study = DaySequence.rank(false, 0, Area.STUDY)

    @Test fun wakeUpComesFirstAndBedLast() {
        assertTrue(wake < prayer)
        assertTrue(study < bed)
    }

    @Test fun prayerComesBeforeTheRestOfTheDay() {
        assertTrue(prayer < steps)
        assertTrue(steps < study)
    }

    @Test fun afterWakeUpThePrayerIsNextNotBed() {
        val open = listOf(bed, prayer, steps).min()
        assertTrue(open == prayer)
    }
}

class NightPrayerTest {
    @Test fun nightPrayerIsLastBeforeBed() {
        val night = DaySequence.rank(false, 0, Area.FAITH, "Night prayer")
        val bed = DaySequence.rank(true, 23 * 60 + 30, Area.ROUTINE, "In bed by 23:30")
        val people = DaySequence.rank(false, 0, Area.PEOPLE, "Mom and Dad")
        val morning = DaySequence.rank(false, 0, Area.FAITH, "Morning prayer")
        assertTrue(morning < people)
        assertTrue(people < night)
        assertTrue(night < bed)
    }

    @Test fun defaultsHaveBothPrayers() {
        val names = DefaultTargets.all.map { it.name }
        assertTrue("Morning prayer" in names && "Night prayer" in names && "Prayer" !in names)
    }
}
