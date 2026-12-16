package com.example.mysched.notifications

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.VibrationEffect
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.mysched.MainActivity
import com.example.mysched.R
import com.example.mysched.data.entity.Moment
import com.example.mysched.data.prefs.AppPrefs
import java.util.Calendar
import java.util.Locale

/**
 * Canal y publicación del aviso de un momento. El sonido y la vibración los
 * aporta el canal (por defecto del sistema); al tocar el aviso se abre la app.
 */
object MomentNotifications {

    /**
     * Canal con IMPORTANCE_HIGH (banner + sonido, como pide un recordatorio).
     * La versión inicial usaba "mysched_moments" con DEFAULT; como la
     * importancia de un canal no se puede cambiar por código (y en HyperOS
     * borrarlo y recrearlo en la misma ejecución no surte efecto), se usa un
     * id nuevo y se elimina el canal antiguo.
     */
    const val CHANNEL_ID = "mysched_moments_v2"
    private const val LEGACY_CHANNEL_ID = "mysched_moments"

    /** Patrón de vibración: 300 ms, pausa 200 ms, 300 ms, sin repetir. */
    private val VIBRATION_PATTERN = longArrayOf(0, 300, 200, 300)

    /** Crea el canal de avisos (Android 8+). Idempotente. */
    fun createChannel(ctx: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = ctx.getSystemService(NotificationManager::class.java)
        manager.getNotificationChannel(LEGACY_CHANNEL_ID)?.let {
            manager.deleteNotificationChannel(LEGACY_CHANNEL_ID)
        }
        val existing = manager.getNotificationChannel(CHANNEL_ID)
        if (existing != null) {
            // La configuración de un canal no se puede modificar: si viene de
            // una versión sin vibración, se borra y se recrea. HyperOS lee el
            // efecto de vibración (API 35+) e ignora el patrón heredado.
            val hasVibration = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                existing.vibrationEffect != null
            } else {
                existing.vibrationPattern != null
            }
            if (hasVibration) return
            manager.deleteNotificationChannel(CHANNEL_ID)
        }
        val channel = NotificationChannel(
            CHANNEL_ID,
            ctx.getString(R.string.notif_channel_name),
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = ctx.getString(R.string.notif_channel_desc)
            enableVibration(true)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                vibrationEffect = VibrationEffect.createWaveform(VIBRATION_PATTERN, -1)
            } else {
                // setVibrationPattern es la forma de API 26; setVibrationEffect
                // requiere API 35 (verificado en api-versions.xml).
                vibrationPattern = VIBRATION_PATTERN
            }
        }
        manager.createNotificationChannel(channel)
    }

    /** En Android 13+ los avisos requieren el permiso POST_NOTIFICATIONS. */
    fun hasPermission(ctx: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(
                ctx,
                android.Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED

    /**
     * Muestra el aviso de [moment]. Devuelve `false` si en Android 13+ no hay
     * permiso de notificaciones (en ese caso no se publica nada).
     */
    fun show(
        ctx: Context,
        moment: Moment,
        activityName: String,
        scheduleName: String,
    ): Boolean {
        if (!hasPermission(ctx)) {
            AlarmLog.d("sin permiso POST_NOTIFICATIONS, no se publica")
            return false
        }
        val manager = ctx.getSystemService(NotificationManager::class.java)
        val notification = NotificationCompat.Builder(ctx, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(activityName)
            .setContentText(body(scheduleName, moment.startMin))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(openAppIntent(ctx))
            .build()
        manager.notify(moment.id.toInt(), notification)
        return true
    }

    private fun body(scheduleName: String, startMin: Int): String {
        val time = formatTime(startMin)
        return if (scheduleName.isBlank()) time else "$scheduleName · $time"
    }

    /** Formatea startMin (minutos desde medianoche) según el formato 12/24 h. */
    private fun formatTime(startMin: Int): String {
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, startMin / 60)
            set(Calendar.MINUTE, startMin % 60)
        }
        val minute = String.format(Locale.getDefault(), "%02d", cal.get(Calendar.MINUTE))
        return if (AppPrefs.use24h) {
            String.format(Locale.getDefault(), "%02d:%s", cal.get(Calendar.HOUR_OF_DAY), minute)
        } else {
            val hour12 = when (val h = cal.get(Calendar.HOUR)) {
                0 -> 12
                else -> h
            }
            val amPm = if (cal.get(Calendar.AM_PM) == Calendar.AM) "AM" else "PM"
            "$hour12:$minute $amPm"
        }
    }

    private fun openAppIntent(ctx: Context): PendingIntent {
        val intent = Intent(ctx, MainActivity::class.java).apply {
            action = Intent.ACTION_MAIN
            addCategory(Intent.CATEGORY_LAUNCHER)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        // FLAG_IMMUTABLE existe desde API 23 y minSdk es 24: no hace falta
        // comprobar la versión.
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        return PendingIntent.getActivity(ctx, 0, intent, flags)
    }
}