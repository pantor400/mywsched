package io.github.pantor400.mysched.data.prefs

import android.content.Context
import androidx.core.content.edit

/**
 * Qué horario pinta cada widget semanal colocado, igual que [ColorPrefs] guarda
 * colores fuera de Room: es decoración local y no viaja en los backups.
 *
 * La clave es el `appWidgetId` porque dos instancias del widget pueden enseñar
 * horarios distintos. El sistema reutiliza esos ids al quitar widgets, así que
 * [forget] limpia al borrar y [prune] descarta lo que ya no está en la pantalla.
 */
object WidgetPrefs {

    private const val FILE = "widgets"
    private const val KEY_SCHEDULE = "week_schedule_"

    /** 0 = todos los horarios (lo que se pinta si nunca se eligió uno). */
    fun scheduleFor(context: Context, appWidgetId: Int): Long =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
            .getLong(KEY_SCHEDULE + appWidgetId, 0L)

    fun setSchedule(context: Context, appWidgetId: Int, scheduleId: Long) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
            .edit { putLong(KEY_SCHEDULE + appWidgetId, scheduleId) }
    }

    fun forget(context: Context, appWidgetId: Int) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
            .edit { remove(KEY_SCHEDULE + appWidgetId) }
    }

    /** Deja solo las claves de los [kept], que son los widgets colocados. */
    fun prune(context: Context, kept: Collection<Int>) {
        val sp = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        val stale = sp.all.keys
            .filter { it.startsWith(KEY_SCHEDULE) }
            .filterNot { it.removePrefix(KEY_SCHEDULE).toIntOrNull() in kept }
        if (stale.isNotEmpty()) {
            sp.edit { stale.forEach { remove(it) } }
        }
    }
}
