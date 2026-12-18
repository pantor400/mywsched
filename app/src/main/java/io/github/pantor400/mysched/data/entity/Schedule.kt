package io.github.pantor400.mysched.data.entity

import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.TypeConverters
import io.github.pantor400.mysched.data.RoomConverters

/**
 * Agrupación de actividades. Un usuario puede tener varios horarios
 * (p. ej. "Universidad 2026", "Trabajo", "Gimnasio").
 */
@Entity(tableName = "schedules")
@TypeConverters(RoomConverters::class)
data class Schedule(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val description: String? = null,
    /** Etiquetas propias de este horario. Se heredan hacia actividades y momentos. */
    val tags: List<String> = emptyList(),
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
)
