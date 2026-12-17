package com.example.mysched.widget

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.ImageProvider
import androidx.glance.action.Action
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import com.example.mysched.MainActivity
import com.example.mysched.R

/**
 * Widget pequeño: tres filas —la actividad que ya terminó, la que toca (en un
 * fondo de acento, más grande) y la siguiente—. Tocar cualquier parte abre la
 * app. Los datos los calcula [WidgetLoader] y se refrescan con
 * [WidgetUpdater].
 */
class NextMomentsWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val model = WidgetLoader.nextModel(context)
        provideContent { NextMomentsContent(model, openAppAction(context)) }
    }
}

class NextMomentsWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = NextMomentsWidget()

    /** Primer widget colocado: sin esto, el refresco de 15 min no existiría. */
    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        WidgetUpdater.onWidgetAdded(context)
    }
}

/** Intent explícito a [MainActivity]; NEW_TASK porque lo lanza el host del widget. */
internal fun openAppAction(context: Context): Action = actionStartActivity(
    Intent(context, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
    },
)

@Composable
private fun NextMomentsContent(model: NextWidgetModel, open: Action) {
    val palette = model.palette
    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(
                ImageProvider(R.drawable.widget_background),
                ContentScale.Fit,
            )
            .padding(8.dp)
            .clickable(open),
        verticalAlignment = Alignment.Top,
        horizontalAlignment = Alignment.Start,
    ) {
        Text(
            text = model.header,
            style = TextStyle(
                color = providerFor(palette.title),
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
            ),
        )
        Spacer(modifier = GlanceModifier.height(6.dp))
        val placeholder = model.placeholder
        if (placeholder != null) {
            Text(
                text = placeholder,
                modifier = GlanceModifier.fillMaxWidth(),
                style = TextStyle(color = providerFor(palette.dim), fontSize = 11.sp),
            )
        } else {
            model.cells.forEachIndexed { index, cell ->
                if (index > 0) Spacer(modifier = GlanceModifier.height(4.dp))
                MomentCellRow(cell, palette)
            }
        }
    }
}

@Composable
private fun MomentCellRow(cell: MomentCell, palette: WidgetPalette) {
    val foreground = if (cell.highlight) palette.onAccent else palette.body
    val secondary = if (cell.highlight) palette.onAccent else palette.dim
    Row(
        modifier = GlanceModifier
            .fillMaxWidth()
            .then(
                if (cell.highlight) {
                    GlanceModifier.background(
                        ImageProvider(R.drawable.widget_cell_accent),
                        ContentScale.Fit,
                    )
                } else {
                    GlanceModifier
                },
            )
            .padding(start = 6.dp, end = 8.dp, top = 5.dp, bottom = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Barra del color de la actividad: enlaza el widget con la app.
        Spacer(modifier = GlanceModifier.width(4.dp).height(26.dp).background(cell.colorArgb))
        Spacer(modifier = GlanceModifier.width(8.dp))
        Column(modifier = GlanceModifier.defaultWeight()) {
            Text(
                text = cell.title,
                maxLines = 1,
                style = TextStyle(
                    color = providerFor(foreground),
                    fontSize = if (cell.highlight) 14.sp else 12.sp,
                    fontWeight = if (cell.highlight) {
                        FontWeight.Bold
                    } else {
                        FontWeight.Medium
                    },
                ),
            )
            Text(
                text = "${cell.whenLabel} · ${cell.timeLabel}",
                maxLines = 1,
                style = TextStyle(
                    color = providerFor(secondary),
                    fontSize = 10.sp,
                    textAlign = TextAlign.Start,
                ),
            )
        }
    }
}
