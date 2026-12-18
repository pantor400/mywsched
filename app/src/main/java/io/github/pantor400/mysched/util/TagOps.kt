package io.github.pantor400.mysched.util

import io.github.pantor400.mysched.data.entity.Moment
import io.github.pantor400.mysched.data.entity.Schedule
import io.github.pantor400.mysched.data.entity.ScheduledActivity

/**
 * Operaciones puras (sin Room) sobre las listas de tags embebidas en
 * las tres entidades. El Repository delega aquí; los tests unitarios
 * JVM pueden ejercitarlas directamente.
 */
data class TagDiff(
    val schedules: List<Schedule>,
    val activities: List<ScheduledActivity>,
    val moments: List<Moment>,
) {
    val isEmpty: Boolean
        get() = schedules.isEmpty() && activities.isEmpty() && moments.isEmpty()
}

/** Todas las tags distintas usadas en cualquier entidad, ordenadas case-insensitive. */
fun collectTags(
    schedules: List<Schedule>,
    activities: List<ScheduledActivity>,
    moments: List<Moment>,
): List<String> =
    (schedules.flatMap { it.tags } +
        activities.flatMap { it.tags } +
        moments.flatMap { it.tags })
        .distinct()
        .sortedBy { it.lowercase() }

/**
 * Reemplaza [old] por [new] en las tres colecciones. Sólo devuelve las
 * filas que realmente cambiaron (los `updatedAt` se actualizan con [ts]).
 */
fun renameTagIn(
    schedules: List<Schedule>,
    activities: List<ScheduledActivity>,
    moments: List<Moment>,
    old: String,
    new: String,
    ts: Long = System.currentTimeMillis(),
): TagDiff {
    if (old.isBlank() || new.isBlank() || old == new) {
        return TagDiff(emptyList(), emptyList(), emptyList())
    }
    fun swap(list: List<String>) = list.map { if (it == old) new else it }.distinct()
    return TagDiff(
        schedules = schedules.mapNotNull {
            if (old in it.tags) it.copy(tags = swap(it.tags), updatedAt = ts) else null
        },
        activities = activities.mapNotNull {
            if (old in it.tags) it.copy(tags = swap(it.tags), updatedAt = ts) else null
        },
        moments = moments.mapNotNull {
            if (old in it.tags) it.copy(tags = swap(it.tags), updatedAt = ts) else null
        },
    )
}

/** Elimina [tag] de las tres colecciones; devuelve sólo las filas modificadas. */
fun removeTagFrom(
    schedules: List<Schedule>,
    activities: List<ScheduledActivity>,
    moments: List<Moment>,
    tag: String,
    ts: Long = System.currentTimeMillis(),
): TagDiff {
    if (tag.isBlank()) return TagDiff(emptyList(), emptyList(), emptyList())
    return TagDiff(
        schedules = schedules.mapNotNull {
            if (tag in it.tags) it.copy(tags = it.tags - tag, updatedAt = ts) else null
        },
        activities = activities.mapNotNull {
            if (tag in it.tags) it.copy(tags = it.tags - tag, updatedAt = ts) else null
        },
        moments = moments.mapNotNull {
            if (tag in it.tags) it.copy(tags = it.tags - tag, updatedAt = ts) else null
        },
    )
}
