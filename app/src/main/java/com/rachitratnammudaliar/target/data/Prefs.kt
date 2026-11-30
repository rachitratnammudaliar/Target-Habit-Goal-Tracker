package com.rachitratnammudaliar.target.data

import android.content.Context
import com.rachitratnammudaliar.target.ui.theme.ThemeMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.LocalDate

/** Small settings, kept in the app's private SharedPreferences (moved by device-to-device transfer only). */
class Prefs private constructor(context: Context) {
    private val sp = context.applicationContext.getSharedPreferences("target", Context.MODE_PRIVATE)

    private val _theme = MutableStateFlow(ThemeMode.entries.firstOrNull { it.name == sp.getString(THEME, null) } ?: ThemeMode.DARK)
    val theme: StateFlow<ThemeMode> = _theme.asStateFlow()

    fun setTheme(mode: ThemeMode) {
        sp.edit().putString(THEME, mode.name).apply()
        _theme.value = mode
    }

    /**
     * The day 2.0's rules began: the first day this version was opened. Earlier days keep their 1.x
     * meaning (a day left empty was missed); from this day on nothing is marked missed automatically.
     */
    val rulesFrom: LocalDate = sp.getLong(RULES_FROM, Long.MIN_VALUE).let { saved ->
        if (saved != Long.MIN_VALUE) LocalDate.ofEpochDay(saved)
        else LocalDate.now().also { sp.edit().putLong(RULES_FROM, it.toEpochDay()).apply() }
    }

    companion object {
        private const val THEME = "theme"
        private const val RULES_FROM = "rulesFrom"

        @Volatile private var instance: Prefs? = null
        fun get(context: Context): Prefs = instance ?: synchronized(this) { instance ?: Prefs(context).also { instance = it } }

        /** Tests only: start again from what's saved, with 2.0's rules beginning on [rulesFrom]. */
        @androidx.annotation.VisibleForTesting
        fun resetForTests(context: Context, rulesFrom: LocalDate) {
            context.getSharedPreferences("target", Context.MODE_PRIVATE).edit().clear().putLong(RULES_FROM, rulesFrom.toEpochDay()).commit()
            instance = null
        }
    }
}
