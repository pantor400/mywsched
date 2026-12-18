package io.github.pantor400.mysched.data.projection

import androidx.room.Embedded
import androidx.room.Relation
import io.github.pantor400.mysched.data.entity.Moment
import io.github.pantor400.mysched.data.entity.ScheduledActivity

/**
 * Proyección de un [Moment] junto a su [ScheduledActivity] padre.
 * Usada por Home para pintar la tarjeta y abrir la bottom sheet.
 */
data class MomentWithActivity(
    @Embedded val moment: Moment,
    @Relation(
        parentColumn = "activityId",
        entityColumn = "id",
    )
    val activity: ScheduledActivity,
)
