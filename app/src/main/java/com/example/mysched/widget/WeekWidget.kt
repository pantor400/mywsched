package com.example.mysched.widget

import android.content.Context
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
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import com.example.mysched.R

/**
 * Widget grande: la semana completa como matriz de 7 columnas (Lun..Dom) y una
 * fila por momento. Cada chip lleva hora + nombre sobre el color de su
 * actividad, el mismo de la app; la columna de hoy se resalta en la cabecera.
 * Tocar abre la app.
 */
class WeekWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val model = WidgetLoader.weekModel(context)
        provideContent { WeekContent(model, openAppAction(context)) }
    }
}

class WeekWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = WeekWidget()

    /** Primer widget colocado: programa el refresco periódico. */
    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        WidgetUpdater.onWidgetAdded(context)
    }
}

/** Columnas de la matriz (Lun..Dom). */
private const val DAYS_IN_WEEK = 7

/** Alto de una fila de la matriz: dos líneas de 8 sp con su padding. */
private val ChipHeight = 28.dp

@Composable
private fun WeekContent(model: WeekWidgetModel, open: Action) {
    val palette = model.palette
    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(
                ImageProvider(R.drawable.widget_background),
                ContentScale.Fit,
            )
            .padding(7.dp)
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
        Spacer(modifier = GlanceModifier.height(5.dp))
        Row(modifier = GlanceModifier.fillMaxWidth()) {
            model.headers.forEach { header ->
                Text(
                    text = header.label,
                    modifier = GlanceModifier.defaultWeight(),
                    maxLines = 1,
                    style = TextStyle(
                        color = providerFor(if (header.isToday) palette.accent else palette.dim),
                        fontSize = 9.sp,
                        fontWeight = if (header.isToday) FontWeight.Bold else FontWeight.Normal,
                        textAlign = TextAlign.Center,
                    ),
                )
            }
        }
        Spacer(modifier = GlanceModifier.height(4.dp))
        val placeholder = model.placeholder
        if (placeholder != null) {
            Text(
                text = placeholder,
                modifier = GlanceModifier.fillMaxWidth(),
                style = TextStyle(color = providerFor(palette.dim), fontSize = 10.sp),
            )
        } else {
            // El modelo viene plano en orden fila-major; por filas de 7 días.
            model.chips.chunked(DAYS_IN_WEEK).forEach { row ->
                Row(modifier = GlanceModifier.fillMaxWidth()) {
                    // defaultWeight() solo existe dentro de RowScope: se le pasa
                    // el modifier ya pesado a cada celda.
                    row.forEach { chip -> WeekCell(chip, GlanceModifier.defaultWeight()) }
                }
                Spacer(modifier = GlanceModifier.height(2.dp))
            }
            if (model.hidden > 0) {
                Text(
                    text = model.moreText,
                    style = TextStyle(color = providerFor(palette.dim), fontSize = 9.sp),
                )
            }
        }
    }
}

@Composable
private fun WeekCell(chip: WeekChip?, modifier: GlanceModifier) {
    if (chip == null) {
        Spacer(modifier = modifier.height(ChipHeight))
        return
    }
    val onChip = providerFor(WidgetData.contrastOn(chip.colorArgb))
    Column(
        modifier = modifier
            .height(ChipHeight)
            .background(chip.colorArgb)
            .padding(horizontal = 1.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = chip.timeLabel,
            maxLines = 1,
            style = TextStyle(color = onChip, fontSize = 8.sp, fontWeight = FontWeight.Bold),
        )
        Text(
            text = chip.title,
            maxLines = 1,
            style = TextStyle(color = onChip, fontSize = 8.sp),
        )
    }
}
