package com.rachitratnammudaliar.target.widget

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.glance.color.ColorProvider

/** The widgets' see-through background at [alpha] (0–255): white glass in light mode, dark glass in dark mode. */
internal fun glass(alpha: Int) = (alpha.coerceIn(0, 255) shl 24).let { a ->
    ColorProvider(day = Color(a or 0xFFFFFF), night = Color(a or 0x121214))
}

/** The background every Target widget draws on, from Settings → Widgets → Darkness. */
internal val LocalGlass = staticCompositionLocalOf { glass(217) }

/** Bumped to make a widget reload its data, even while its session is still open. */
internal val RefreshKey = androidx.datastore.preferences.core.longPreferencesKey("refresh")

/** Reloads and redraws every placed copy of this widget now. */
internal suspend fun androidx.glance.appwidget.GlanceAppWidget.redraw(context: android.content.Context) {
    val ids = androidx.glance.appwidget.GlanceAppWidgetManager(context).getGlanceIds(this::class.java)
    ids.forEach { id ->
        androidx.glance.appwidget.state.updateAppWidgetState(context, id) { it[RefreshKey] = System.nanoTime() }
        update(context, id)
    }
}
