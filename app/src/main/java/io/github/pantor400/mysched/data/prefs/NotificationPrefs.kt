package io.github.pantor400.mysched.data.prefs

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Ajustes de avisos: interruptor global y cuántos minutos antes de la hora
 * prevista del momento se quiere el aviso. Vive en SharedPreferences, igual
 * que [ColorPrefs], y queda fuera del JSON de importar/exportar: es
 * comportamiento local del dispositivo, no parte del horario compartido.
 *
 * [version] se incrementa en cada cambio para que el observador residente
 * (MySchedApp) reprograma las alarmas sin tener que engancharse a cada
 * pantalla que muta datos.
 */
object NotificationPrefs {

    private const val FILE = "notifications"
    private const val KEY_ENABLED = "enabled"
    private const val KEY_LEAD = "lead_minutes"
    private const val KEY_BATTERY_ASKED = "battery_exemption_asked"
    private const val KEY_NOTIF_ASKED = "notif_permission_asked"

    /** Opciones de antelación ofrecidas en Configuración (minutos antes). */
    val LEAD_OPTIONS = intArrayOf(0, 5, 10, 15, 30)

    /** Valor por defecto: avisos activados con 5 minutos de antelación. */
    const val DEFAULT_LEAD_MINUTES = 5

    /** Se incrementa en cada cambio para reprogramar alarmas. */
    private val _version = MutableStateFlow(0L)
    val version: StateFlow<Long> = _version

    private fun prefs(ctx: Context) = ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun isEnabled(ctx: Context): Boolean = prefs(ctx).getBoolean(KEY_ENABLED, true)

    fun setEnabled(ctx: Context, enabled: Boolean) {
        prefs(ctx).edit { putBoolean(KEY_ENABLED, enabled) }
        _version.value += 1
    }

    fun leadMinutes(ctx: Context): Int = prefs(ctx).getInt(KEY_LEAD, DEFAULT_LEAD_MINUTES)

    fun setLeadMinutes(ctx: Context, minutes: Int) {
        prefs(ctx).edit { putInt(KEY_LEAD, minutes) }
        _version.value += 1
    }

    /**
     * Si ya se mostró alguna vez el diálogo de exención de optimización de
     * batería (para no insistir en cada arranque). No toca [version]: no es
     * un ajuste que afecte a las alarmas.
     */
    fun isBatteryExemptionAsked(ctx: Context): Boolean =
        prefs(ctx).getBoolean(KEY_BATTERY_ASKED, false)

    fun setBatteryExemptionAsked(ctx: Context) {
        prefs(ctx).edit { putBoolean(KEY_BATTERY_ASKED, true) }
    }

    /**
     * Si ya se lanzó alguna vez el diálogo del sistema de POST_NOTIFICATIONS.
     * Sirve para distinguir «nunca se pidió» de «denegación definitiva»:
     * tras dos denegaciones el sistema no vuelve a preguntar y hay que guiar
     * a los ajustes de la app. No toca [version].
     */
    fun isNotifPermissionAsked(ctx: Context): Boolean =
        prefs(ctx).getBoolean(KEY_NOTIF_ASKED, false)

    fun setNotifPermissionAsked(ctx: Context) {
        prefs(ctx).edit { putBoolean(KEY_NOTIF_ASKED, true) }
    }
}