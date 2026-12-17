package com.example.mysched.widget

import android.content.Context
import com.example.mysched.R
import com.example.mysched.data.ScheduleDatabase
import com.example.mysched.data.ScheduleRepository
import com.example.mysched.data.entity.Moment
import com.example.mysched.data.prefs.ColorPrefs
import com.example.mysched.util.dayAbbrRes
import com.example.mysched.util.minToHHMM
import com.example.mysched.util.rangeLabel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Construye los modelos de los widgets leyendo la base de datos y los colores
 * de las actividades. Corre dentro de
 * [androidx.glance.appwidget.GlanceAppWidget.provideGlance] (coroutine fuera
 * del hilo principal), así que los composables Glance reciben solo texto y
 * colores ya resueltos.
 */
object WidgetLoader {

    /** Caracteres máximos del nombre en el widget pequeño y en la matriz. */
    private const val NEXT_TITLE_MAX = 26
    private const val WEEK_TITLE_MAX = 9

    /** Filas de la matriz (7 columnas x N); más allá se suma un «+N». */
    private const val WEEK_MAX_ROWS = 6

    /** Color de respaldo si una actividad no tiene (horario borrado, etc.). */
    private const val FALLBACK_COLOR = 0xFF9E9E9E.toInt()

    private data class Snapshot(
        val moments: List<Moment>,
        val names: Map<Long, String>,
        val colors: Map<Long, Int>,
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
            header = app.getString(R.string.widget_next_header),
            cells = cells,
            placeholder = if (cells.isEmpty()) app.getString(R.string.widget_empty) else null,
            palette = palette(app),
        )
    }

    suspend fun weekModel(context: Context): WeekWidgetModel = withContext(Dispatchers.IO) {
        val app = context.applicationContext
        val snap = snapshot(app)
        val columns = WidgetData.weekColumns(snap.moments)
        val today = Moment.todayIsoDay()
        val rows = (columns.values.maxOfOrNull { it.size } ?: 0).coerceAtMost(WEEK_MAX_ROWS)
        val headers = (1..7).map {
            WeekHeaderCell(app.getString(dayAbbrRes(it)), isToday = it == today)
        }
        // Fila-major: la matriz del grid rellena cada fila de lunes a domingo.
        val chips = (0 until rows).flatMap { row ->
            (1..7).map { day -> columns[day]?.getOrNull(row)?.let { chipFor(app, it, snap) } }
        }
        val hidden = columns.values.sumOf { (it.size - rows).coerceAtLeast(0) }
        WeekWidgetModel(
            header = app.getString(R.string.widget_week_header),
            headers = headers,
            chips = chips,
            rows = rows,
            hidden = hidden,
            moreText = if (hidden > 0) {
                app.resources.getQuantityString(R.plurals.widget_more, hidden, hidden)
            } else {
                ""
            },
            placeholder = if (rows == 0) app.getString(R.string.widget_empty) else null,
            palette = palette(app),
        )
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
        )
    }

    private fun chipFor(context: Context, moment: Moment, snap: Snapshot): WeekChip =
        WeekChip(
            timeLabel = minToHHMM(moment.startMin),
            title = WidgetData.abbreviate(
                snap.names[moment.activityId] ?: context.getString(R.string.widget_no_name),
                WEEK_TITLE_MAX,
            ),
            colorArgb = snap.colors[moment.activityId] ?: FALLBACK_COLOR,
        )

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
