package com.rachitratnammudaliar.target.domain

// Target 3.3: how the app's home screen and the widgets look, as the person set them in Settings.

/** A line on the small capsule widget. AUTO keeps what it showed before 3.3. */
enum class CapsuleLine(val label: String) {
    AUTO("Automatic"),
    COUNT("Done count"),
    NEXT("Next target"),
    STUDY("Study hours"),
    CLASS("Next class"),
    NONE("Nothing"),
}

/** The widgets: [darkness] 0 (clear glass) to 100 (solid). */
data class WidgetLook(
    val darkness: Int = 85,
    val showCount: Boolean = true,
    /** The ⏭ Skip button on the routine widget. */
    val showSkip: Boolean = true,
    val capsuleTop: CapsuleLine = CapsuleLine.AUTO,
    val capsuleBottom: CapsuleLine = CapsuleLine.AUTO,
) {
    /** The background's alpha, 0–255. */
    val alpha: Int get() = (darkness.coerceIn(0, 100) * 255 + 50) / 100

    fun encode() = "darkness=$darkness;showCount=$showCount;showSkip=$showSkip;capsuleTop=${capsuleTop.name};capsuleBottom=${capsuleBottom.name}"

    companion object {
        fun decode(text: String): WidgetLook {
            val m = Look.pairs(text)
            val d = WidgetLook()
            return WidgetLook(
                darkness = m["darkness"]?.toIntOrNull()?.coerceIn(0, 100) ?: d.darkness,
                showCount = m["showCount"]?.toBooleanStrictOrNull() ?: d.showCount,
                showSkip = m["showSkip"]?.toBooleanStrictOrNull() ?: d.showSkip,
                capsuleTop = CapsuleLine.entries.firstOrNull { it.name == m["capsuleTop"] } ?: d.capsuleTop,
                capsuleBottom = CapsuleLine.entries.firstOrNull { it.name == m["capsuleBottom"] } ?: d.capsuleBottom,
            )
        }
    }
}

/** The app's home screen: which Focus cards show and in what order, the bottom tabs, and the tab it opens on. */
data class HomeLook(
    val cards: List<String> = Look.CARDS,
    val hiddenCards: Set<String> = emptySet(),
    val tabs: List<String> = Look.TABS,
    val hiddenTabs: Set<String> = emptySet(),
    /** Null: Focus, or Today for people who had Focus switched off. */
    val startTab: String? = null,
) {
    /** Cards to draw, in order. */
    val shownCards: List<String> get() = Look.complete(cards, Look.CARDS).filter { it !in hiddenCards }

    /** Tabs to draw, in order; never none. */
    val shownTabs: List<String> get() = Look.complete(tabs, Look.TABS).filter { it !in hiddenTabs }.ifEmpty { listOf(Look.TABS.first()) }

    /** The tab to open on: the chosen one if it's shown, else the first shown. */
    fun start(focusHome: Boolean): String {
        val wanted = startTab ?: if (focusHome) "FOCUS" else "TODAY"
        return if (wanted in shownTabs) wanted else shownTabs.first()
    }

    fun encode() = listOf(
        "cards=${cards.joinToString(",")}", "hiddenCards=${hiddenCards.joinToString(",")}",
        "tabs=${tabs.joinToString(",")}", "hiddenTabs=${hiddenTabs.joinToString(",")}", "startTab=${startTab.orEmpty()}",
    ).joinToString(";")

    companion object {
        fun decode(text: String): HomeLook {
            val m = Look.pairs(text)
            fun list(k: String) = m[k].orEmpty().split(',').filter { it.isNotBlank() }
            return HomeLook(
                cards = Look.complete(list("cards"), Look.CARDS),
                hiddenCards = list("hiddenCards").filter { it in Look.CARDS }.toSet(),
                tabs = Look.complete(list("tabs"), Look.TABS),
                hiddenTabs = list("hiddenTabs").filter { it in Look.TABS }.toSet(),
                startTab = m["startTab"]?.takeIf { it in Look.TABS },
            )
        }
    }
}

object Look {
    /** Focus cards that can be hidden or moved. */
    val CARDS = listOf("score", "exam", "next", "areas", "hold", "week", "usage", "rules")
    /** The bottom tabs, by their names. */
    val TABS = listOf("FOCUS", "INSIGHTS", "TODAY", "COURSES", "GOALS")

    fun cardLabel(key: String) = when (key) {
        "score" -> "Score strip"
        "exam" -> "Next exam banner"
        "next" -> "Next up"
        "areas" -> "Area cards"
        "hold" -> "Hold the line"
        "week" -> "Money wasted this week"
        "usage" -> "Phone use"
        "rules" -> "Daily rules"
        else -> key
    }

    /** Known keys in the saved order, unknown ones dropped, new ones added at the end. */
    fun complete(saved: List<String>, all: List<String>): List<String> = saved.filter { it in all }.distinct().let { it + all.filter { k -> k !in it } }

    /** Moves [key] by [by] places (−1 up, +1 down), staying inside the list. */
    fun move(order: List<String>, key: String, by: Int): List<String> {
        val i = order.indexOf(key)
        if (i < 0) return order
        val j = (i + by).coerceIn(0, order.lastIndex)
        if (i == j) return order
        return order.toMutableList().apply { removeAt(i); add(j, key) }
    }

    fun pairs(text: String): Map<String, String> =
        text.split(';').mapNotNull { p -> p.indexOf('=').takeIf { it > 0 }?.let { p.substring(0, it) to p.substring(it + 1) } }.toMap()
}
