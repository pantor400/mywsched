package com.example.mysched.widget

/**
 * Modelos de presentación de los widgets: llevan **texto ya resuelto** y
 * colores ARGB, de modo que [WidgetRenderer] no necesite `Context`, recursos ni
 * preferencias y solo pinte.
 *
 * Así el único código que toca Room, [android.content.res.Resources] o
 * [com.example.mysched.data.prefs.ColorPrefs] es
 * [WidgetLoader], que corre en un coroutine antes de pintar.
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
    /** Momento de la fila: al tocarla la app abre su tarjeta de detalle. */
    val momentId: Long,
    /** Día ISO (1=Lun..7=Dom) en que cae esa ocurrencia, para cambiar de día. */
    val dayIso: Int,
)

/** Estado completo del widget pequeño. */
data class NextWidgetModel(
    val header: String,
    val cells: List<MomentCell>,
    /** Mensaje de horario vacío; `null` si hay algo que mostrar. */
    val placeholder: String?,
    val palette: WidgetPalette,
)

/** Celda de la rejilla: nombres sobre el color de su actividad; `null` = hueco. */
data class WeekGridCell(val text: String, val colorArgb: Int)

/** Fila de la rejilla: la hora de su columna izquierda y sus siete celdas. */
data class WeekHourRow(val label: String, val cells: List<WeekGridCell?>)

/** Cabecera de una columna de la matriz. */
data class WeekHeaderCell(val label: String, val isToday: Boolean)

/** Estado completo del widget semanal: una fila por hora, siete columnas por día. */
data class WeekWidgetModel(
    val header: String,
    val headers: List<WeekHeaderCell>,
    /** Filas en orden horario; vacía si el horario no tiene momentos. */
    val rows: List<WeekHourRow>,
    /** Días ISO con columna (1..7): se recortan los extremos sin momentos. */
    val visibleDays: List<Int>,
    /** Horario elegido al colocar el widget; 0 = todos. */
    val scheduleId: Long,
    /** Horas ocultadas por el tope de filas (0 si no se ocultó nada). */
    val hidden: Int,
    /** «+3 horas» ya formateado; vacío si [hidden] es 0. */
    val moreText: String,
    val placeholder: String?,
    val palette: WidgetPalette,
)
