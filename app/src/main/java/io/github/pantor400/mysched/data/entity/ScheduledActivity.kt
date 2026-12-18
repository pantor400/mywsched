package io.github.pantor400.mysched.data.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.TypeConverters
import io.github.pantor400.mysched.data.RoomConverters

/**
 * Actividad dentro de un horario. Contiene uno o más [Moment].
 *
 * Se llama `ScheduledActivity` (no `Activity`) para no colisionar con
 * [android.app.Activity]. En la UI se muestra como "Actividad".
 */
@Entity(
    tableName = "scheduled_activities",
    foreignKeys = [
        ForeignKey(
            entity = Schedule::class,
            parentColumns = ["id"],
            childColumns = ["scheduleId"],
            onDelete = ForeignKey.CASCADE,
        )
    ],
    indices = [Index("scheduleId")],
)
@TypeConverters(RoomConverters::class)
data class ScheduledActivity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val scheduleId: Long,
    val name: String,
    val description: String? = null,
    /** Etiquetas propias; se visualizan junto a las heredadas del [scheduleId]. */
    val tags: List<String> = emptyList(),
    /** Campos personalizados inline (p. ej. "Lugar" -> "Aula 3"). */
    val customFields: Map<String, String> = emptyMap(),
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
)
