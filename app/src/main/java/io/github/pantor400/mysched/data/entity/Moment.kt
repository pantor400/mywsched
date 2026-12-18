package io.github.pantor400.mysched.data.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.TypeConverters
import io.github.pantor400.mysched.data.RoomConverters
import java.util.Calendar

/**
 * Ocurrencia semanal de una [ScheduledActivity]. No tiene nombre propio;
 * se identifica por su día/hora y por la actividad a la que pertenece.
 *
 * `dayOfWeek` sigue ISO-8601: 1 = lunes, 7 = domingo.
 * `startMin` / `endMin` son minutos desde medianoche (0..1439).
 * Si `endMin < startMin`, se interpreta que el momento cruza medianoche
 * (pertenece al día de inicio a efectos de ordenación y consulta).
 */
@Entity(
    tableName = "moments",
    foreignKeys = [
        ForeignKey(
            entity = ScheduledActivity::class,
            parentColumns = ["id"],
            childColumns = ["activityId"],
            onDelete = ForeignKey.CASCADE,
        )
    ],
    indices = [Index("activityId"), Index("dayOfWeek")],
)
@TypeConverters(RoomConverters::class)
data class Moment(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val activityId: Long,
    val dayOfWeek: Int,
    val startMin: Int,
    val endMin: Int,
    val description: String? = null,
    val tags: List<String> = emptyList(),
    val customFields: Map<String, String> = emptyMap(),
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
) {
    /** Devuelve true si el momento cruza medianoche (fin < inicio). */
    val crossesMidnight: Boolean get() = endMin in 0 until startMin

    companion object {
        /** Día ISO (1=Lun..7=Dom) según el calendario del dispositivo. */
        fun todayIsoDay(): Int {
            val cal = Calendar.getInstance()
            return when (val dow = cal.get(Calendar.DAY_OF_WEEK)) {
                Calendar.SUNDAY -> 7
                else -> dow - 1
            }
        }

        /** Minutos transcurridos desde medianoche local. */
        fun nowMinutes(): Int {
            val cal = Calendar.getInstance()
            return cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        }
    }
}
