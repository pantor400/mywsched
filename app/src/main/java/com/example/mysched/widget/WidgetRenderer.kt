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

    // Las siete columnas de día (widget_week); se usan por posición, no por día:
    // el modelo ya recorta los extremos y sus cabeceras van en el mismo orden.
    private val WEEK_COLS = intArrayOf(
        R.id.wk_col1, R.id.wk_col2, R.id.wk_col3, R.id.wk_col4,
        R.id.wk_col5, R.id.wk_col6, R.id.wk_col7,
    )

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
     * La línea temporal semanal: una etiqueta por franja horaria añadida a
     * `wk_gutter` y, en cada columna de día, huecos y bloques añadidos a `wk_colN`
     * con el alto en píxeles que corresponde a su duración.
     *
     * `removeAllViews` antes de añadir es obligatorio en cada contenedor: al
     * cambiar el tamaño el launcher re-aplica estas acciones sobre la vista que ya
     * está en pantalla en vez de reinflarla, y sin limpiarlas se repetían las horas.
     *
     * Se ocultan las columnas sobrantes ([WeekWidgetModel.visibleDays]); a
     * diferencia de los huecos del medio, ahí sí conviene que el peso se reparta:
     * quedan columnas más anchas.
     */
    fun weekViews(context: Context, model: WeekWidgetModel): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_week)
        views.setTextViewText(R.id.wk_header, model.header)
        views.setOnClickPendingIntent(
            R.id.wk_root,
            openAppPendingIntent(context, REQUEST_WEEK, WidgetLaunch.weekBundle(model.scheduleId)),
        )
        views.removeAllViews(R.id.wk_gutter)
        views.removeAllViews(R.id.wk_foot)
        WEEK_COLS.forEach { views.removeAllViews(it) }

        model.headers.forEachIndexed { position, header ->
            if (position >= WEEK_DAYS.size) return@forEachIndexed
            val id = WEEK_DAYS[position]
            views.setTextViewText(id, header.label)
            views.setTextColor(
                id,
                if (header.isToday) model.palette.accent else model.palette.dim,
            )
        }
        for (position in model.headers.size until WEEK_DAYS.size) {
            views.setViewVisibility(WEEK_DAYS[position], View.GONE)
            views.setViewVisibility(WEEK_COLS[position], View.GONE)
        }

        val hourPx = context.resources.getDimensionPixelSize(R.dimen.widget_week_hour_height)
        model.hourLabels.forEach { label ->
            val hour = RemoteViews(context.packageName, R.layout.widget_week_hour)
            hour.setTextViewText(R.id.wk_hour, label)
            views.addView(R.id.wk_gutter, hour)
        }

        // Minutos a píxeles sobre una sola escala: cada posición se redondea contra
        // el inicio de la franja, nunca acumulando las anteriores, para que la
        // columna no se despegue de las horas aunque los bloques sean de 90 minutos.
        //
        // El bloque se dibuja [gapPx] más corto que su tramo para que se lea separado
        // del de abajo, y esa diferencia se devuelve a la columna con un hueco: así el
        // siguiente bloque vuelve a caer sobre su hora en vez de irse subiendo bloque a
        // bloque (sin ese hueco de compensación, con seis bloques la cola de la tarde
        // llegaba 24 px antes que la columna de horas).
        val totalMinutes = model.rangeEndMin - model.rangeStartMin
        val totalPx = model.hourLabels.size * hourPx
        val gapPx = (2 * context.resources.displayMetrics.density).toInt().coerceAtLeast(1)
        model.columns.forEachIndexed { position, blocks ->
            if (position >= WEEK_COLS.size) return@forEachIndexed
            val column = WEEK_COLS[position]
            var cursor = 0
            blocks.forEach { block ->
                val top = minuteToPx(block.startMin - model.rangeStartMin, totalMinutes, totalPx)
                val bottom = minuteToPx(block.endMin - model.rangeStartMin, totalMinutes, totalPx)
                if (top > cursor) views.addView(column, slotViews(context, top - cursor))
                if (bottom > top) {
                    val height = (bottom - top - gapPx).coerceAtLeast(1)
                    val lines = if (height >= hourPx * 3 / 4) 2 else 1
                    views.addView(column, blockViews(context, block, height, lines))
                    cursor = top + height
                    if (bottom > cursor) views.addView(column, slotViews(context, bottom - cursor))
                }
                cursor = bottom
            }
            if (totalPx > cursor) views.addView(column, slotViews(context, totalPx - cursor))
        }

        // El «+N horas más» y el aviso de vacío van también dentro del bloque
        // centrado: así se centran con la rejilla en vez de quedarse pegados al
        // borde inferior.
        if (model.hidden > 0) {
            val moreViews = RemoteViews(context.packageName, R.layout.widget_week_more)
            moreViews.setTextViewText(R.id.wk_more, model.moreText)
            views.addView(R.id.wk_foot, moreViews)
        }
        model.placeholder?.let { text ->
            val emptyViews = RemoteViews(context.packageName, R.layout.widget_week_empty)
            emptyViews.setTextViewText(R.id.wk_empty, text)
            views.addView(R.id.wk_foot, emptyViews)
        }
        return views
    }

    /** Proporción de [minutes] sobre la franja pintada, en píxeles. */
    private fun minuteToPx(minutes: Int, totalMinutes: Int, totalPx: Int): Int =
        if (totalMinutes <= 0) 0 else (minutes.toLong() * totalPx / totalMinutes).toInt()

    /** Bloque de una actividad: su nombre sobre su color, a la altura de su duración. */
    private fun blockViews(
        context: Context,
        cell: WeekBlockCell,
        heightPx: Int,
        lines: Int,
    ): RemoteViews {
        val views = cellViews(context, heightPx)
        views.setTextViewText(R.id.wk_cell, cell.text)
        views.setInt(R.id.wk_cell, "setBackgroundColor", cell.colorArgb)
        views.setTextColor(R.id.wk_cell, WidgetData.contrastOn(cell.colorArgb))
        views.setInt(R.id.wk_cell, "setMaxLines", lines)
        return views
    }

    /** Hueco entre bloques: mismo alto variable, sin color ni texto. */
    private fun slotViews(context: Context, heightPx: Int): RemoteViews {
        val views = cellViews(context, heightPx)
        views.setInt(R.id.wk_cell, "setBackgroundColor", TRANSPARENT)
        return views
    }

    /**
     * `setHeight` en píxeles: [android.widget.TextView] lo expone anotado como
     * `@RemotableViewMethod` desde API 1, así que se puede dar un alto exacto a una
     * vista añadida por `addView` sin depender de las APIs de layout params de la
     * 31. El layout del `TextView` es `wrap_content` a propósito: un alto fijo en el
     * XML ganaría sobre el método.
     */
    private fun cellViews(context: Context, heightPx: Int): RemoteViews =
        RemoteViews(context.packageName, R.layout.widget_week_cell).apply {
            setInt(R.id.wk_cell, "setHeight", heightPx)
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
