package com.example.mysched.widget

/**
 * Modelos de presentación de los widgets: llevan **texto ya resuelto** y
 * colores ARGB, de modo que los composables Glance no necesiten `Context`,
 * recursos ni preferencias y solo pinten.
 *
 * Así el único código que toca Room, [android.content.res.Resources] o
 * [com.example.mysched.data.prefs.ColorPrefs] es
 * [WidgetLoader], que corre en un coroutine antes de componer.
 */

/** Paleta del widget (recursos day/night resueltos al construir el modelo). */
data class WidgetPalette(
    val surface: Int,
    val title: Int,
    val body: Int,
    val dim: Int,
    val accent: Int,
    val onAccent: Int,
)

/** Una fila del widget pequeño: anterior, próxima (resaltada) o siguiente. */
data class MomentCell(
    val title: String,
    /** «Ahora» / «Hoy» / «Mañana» / «Lun». */
    val whenLabel: String,
    /** Rango de horas, p. ej. «13:00 – 14:00». */
    val timeLabel: String,
    val colorArgb: Int,
    /** Verdadera si es la que toca: va sobre el acento. */
    val highlight: Boolean,
)

/** Estado completo del widget pequeño. */
data class NextWidgetModel(
    val header: String,
    val cells: List<MomentCell>,
    /** Mensaje de horario vacío; `null` si hay algo que mostrar. */
    val placeholder: String?,
    val palette: WidgetPalette,
)

/** Chip de la matriz semanal; `null` = celda vacía de ese día/fila. */
data class WeekChip(val timeLabel: String, val title: String, val colorArgb: Int)

/** Cabecera de una columna de la matriz. */
data class WeekHeaderCell(val label: String, val isToday: Boolean)

/** Estado completo del widget semanal: matriz de [rows] filas por 7 columnas. */
data class WeekWidgetModel(
    val header: String,
    val headers: List<WeekHeaderCell>,
    /** Celdas en orden fila-major (tamaño [rows] * 7). */
    val chips: List<WeekChip?>,
    val rows: Int,
    /** Momentos ocultados por el tope de filas (0 si no se ocultó nada). */
    val hidden: Int,
    /** «+3» ya formateado; vacío si [hidden] es 0. */
    val moreText: String,
    val placeholder: String?,
    val palette: WidgetPalette,
)
