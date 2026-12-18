package com.example.mysched.widget

import com.example.mysched.data.entity.Moment
import java.util.Calendar

/**
 * Lógica pura de los widgets: qué momentos son «anterior / próxima /
 * siguiente» respecto de ahora y cómo ordenar la semana en siete columnas.
 *
 * No toca la base de datos ni el reloj del sistema (solo recibe
 * [nowMillis]), de modo que todo queda cubierto por tests JVM. Un momento
 * recurre cada semana en su `dayOfWeek` (ISO 1=Lun..7=Dom) a las `startMin`;
 * si `endMin < startMin` cruza medianoche.
 */
object WidgetData {

    /** Momento con su inicio y fin absolutos (epoch millis) resueltos. */
    data class Occurrence(
        val moment: Moment,
        val startMillis: Long,
        val endMillis: Long,
    )

    /** Tríada que pinta el widget pequeño: ya terminó, es la del medio, sigue. */
    data class NextPrev(
        val previous: Occurrence?,
        val next: Occurrence?,
        val later: Occurrence?,
    )

    private const val MILLIS_PER_MINUTE = 60_000L
    private const val MILLIS_PER_WEEK = 7L * 24 * 60 * MILLIS_PER_MINUTE
    private const val MILLIS_PER_DAY = 24 * 60 * MILLIS_PER_MINUTE
    private const val MINUTES_PER_DAY = 24 * 60
    private const val DAYS_IN_WEEK = 7

    /** Palabras y huecos de [cellName]: dos por celda, de siete caracteres. */
    private val BLANK = Regex("\\s+")
    private const val CELL_WORDS = 2
    private const val CELL_WORD_MAX = 7
    private val CELL_STOPWORDS = setOf(
        "de", "del", "la", "el", "los", "las", "un", "una", "y", "o", "u", "a",
        "con", "en", "por", "para", "al", "que", "the", "of", "and",
    )
    private const val DARK_ON_COLOR = 0xFF000000.toInt()
    private const val LIGHT_ON_COLOR = 0xFFFFFFFF.toInt()

    /** Duración en minutos del momento, resolviendo el cruce de medianoche. */
    fun durationMin(moment: Moment): Int =
        (moment.endMin - moment.startMin + 1440) % 1440

    /**
     * Días naturales (de la zona local) entre el día de [nowMillis] y el de
     * [millis]: 0 = hoy, 1 = mañana, -1 = ayer. Se redondea para que un
     * cambio de hora (DST) no descuadre el conteo.
     */
    fun daysFromToday(millis: Long, nowMillis: Long): Int =
        Math.round((midnightOf(millis) - midnightOf(nowMillis)) / MILLIS_PER_DAY.toDouble()).toInt()

    /** Medianoche local del día de [millis]. */
    private fun midnightOf(millis: Long): Long = Calendar.getInstance().apply {
        timeInMillis = millis
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    /** Recorta [text] a [max] caracteres con elipsis; usado en las celdas del widget. */
    fun abbreviate(text: String, max: Int): String {
        val trimmed = text.trim()
        if (max <= 0) return ""
        if (trimmed.length <= max) return trimmed
        if (max == 1) return trimmed.take(1)
        return trimmed.substring(0, max - 1).trimEnd() + "…"
    }

    /**
     * Nombre para una celda de la rejilla semanal. Siete columnas en ~310 dp
     * dejan ~8 caracteres por línea y dos líneas por celda, así que se guardan
     * dos palabras de hasta siete caracteres, cortadas con punto: el corte cae
     * en el hueco entre palabras y la celda se lee de una vez, en vez de partir
     * la segunda palabra por la mitad.
     */
    fun cellName(text: String): String {
        val words = text.trim().split(BLANK).filter { it.isNotBlank() }
        // «de», «con», «y»… no identifican la actividad: en una celda sobran.
        val significant = words.filter { it.lowercase() !in CELL_STOPWORDS }.ifEmpty { words }
        return significant.take(CELL_WORDS).joinToString(" ") { word ->
            if (word.length <= CELL_WORD_MAX) word
            else word.take(CELL_WORD_MAX - 1).trimEnd() + "."
        }
    }

    /**
     * Color legible sobre un fondo [argb]: negro o blanco según su luminancia
     * (los colores de las actividades vienen de la paleta y varían de tono).
     */
    fun contrastOn(argb: Int): Int {
        val r = (argb shr 16) and 0xFF
        val g = (argb shr 8) and 0xFF
        val b = argb and 0xFF
        // Luminancia percibida (Rec. 709), umbral 0,55: los colores medios
        // de la paleta caen de lado del claro y piden texto oscuro.
        val luminance = (0.2126 * r + 0.7152 * g + 0.0722 * b) / 255.0
        return if (luminance > 0.55) DARK_ON_COLOR else LIGHT_ON_COLOR
    }

    /**
     * Epoch millis del inicio de la primera ocurrencia semanal de
     * (dayOfWeek, startMin) posterior o igual a [fromMillis].
     */
    fun nextOccurrenceStart(dayOfWeek: Int, startMin: Int, fromMillis: Long): Long {
        val todayMidnight = Calendar.getInstance().apply {
            timeInMillis = fromMillis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val todayIso = isoDayOfWeek(todayMidnight)
        var daysAhead = ((dayOfWeek - todayIso) % 7 + 7) % 7
        var start = occurrenceAt(todayMidnight, daysAhead, startMin)
        while (start < fromMillis) {
            daysAhead += 7
            start = occurrenceAt(todayMidnight, daysAhead, startMin)
        }
        return start
    }

    /** Día ISO (1=Lun..7=Dom) de un [Calendar]. */
    fun isoDayOfWeek(cal: Calendar): Int =
        when (cal.get(Calendar.DAY_OF_WEEK)) {
            Calendar.SUNDAY -> 7
            else -> cal.get(Calendar.DAY_OF_WEEK) - 1
        }

    /** Día ISO de un instante local: el día en que cae una ocurrencia. */
    fun isoDayOfWeek(millis: Long): Int =
        isoDayOfWeek(Calendar.getInstance().apply { timeInMillis = millis })

    private fun occurrenceAt(todayMidnight: Calendar, daysAhead: Int, startMin: Int): Long {
        val occurrence = (todayMidnight.clone() as Calendar).apply {
            add(Calendar.DAY_OF_MONTH, daysAhead)
            set(Calendar.HOUR_OF_DAY, startMin / 60)
            set(Calendar.MINUTE, startMin % 60)
        }
        return occurrence.timeInMillis
    }

    /**
     * De todos los momentos, la última ocurrencia que ya terminó
     * ([NextPrev.previous]), la que toca ahora o después
     * ([NextPrev.next], incluye una en curso) y la que sigue a esa
     * ([NextPrev.later]).
     *
     * Si solo hay una actividad semanal, las tres celdas son sus tres
     * ocurrencias consecutivas (la pasada y las dos venideras), de modo que
     * el widget nunca quede medio vacío.
     */
    fun pickNextPrev(moments: List<Moment>, nowMillis: Long): NextPrev {
        val upcoming = mutableListOf<Occurrence>()
        val ended = mutableListOf<Occurrence>()
        for (moment in moments) {
            // Tres ventanas por momento: la más reciente (pudo terminar hace
            // menos de una semana) y las dos siguientes. Como la primera
            // empieza en o tras now-7d, las otras dos siempre son futuras.
            val dow = moment.dayOfWeek
            val startMin = moment.startMin
            var start = nextOccurrenceStart(dow, startMin, nowMillis - MILLIS_PER_WEEK)
            for (k in 0..2) {
                val end = start + durationMin(moment) * MILLIS_PER_MINUTE
                if (end > nowMillis) {
                    upcoming += Occurrence(moment, start, end)
                } else if (start <= nowMillis) {
                    ended += Occurrence(moment, start, end)
                }
                // Se avanza de semana en semana con el calendario local en vez
                // de sumar 7x24 h: en una semana con cambio de hora esa suma
                // dejaba la ocurrencia un día u otra hora distinta.
                if (k < 2) start = nextOccurrenceStart(dow, startMin, start + 1)
            }
        }
        upcoming.sortBy { it.startMillis }
        return NextPrev(
            previous = ended.maxByOrNull { it.endMillis },
            next = upcoming.getOrNull(0),
            later = upcoming.getOrNull(1),
        )
    }

    /**
     * Rejilla del widget semanal, con la misma estructura que la vista de la
     * app ([com.example.mysched.ui.horarios.weekly.WeeklyScheduleView]): una
     * fila por hora y una columna por día (ISO 1=Lun..7=Dom). Cada celda lleva
     * los momentos que **empiezan** en esa hora y día; la hora va en su propia
     * columna, así que la celda solo necesita el nombre.
     *
     * [hours] y [days] vienen recortados por los extremos: la primera y la
     * última fila siempre tienen un inicio, y lo mismo la primera y la última
     * columna, de modo que el widget no desperdicia sitio en franjas vacías.
     * Los huecos del medio sí se quedan: son los que dan a la rejilla su
     * correspondencia hora/día.
     */
    data class WeekGrid(
        /** Horas de las filas mostradas (inicio incluido, fin excluido). */
        val hours: List<Int>,
        /** Días ISO de las columnas mostradas, de menos a más. */
        val days: List<Int>,
        /** Fila-major: índice = fila * [days] + posición del día en [days]. */
        val cells: List<List<Moment>>,
        /** Horas recortadas por el tope de filas (0 si cabe todo). */
        val hiddenHours: Int,
    )

    /**
     * Horas entre el primer inicio y el último: de la hora en que algo empieza
     * por primera vez a la hora en que algo empieza por última. Una actividad
     * que se prolonga más allá no añade filas vacías.
     */
    fun weekHours(moments: List<Moment>): List<Int> {
        val starts = moments.map { (it.startMin.coerceIn(0, MINUTES_PER_DAY - 1)) / 60 }
        if (starts.isEmpty()) return emptyList()
        return (starts.min()..starts.max()).toList()
    }

    /** Días entre el primero y el último con momentos; los días sueltos del
     *  medio se conservan para no romper la correspondencia con la cabecera. */
    fun weekDays(moments: List<Moment>): List<Int> {
        val days = moments.map { it.dayOfWeek }.filter { it in 1..DAYS_IN_WEEK }
        if (days.isEmpty()) return emptyList()
        return (days.min()..days.max()).toList()
    }

    /** [weekHours] recortado a [maxRows] filas, con las celdas resueltas. */
    fun weekGrid(moments: List<Moment>, maxRows: Int): WeekGrid {
        val hours = weekHours(moments)
        val days = weekDays(moments)
        val shown = hours.take(maxRows.coerceAtLeast(0))
        val cells = ArrayList<List<Moment>>(shown.size * days.size)
        for (hour in shown) {
            for (day in days) {
                cells += moments
                    .filter { it.dayOfWeek == day && it.startMin / 60 == hour }
                    .sortedWith(compareBy({ it.startMin }, { it.id }))
            }
        }
        return WeekGrid(shown, days, cells, hours.size - shown.size)
    }
}
