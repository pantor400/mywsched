package io.github.pantor400.mysched.widget

/**
 * Modelos de presentación de los widgets: llevan **texto ya resuelto** y
 * colores ARGB, de modo que [WidgetRenderer] no necesite `Context`, recursos ni
 * preferencias y solo pinte.
 *
 * Así el único código que toca Room, [android.content.res.Resources] o
 * [io.github.pantor400.mysched.data.prefs.ColorPrefs] es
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

/**
 * Estado completo del widget pequeño. No lleva título: las tres filas ya dicen
 * «Ahora / Hoy / Mañana», y en celdas bajas esa línea se comía una de ellas.
 */
data class NextWidgetModel(
    val cells: List<MomentCell>,
    /** Mensaje de horario vacío; `null` si hay algo que mostrar. */
    val placeholder: String?,
    val palette: WidgetPalette,
)

/** Bloque de la rejilla: texto y color, y los minutos del día que ocupa. */
data class WeekBlockCell(
    val text: String,
    val colorArgb: Int,
    val startMin: Int,
    val endMin: Int,
)

/** Cabecera de una columna de la matriz. */
data class WeekHeaderCell(val label: String, val isToday: Boolean)

/**
 * Estado completo del widget semanal: una columna por día con sus bloques a
 * escala. [rangeStartMin] y [rangeEndMin] son las dos puntas de la línea
 * temporal: sobre ellas traduce [WidgetRenderer] los minutos a píxeles, así que
 * columnas y etiquetas de hora encajan sin acumular redondeos.
 */
data class WeekWidgetModel(
    val header: String,
    val headers: List<WeekHeaderCell>,
    /** Etiquetas de la columna de horas, una por franja del rango. */
    val hourLabels: List<String>,
    /** Columnas en el mismo orden que [visibleDays]; la posición, no el día. */
    val columns: List<List<WeekBlockCell>>,
    val rangeStartMin: Int,
    val rangeEndMin: Int,
    /** Días ISO con columna (1..7): se recortan los extremos sin momentos. */
    val visibleDays: List<Int>,
    /** Horario elegido al colocar el widget; 0 = todos. */
    val scheduleId: Long,
    /** Horas ocultadas por el tope de alto (0 si no se ocultó nada). */
    val hidden: Int,
    /** «+3 horas» ya formateado; vacío si [hidden] es 0. */
    val moreText: String,
    val placeholder: String?,
    val palette: WidgetPalette,
)
