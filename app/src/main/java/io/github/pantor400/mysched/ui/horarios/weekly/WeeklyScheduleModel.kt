package io.github.pantor400.mysched.ui.horarios.weekly

import kotlin.math.max

/** Minutos que tiene un día completo (24:00). */
const val MINUTES_PER_DAY = 24 * 60

/** Columnas de la vista semanal: lunes (1) a domingo (7). */
const val DAYS_PER_WEEK = 7

/** Alto de una fila de hora y relleno vertical de la cuadrícula, en dp.
 *  Compartidas por la cuadrícula y la columna de horas para que ambas encajen. */
const val WEEKLY_HOUR_HEIGHT_DP = 64f
const val WEEKLY_VERTICAL_PAD_DP = 12f

/**
 * Anchura de una columna de día. Nunca por debajo del mínimo, para que los
 * recuadros no queden estrangulados en pantallas estrechas (entonces la
 * cuadrícula se desplaza en horizontal); si sobra espacio se reparte, de modo
 * que en pantallas anchas las columnas llenan el ancho sin huecos.
 */
fun weeklyColumnWidth(screenWidthPx: Float, gutterPx: Float, minColumnPx: Float): Float =
    max(minColumnPx, (screenWidthPx - gutterPx) / DAYS_PER_WEEK)

/**
 * Recuadro de la vista semanal: un momento ya resuelto con el nombre de su
 * actividad. [startMin]/[endMin] siguen el mismo convenio que `Moment`.
 * [activityId] permite buscar el color de la actividad al pintar.
 */
data class WeeklyBlock(
    val momentId: Long,
    val activityId: Long = 0L,
    val activityName: String,
    val dayOfWeek: Int,
    val startMin: Int,
    val endMin: Int,
)

/** Inicio saneado dentro del día (0..1439). */
fun WeeklyBlock.clampedStartMin(): Int = startMin.coerceIn(0, MINUTES_PER_DAY - 1)

/**
 * Fin dentro del día de inicio. Si el momento cruza medianoche (`endMin <
 * startMin`) se recorta a las 24:00: la cuadrícula semanal no tiene una fila
 * siguiente donde continuarlo.
 */
fun WeeklyBlock.effectiveEndMin(): Int = when {
    endMin < startMin -> MINUTES_PER_DAY
    endMin > MINUTES_PER_DAY -> MINUTES_PER_DAY
    else -> endMin
}

/** Rango de horas que se pinta: desde la hora del primer inicio hasta la del último fin. */
data class WeeklyHourRange(val startHour: Int, val endHour: Int) {
    val hourCount: Int get() = endHour - startHour
    val startMin: Int get() = startHour * 60
    val endMin: Int get() = endHour * 60
}

/**
 * Calcula las horas entre la más baja y la última de los datos con los que se
 * va a generar la vista. La primera hora baja al inicio del bloque horario y
 * la última sube hasta cubrir el fin del último momento.
 *
 * Devuelve `null` si no hay bloques (pantalla vacía, sin cuadrícula).
 */
fun weeklyHourRange(blocks: List<WeeklyBlock>): WeeklyHourRange? {
    if (blocks.isEmpty()) return null
    val minStart = blocks.minOf { it.clampedStartMin() }
    val maxEnd = blocks.maxOf { block ->
        val start = block.clampedStartMin()
        block.effectiveEndMin().coerceAtLeast(start)
    }
    val startHour = (minStart / 60).coerceIn(0, 23)
    val endHour = ((maxEnd + 59) / 60).coerceAtMost(24).coerceAtLeast(startHour + 1)
    return WeeklyHourRange(startHour, endHour)
}

/**
 * Bloque colocado dentro de su día: [lane] es el carril que ocupa, [laneCount]
 * cuántos carriles tiene el clúster al que pertenece (reparte el ancho de la
 * columna) y [cluster] agrupa los bloques que se tocan entre sí en el tiempo.
 */
data class WeeklyPlaced(
    val block: WeeklyBlock,
    val lane: Int,
    val laneCount: Int,
    val cluster: Int,
)

/**
 * Reparte los bloques de **un mismo día** en carriles para que ninguno quede
 * tapado por otro. La lista de entrada puede venir en cualquier orden: el
 * resultado sale ordenado por hora de inicio.
 *
 * Un clúster se cierra en cuanto un bloque empieza después de la hora más tarde
 * vista (`start >= clusterEnd`); los bloques que se tocan comparten clúster.
 * Dentro del clúster cada bloque va al primer carril cuyo fin no lo alcanza, y
 * si no hay ninguno libre se abre un carril nuevo.
 */
fun weeklyLanes(dayBlocks: List<WeeklyBlock>): List<WeeklyPlaced> {
    if (dayBlocks.isEmpty()) return emptyList()
    val ordered = dayBlocks.sortedBy { it.clampedStartMin() }

    val out = ArrayList<WeeklyPlaced>(ordered.size)
    val clusterPos = ArrayList<Int>()
    val clusterLane = ArrayList<Int>()
    val laneEnd = ArrayList<Int>()
    var clusterEnd = -1
    var clusterId = -1

    fun closeCluster() {
        for (i in clusterPos.indices) {
            out.add(WeeklyPlaced(ordered[clusterPos[i]], clusterLane[i], laneEnd.size, clusterId))
        }
        clusterPos.clear()
        clusterLane.clear()
        laneEnd.clear()
        clusterEnd = -1
    }

    for (k in ordered.indices) {
        val b = ordered[k]
        val start = b.clampedStartMin()
        val end = maxOf(b.effectiveEndMin(), start)
        if (clusterPos.isNotEmpty() && start >= clusterEnd) closeCluster()
        if (clusterPos.isEmpty()) clusterId++

        val freeLane = laneEnd.indexOfFirst { it <= start }
        val lane = if (freeLane < 0) {
            laneEnd.add(end)
            laneEnd.size - 1
        } else {
            laneEnd[freeLane] = end
            freeLane
        }
        clusterPos.add(k)
        clusterLane.add(lane)
        if (end > clusterEnd) clusterEnd = end
    }
    closeCluster()
    return out
}
