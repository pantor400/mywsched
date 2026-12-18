package io.github.pantor400.mysched.ui.horarios.weekly

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.util.AttributeSet
import android.util.TypedValue
import android.view.View
import io.github.pantor400.mysched.data.prefs.AppPrefs
import io.github.pantor400.mysched.util.minToHHMM
import com.google.android.material.color.MaterialColors
import com.google.android.material.R as MaterialR
import kotlin.math.ceil

/**
 * Columna de horas de la vista semanal: las marcas que antes dibujaba
 * [WeeklyScheduleView] a la izquierda.
 *
 * Vive **fuera** del scroll horizontal, así que se queda fija cuando los días
 * se deslizan (igual que la cabecera de días se queda fija al desplazarse en
 * vertical). El fragmento la traslada en vertical con `translationY` para que
 * siga alineada con las filas de la cuadrícula; es más alta que su contenedor
 * y el padre la recorta.
 */
class WeeklyHourGutterView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : View(context, attrs, defStyleAttr) {

    private var range: WeeklyHourRange? = null

    private val density = resources.displayMetrics.density
    private val hourHeight = WEEKLY_HOUR_HEIGHT_DP * density
    private val verticalPad = WEEKLY_VERTICAL_PAD_DP * density

    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = MaterialColors.getColor(
            this@WeeklyHourGutterView, MaterialR.attr.colorOnSurfaceVariant,
        )
        textSize = sp(9f)
        typeface = Typeface.MONOSPACE
        textAlign = Paint.Align.RIGHT
    }

    init {
        setWillNotDraw(false)
    }

    private fun sp(value: Float): Float =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, value, resources.displayMetrics)

    fun setRange(newRange: WeeklyHourRange?) {
        if (range == newRange) return
        range = newRange
        requestLayout()
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val r = range
        val desiredHeight = if (r == null) {
            0
        } else {
            ceil(verticalPad * 2 + r.hourCount * hourHeight).toInt()
        }
        // La altura no se recorta al viewport a propósito: esta vista mide más
        // que su contenedor y se mueve con translationY, recortada por el padre.
        setMeasuredDimension(resolveSize(suggestedMinimumWidth, widthMeasureSpec), desiredHeight)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val r = range ?: return
        for (i in 0..r.hourCount) {
            val minutes = (r.startHour + i) * 60
            val y = verticalPad + i * hourHeight
            val baseline = y - (labelPaint.ascent() + labelPaint.descent()) / 2f
            canvas.drawText(hourLabel(minutes), width - 4f * density, baseline, labelPaint)
        }
    }

    /** 24:00 no lo admite [minToHHMM] (coacciona la hora a 23); se formatea aparte. */
    private fun hourLabel(minutes: Int): String {
        if (minutes >= MINUTES_PER_DAY) {
            return if (AppPrefs.use24h) "24:00" else "12:00 AM"
        }
        return minToHHMM(minutes)
    }
}