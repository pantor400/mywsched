package com.example.mysched.widget

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.RemoteViews
import com.example.mysched.MainActivity
import com.example.mysched.R

/**
 * Construye los widgets con [RemoteViews] clásicos.
 *
 * El contenido se infla en el proceso del launcher, que solo admite las vistas
 * de su lista blanca (`LinearLayout`, `TextView`, … —`View` a secas no está—) y
 * resuelve cada acción de recurso contra `res/` de la app. Por eso los layouts
 * no pasan de un nivel de anidado y los colores llegan ya resueltos en
 * [WidgetLoader] (ARGB de `values/` o `values-night/`): ni tema ni atributos
 * `?attr/`, que aquí no existen. Ver [RemoteWidgetProvider].
 */
object WidgetRenderer {

    /** Sin color: [RemoteViews] no puede pasar `null`, se pasa transparente. */
    private const val TRANSPARENT = 0

    private val ROWS = intArrayOf(R.id.w_row1, R.id.w_row2, R.id.w_row3)
    private val BARS = intArrayOf(R.id.w_bar1, R.id.w_bar2, R.id.w_bar3)
    private val TITLES = intArrayOf(R.id.w_title1, R.id.w_title2, R.id.w_title3)
    private val SUBS = intArrayOf(R.id.w_sub1, R.id.w_sub2, R.id.w_sub3)

    private val WEEK_DAYS = intArrayOf(
        R.id.d1, R.id.d2, R.id.d3, R.id.d4, R.id.d5, R.id.d6, R.id.d7,
    )

    // Las siete celdas de una fila (widget_week_row), de lunes a domingo.
    private val ROW_CELLS = intArrayOf(R.id.c1, R.id.c2, R.id.c3, R.id.c4, R.id.c5, R.id.c6, R.id.c7)

    /** Las tres filas: anterior, próxima (resaltada) y siguiente. */
    fun nextViews(context: Context, model: NextWidgetModel): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_next)
        views.setTextViewText(R.id.w_header, model.header)
        views.setOnClickPendingIntent(R.id.w_root, openAppPendingIntent(context, 0, null))

        model.cells.forEachIndexed { index, cell ->
            if (index >= ROWS.size) return@forEachIndexed
            val palette = model.palette
            val foreground = if (cell.highlight) palette.onAccent else palette.body
            val secondary = if (cell.highlight) palette.onAccent else palette.dim
            views.setInt(
                ROWS[index],
                "setBackgroundResource",
                if (cell.highlight) R.drawable.widget_cell_accent else 0,
            )
            views.setInt(BARS[index], "setBackgroundColor", cell.colorArgb)
            views.setTextViewText(TITLES[index], cell.title)
            views.setTextColor(TITLES[index], foreground)
            views.setTextViewText(SUBS[index], "${cell.whenLabel} · ${cell.timeLabel}")
            views.setTextColor(SUBS[index], secondary)
            // Cada recuadro lleva a su día con su tarjeta abierta; el código de
            // petición distingue las tres filas, que comparten el mismo Intent.
            views.setOnClickPendingIntent(
                ROWS[index],
                openAppPendingIntent(
                    context,
                    REQUEST_MOMENT + index,
                    WidgetLaunch.momentBundle(cell.momentId, cell.dayIso),
                ),
            )
        }

        // Filas sin momento se quitan para que el hueco no corte las demás.
        for (index in model.cells.size until ROWS.size) {
            views.setViewVisibility(ROWS[index], View.GONE)
        }
        val placeholder = model.placeholder
        views.setViewVisibility(R.id.w_empty, if (placeholder != null) View.VISIBLE else View.GONE)
        views.setViewVisibility(
            R.id.w_header,
            if (model.cells.isEmpty() && placeholder == null) View.GONE else View.VISIBLE,
        )
        if (placeholder != null) views.setTextViewText(R.id.w_empty, placeholder)
        return views
    }

    /**
     * La rejilla semanal: cabecera de días y una fila por hora añadida a
     * `wk_body`. Como RemoteViews no puede inventar ids, cada fila se construye
     * con su propio [RemoteViews] sobre `widget_week_row`.
     *
     * `removeAllViews` antes de añadir es obligatorio: al cambiar el tamaño el
     * launcher re-aplica estas acciones sobre la vista que ya está en pantalla
     * en vez de reinflarla, y sin limpiarlas las filas se iban acumulando (se
     * repetían las horas).
     *
     * Se ocultan las columnas de los días recortados en los extremos
     * ([WeekWidgetModel.visibleDays]); a diferencia de las celdas vacías del
     * medio, ahí sí conviene que el peso se reparta: quedan columnas más anchas.
     */
    fun weekViews(context: Context, model: WeekWidgetModel): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_week)
        views.setTextViewText(R.id.wk_header, model.header)
        views.removeAllViews(R.id.wk_body)
        views.setOnClickPendingIntent(
            R.id.wk_root,
            openAppPendingIntent(context, REQUEST_WEEK, WidgetLaunch.weekBundle(model.scheduleId)),
        )

        val visible = model.visibleDays.toSet()
        model.headers.forEachIndexed { index, header ->
            val day = model.visibleDays.getOrNull(index) ?: return@forEachIndexed
            if (day !in 1..WEEK_DAYS.size) return@forEachIndexed
            views.setTextViewText(WEEK_DAYS[day - 1], header.label)
            views.setTextColor(
                WEEK_DAYS[day - 1],
                if (header.isToday) model.palette.accent else model.palette.dim,
            )
        }
        for (day in 1..WEEK_DAYS.size) {
            if (day !in visible) views.setViewVisibility(WEEK_DAYS[day - 1], View.GONE)
        }

        for (row in model.rows) {
            val rowViews = RemoteViews(context.packageName, R.layout.widget_week_row)
            rowViews.setTextViewText(R.id.wk_hour, row.label)
            model.visibleDays.forEachIndexed { index, day ->
                if (day !in 1..ROW_CELLS.size) return@forEachIndexed
                val id = ROW_CELLS[day - 1]
                val cell = row.cells.getOrNull(index)
                rowViews.setTextViewText(id, cell?.text.orEmpty())
                rowViews.setInt(id, "setBackgroundColor", cell?.colorArgb ?: TRANSPARENT)
                rowViews.setTextColor(
                    id,
                    cell?.let { WidgetData.contrastOn(it.colorArgb) } ?: TRANSPARENT,
                )
            }
            for (day in 1..ROW_CELLS.size) {
                if (day !in visible) rowViews.setViewVisibility(ROW_CELLS[day - 1], View.GONE)
            }
            views.addView(R.id.wk_body, rowViews)
        }

        // El «+N horas más» y el aviso de vacío van también dentro de wk_body:
        // como hijos del contenedor con peso se centran con las filas en vez de
        // quedarse pegados al borde inferior.
        if (model.hidden > 0) {
            val moreViews = RemoteViews(context.packageName, R.layout.widget_week_more)
            moreViews.setTextViewText(R.id.wk_more, model.moreText)
            views.addView(R.id.wk_body, moreViews)
        }
        model.placeholder?.let { text ->
            val emptyViews = RemoteViews(context.packageName, R.layout.widget_week_empty)
            emptyViews.setTextViewText(R.id.wk_empty, text)
            views.addView(R.id.wk_body, emptyViews)
        }
        return views
    }

    /**
     * [Intent] explícito a [MainActivity] con las extras de [WidgetLaunch].
     * [requestCode] tiene que ser distinto por fila: dos acciones con el mismo
     * código y `FLAG_UPDATE_CURRENT` compartirían el PendingIntent y la última
     * fila ganaría sobre las demás. NEW_TASK porque lo lanza el host, y
     * SINGLE_TOP para que una app ya abierta reciba `onNewIntent` en vez de
     * recrearse y perder la pestaña en la que estaba.
     */
    private fun openAppPendingIntent(
        context: Context,
        requestCode: Int,
        extras: Bundle?,
    ): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
            extras?.let { putExtras(it) }
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }

    private const val REQUEST_MOMENT = 10
    private const val REQUEST_WEEK = 20
}
