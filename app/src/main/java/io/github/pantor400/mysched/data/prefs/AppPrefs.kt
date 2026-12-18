package io.github.pantor400.mysched.data.prefs

import android.content.Context
import android.text.format.DateFormat
import androidx.appcompat.app.AppCompatDelegate

/**
 * Preferencias de usuario persistidas en [SharedPreferences].
 *
 * - **theme**: `auto` / `light` / `dark` → aplicado con [AppCompatDelegate].
 * - **timeFormat**: `auto` / `12h` / `24h` → usado por [io.github.pantor400.mysched.util.minToHHMM].
 *
 * La instancia es un singleton; [load] debe invocarse desde
 * [android.app.Application.onCreate] para que el estado esté disponible
 * antes de inflar cualquier layout.
 */
object AppPrefs {

    const val THEME_AUTO = "auto"
    const val THEME_LIGHT = "light"
    const val THEME_DARK = "dark"

    const val TIME_AUTO = "auto"
    const val TIME_12 = "12h"
    const val TIME_24 = "24h"

    private const val FILE = "settings"
    private const val KEY_THEME = "theme"
    private const val KEY_TIME = "time_format"

    @Volatile var theme: String = THEME_AUTO
        private set

    @Volatile var timeFormat: String = TIME_AUTO
        private set

    /** Bandera cacheada que consultan los formateadores. */
    @Volatile var use24h: Boolean = true
        private set

    fun load(ctx: Context) {
        val sp = ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        theme = sp.getString(KEY_THEME, THEME_AUTO) ?: THEME_AUTO
        timeFormat = sp.getString(KEY_TIME, TIME_AUTO) ?: TIME_AUTO
        use24h = resolve24h(ctx, timeFormat)
        applyTheme(theme)
    }

    fun setTheme(ctx: Context, mode: String) {
        if (mode !in setOf(THEME_AUTO, THEME_LIGHT, THEME_DARK)) return
        theme = mode
        ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit()
            .putString(KEY_THEME, mode).apply()
        applyTheme(mode)
    }

    fun setTimeFormat(ctx: Context, fmt: String) {
        if (fmt !in setOf(TIME_AUTO, TIME_12, TIME_24)) return
        timeFormat = fmt
        use24h = resolve24h(ctx, fmt)
        ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit()
            .putString(KEY_TIME, fmt).apply()
    }

    private fun applyTheme(mode: String) {
        val night = when (mode) {
            THEME_LIGHT -> AppCompatDelegate.MODE_NIGHT_NO
            THEME_DARK -> AppCompatDelegate.MODE_NIGHT_YES
            else -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
        }
        AppCompatDelegate.setDefaultNightMode(night)
    }

    private fun resolve24h(ctx: Context, fmt: String): Boolean = when (fmt) {
        TIME_12 -> false
        TIME_24 -> true
        else -> DateFormat.is24HourFormat(ctx)
    }
}
