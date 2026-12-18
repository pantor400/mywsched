package io.github.pantor400.mysched.data.prefs

import android.content.Context
import androidx.core.content.edit
import io.github.pantor400.mysched.data.ColorPalettes
import io.github.pantor400.mysched.data.entity.ScheduledActivity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Colores de las actividades, guardados **solo localmente** en
 * SharedPreferences: la paleta elegida por horario y el color manual por
 * actividad.
 *
 * Al no formar parte de las entidades de Room, estos datos nunca entran en el
 * JSON de [io.github.pantor400.mysched.util.BackupManager]: importar/exportar mueve
 * sólo lo relevante y los colores (estética puramente local) se quedan en cada
 * dispositivo.
 */
object ColorPrefs {

    private const val FILE = "colors"
    private const val KEY_PALETTE = "palette_"
    private const val KEY_COLOR = "color_"

    /** Centinela de «sin color manual»: 0 es un ARGB válido (transparente). */
    private const val NO_COLOR = -1

    /** Se incrementa en cada cambio para que las pantallas abiertas repinten. */
    private val _version = MutableStateFlow(0L)
    val version: StateFlow<Long> = _version

    private fun prefs(ctx: Context) = ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    /** Paleta asignada a un horario (la primera de [ColorPalettes] por defecto). */
    fun paletteFor(ctx: Context, scheduleId: Long): ColorPalettes.Palette =
        ColorPalettes.byId(prefs(ctx).getString(KEY_PALETTE + scheduleId, null))

    fun setSchedulePalette(ctx: Context, scheduleId: Long, paletteId: String) {
        prefs(ctx).edit { putString(KEY_PALETTE + scheduleId, paletteId) }
        _version.value += 1
    }

    /** Color manual de una actividad, o `null` si sigue a la paleta. */
    fun manualColor(ctx: Context, activityId: Long): Int? {
        val value = prefs(ctx).getInt(KEY_COLOR + activityId, NO_COLOR)
        return if (value == NO_COLOR) null else value
    }

    /** Fija o borra (`color = null`) el color manual de una actividad. */
    fun setActivityColor(ctx: Context, activityId: Long, color: Int?) {
        prefs(ctx).edit {
            if (color == null) remove(KEY_COLOR + activityId)
            else putInt(KEY_COLOR + activityId, color)
        }
        _version.value += 1
    }

    /**
     * Color efectivo por actividad: el manual si existe y si no, el color de la
     * paleta en la posición que le corresponde por orden de creación (id)
     * dentro de su horario.
     */
    fun effectiveColors(
        ctx: Context,
        activities: List<ScheduledActivity>,
    ): Map<Long, Int> {
        val prefs = prefs(ctx)
        val out = HashMap<Long, Int>(activities.size)
        for ((scheduleId, group) in activities.groupBy { it.scheduleId }) {
            val palette = ColorPalettes.byId(prefs.getString(KEY_PALETTE + scheduleId, null))
            group.sortedBy { it.id }.forEachIndexed { index, activity ->
                val manual = prefs.getInt(KEY_COLOR + activity.id, NO_COLOR)
                out[activity.id] = if (manual != NO_COLOR) {
                    manual
                } else {
                    palette.colors[ColorPalettes.cycle(index, palette.colors.size)]
                }
            }
        }
        return out
    }
}