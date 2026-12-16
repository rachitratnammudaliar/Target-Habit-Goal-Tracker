package com.rachitratnammudaliar.target.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class LookTest {
    @Test fun widgetLookRoundTripsAndDefaults() {
        val w = WidgetLook(darkness = 40, showCount = false, showSkip = false, capsuleTop = CapsuleLine.STUDY, capsuleBottom = CapsuleLine.CLASS)
        assertEquals(w, WidgetLook.decode(w.encode()))
        assertEquals(WidgetLook(), WidgetLook.decode(""))
        assertEquals(100, WidgetLook.decode("darkness=500").darkness)
    }

    @Test fun darknessIsTheAlpha() {
        assertEquals(0, WidgetLook(darkness = 0).alpha)
        assertEquals(255, WidgetLook(darkness = 100).alpha)
        assertEquals(217, WidgetLook(darkness = 85).alpha)
    }

    @Test fun homeLookRoundTrips() {
        val h = HomeLook(cards = listOf("next", "score") + Look.CARDS.drop(2).filter { it != "next" } + "exam", hiddenCards = setOf("rules"), tabs = listOf("TODAY", "FOCUS", "INSIGHTS", "COURSES", "GOALS"), hiddenTabs = setOf("GOALS"), startTab = "TODAY")
        val back = HomeLook.decode(h.encode())
        assertEquals(h.copy(cards = Look.complete(h.cards, Look.CARDS)), back)
        assertEquals(HomeLook(), HomeLook.decode(""))
    }

    @Test fun hiddenCardsAreLeftOutAndNewCardsAppear() {
        val h = HomeLook(cards = listOf("next", "score"), hiddenCards = setOf("usage"))
        assertEquals(listOf("next", "score", "exam", "areas", "hold", "week", "rules"), h.shownCards)
    }

    @Test fun startTabFallsBackToAShownTab() {
        assertEquals("FOCUS", HomeLook().start(focusHome = true))
        assertEquals("TODAY", HomeLook().start(focusHome = false))
        assertEquals("INSIGHTS", HomeLook(startTab = "GOALS", hiddenTabs = setOf("GOALS", "FOCUS")).start(true))
        // Hiding every tab still leaves one.
        assertEquals(listOf("FOCUS"), HomeLook(hiddenTabs = Look.TABS.toSet()).shownTabs)
    }

    @Test fun moveStaysInBounds() {
        val l = listOf("a", "b", "c")
        assertEquals(listOf("b", "a", "c"), Look.move(l, "b", -1))
        assertEquals(l, Look.move(l, "a", -1))
        assertEquals(listOf("a", "c", "b"), Look.move(l, "b", 1))
        assertEquals(l, Look.move(l, "x", 1))
    }
}
