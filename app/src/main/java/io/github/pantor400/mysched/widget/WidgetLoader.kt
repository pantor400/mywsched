package io.github.pantor400.mysched.widget

import android.content.Context
import io.github.pantor400.mysched.R
import io.github.pantor400.mysched.data.ScheduleDatabase
import io.github.pantor400.mysched.data.ScheduleRepository
import io.github.pantor400.mysched.data.entity.Moment
import io.github.pantor400.mysched.data.prefs.ColorPrefs
import io.github.pantor400.mysched.util.dayAbbrRes
import io.github.pantor400.mysched.util.minToHHMM
import io.github.pantor400.mysched.util.rangeLabel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Construye los modelos de los widgets leyendo la base de datos y los colores
 * de las actividades. Corre en una coroutine fuera del hilo principal (en
 * [RemoteWidgetProvider]), de modo que el layout recibe solo texto y colores ya
 * resueltos.
 */
object WidgetLoader {

    /** Caracteres máximos del nombre en el widget pequeño. */
    private const val NEXT_TITLE_MAX = 26

    /** Horas de la línea temporal semanal. Es un tope de alto, no de datos: lo
     *  que queda por encima se anuncia con «+N horas más». */
    private const val WEEK_MAX_HOURS = 10

    /** Caracteres máximos del nombre de horario en el título del widget. */
    private const val SCHEDULE_NAME_MAX = 18

    /** Color de respaldo si una actividad no tiene (horario borrado, etc.). */
    private const val FALLBACK_COLOR = 0xFF9E9E9E.toInt()

    private data class Snapshot(
        val moments: List<Moment>,
        val names: Map<Long, String>,
        val colors: Map<Long, Int>,
        /** activityId -> scheduleId, para poder pintar un solo horario. */
        val scheduleOf: Map<Long, Long>,
    )

    suspend fun nextModel(context: Context): NextWidgetModel = withContext(Dispatchers.IO) {
        val app = context.applicationContext
        val snap = snapshot(app)
        val now = System.currentTimeMillis()
        val picked = WidgetData.pickNextPrev(snap.moments, now)
        val cells = buildList {
            picked.previous?.let { add(cellFor(app, it, snap, now, highlight = false, running = false)) }
            picked.next?.let {
                add(cellFor(app, it, snap, now, highlight = true, running = it.startMillis <= now))
            }
            picked.later?.let { add(cellFor(app, it, snap, now, highlight = false, running = false)) }
        }
        NextWidgetModel(
            cells = cells,
            placeholder = if (cells.isEmpty()) app.getString(R.string.widget_empty) else null,
            palette = palette(app),
        )
    }

    /**
     * Línea temporal de [scheduleId] (0 = todos los horarios). El título es el
     * nombre del horario elegido, para distinguir dos widgets colocados.
     */
    suspend fun weekModel(context: Context, scheduleId: Long): WeekWidgetModel =
        withContext(Dispatchers.IO) {
            val app = context.applicationContext
            val snap = snapshot(app)
            val moments = if (scheduleId == 0L) {
                snap.moments
            } else {
                snap.moments.filter { snap.scheduleOf[it.activityId] == scheduleId }
            }
            val range = WidgetData.weekRange(moments, WEEK_MAX_HOURS)
            val days = WidgetData.weekDays(moments)
            val startMin = range.startHour * 60
            val endMin = range.endHour * 60
            val today = Moment.todayIsoDay()
            val headers = days.map {
                WeekHeaderCell(app.getString(dayAbbrRes(it)), isToday = it == today)
            }
            val columns = days.map { day ->
                WidgetData.weekSpans(moments, day, startMin, endMin)
                    .map { span -> blockFor(app, span, snap) }
            }
            WeekWidgetModel(
                header = scheduleName(app, scheduleId),
                headers = headers,
                hourLabels = (range.startHour until range.endHour).map { minToHHMM(it * 60) },
                columns = columns,
                rangeStartMin = startMin,
                rangeEndMin = endMin,
                visibleDays = days,
                scheduleId = scheduleId,
                hidden = range.hiddenHours,
                moreText = if (range.hiddenHours > 0) {
                    app.resources.getQuantityString(
                        R.plurals.widget_more, range.hiddenHours, range.hiddenHours,
                    )
                } else {
                    ""
                },
                placeholder =
                    if (range.isEmpty) app.getString(R.string.widget_empty) else null,
                palette = palette(app),
            )
        }

    /** Nombre del horario elegido; el título de siempre si se pintan todos. */
    private suspend fun scheduleName(context: Context, scheduleId: Long): String {
        if (scheduleId == 0L) return context.getString(R.string.widget_week_header)
        val repo = ScheduleRepository(ScheduleDatabase.get(context))
        val name = runCatching { repo.findSchedule(scheduleId)?.name }
            .getOrNull()?.trim()?.takeIf { it.isNotEmpty() }
            ?: return context.getString(R.string.widget_week_header)
        return WidgetData.abbreviate(name, SCHEDULE_NAME_MAX)
    }

    /** Horarios que se pueden elegir para un widget; vacío si no hay ninguno. */
    suspend fun scheduleChoices(context: Context): List<Pair<Long, String>> =
        withContext(Dispatchers.IO) {
            val app = context.applicationContext
            ScheduleRepository(ScheduleDatabase.get(app)).findSchedulesSnapshot()
                .map { it.id to it.name.trim().ifEmpty { app.getString(R.string.widget_no_name) } }
        }

    private suspend fun snapshot(context: Context): Snapshot {
        // Se accede al singleton de Room directamente: el widget puede componerse
        // en un proceso donde MySchedApp aún no expone su repositorio.
        val repo = ScheduleRepository(ScheduleDatabase.get(context))
        val activities = repo.snapshotActivities()
        return Snapshot(
            moments = repo.snapshotMoments(),
            names = activities.associate { it.id to it.name },
            colors = ColorPrefs.effectiveColors(context, activities),
            scheduleOf = activities.associate { it.id to it.scheduleId },
        )
    }

    private fun cellFor(
        context: Context,
        occurrence: WidgetData.Occurrence,
        snap: Snapshot,
        nowMillis: Long,
        highlight: Boolean,
        running: Boolean,
    ): MomentCell {
        val moment = occurrence.moment
        val dayOffset = WidgetData.daysFromToday(occurrence.startMillis, nowMillis)
        return MomentCell(
            title = label(context, snap, moment),
            whenLabel = when {
                running -> context.getString(R.string.widget_now)
                dayOffset == 0 -> context.getString(R.string.widget_today)
                dayOffset == 1 -> context.getString(R.string.widget_tomorrow)
                else -> context.getString(dayAbbrRes(moment.dayOfWeek))
            },
            timeLabel = rangeLabel(moment.startMin, moment.endMin),
            colorArgb = snap.colors[moment.activityId] ?: FALLBACK_COLOR,
            highlight = highlight,
            momentId = moment.id,
            dayIso = moment.dayOfWeek,
        )
    }

    /**
     * Bloque de un día: si varios momentos se solapan se unen en el mismo texto,
     * con el color del primero. Cada nombre pasa por [WidgetData.cellName], que es
     * el recorte pensado para ~8 caracteres por línea; `ellipsize` solo actúa si el
     * conjunto entero no cabe.
     */
    private fun blockFor(context: Context, span: WidgetData.WeekSpan, snap: Snapshot): WeekBlockCell {
        val first = span.moments.first()
        return WeekBlockCell(
            text = span.moments.joinToString(" · ") { moment ->
                WidgetData.cellName(
                    snap.names[moment.activityId] ?: context.getString(R.string.widget_no_name),
                )
            },
            colorArgb = snap.colors[first.activityId] ?: FALLBACK_COLOR,
            startMin = span.startMin,
            endMin = span.endMin,
        )
    }

    private fun label(context: Context, snap: Snapshot, moment: Moment): String =
        WidgetData.abbreviate(
            snap.names[moment.activityId] ?: context.getString(R.string.widget_no_name),
            NEXT_TITLE_MAX,
        )

    private fun palette(context: Context) = WidgetPalette(
        surface = context.getColor(R.color.widget_surface),
        title = context.getColor(R.color.widget_title),
        body = context.getColor(R.color.widget_body),
        dim = context.getColor(R.color.widget_dim),
        accent = context.getColor(R.color.widget_accent),
        onAccent = context.getColor(R.color.widget_on_accent),
    )
}
