package com.example.mysched.ui.horarios.weekly

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import android.util.AttributeSet
import android.util.TypedValue
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import androidx.core.graphics.withClip
import com.example.mysched.R
import com.example.mysched.data.prefs.AppPrefs
import com.example.mysched.util.minToHHMM
import com.google.android.material.color.MaterialColors
import com.google.android.material.R as MaterialR
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/**
 * Cuadrícula semanal: cabecera de horas a la izquierda, 7 columnas de día y
 * un recuadro por momento con **solo el nombre de la actividad**.
 *
 * Las horas mostradas salen de [weeklyHourRange] (la más baja y la última de
 * los datos). El alto total se mide según las filas para que el fragmento lo
 * meta en un ScrollView vertical; la anchura se reparte entre 7 columnas.
 *
 * Dos momentos del mismo día que se solapan en el tiempo no se pintan uno
 * encima del otro: se reparten el ancho de la columna en carriles.
 *
 * La geometría (rectángulos y textos) se calcula en [recomputeLayout], que se
 * ejecuta al cambiar los datos o el tamaño y **nunca durante el dibujado**:
 * asignar RectF/StaticLayout en [onDraw] genera basura en cada frame.
 *
 * Un toque sin arrastre sobre un bloque dispara [onBlockClick]; si el dedo se
 * mueve, el ScrollView padre intercepta y se lleva el scroll.
 */
class WeeklyScheduleView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : View(context, attrs, defStyleAttr) {

    var onBlockClick: ((WeeklyBlock) -> Unit)? = null

    private var blocks: List<WeeklyBlock> = emptyList()
    private val hourRange: WeeklyHourRange? get() = weeklyHourRange(blocks)

    private val density = resources.displayMetrics.density
    private val gutterWidth = resources.getDimension(R.dimen.weekly_time_gutter)
    private val hourHeight = HOUR_HEIGHT_DP * density
    private val verticalPad = VERTICAL_PAD_DP * density
    private val blockGapX = 2f * density
    private val blockGapY = 1.5f * density
    private val blockRadius = 6f * density
    private val textPad = 3f * density
    private val minBlockHeight = 24f * density
    private val laneInset = 0.75f * density
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop

    private val gridLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = max(1f, density * 0.5f)
        color = MaterialColors.getColor(
            this@WeeklyScheduleView, MaterialR.attr.colorOutlineVariant,
        )
    }

    private val hourLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = MaterialColors.getColor(
            this@WeeklyScheduleView, MaterialR.attr.colorOnSurfaceVariant,
        )
        textSize = sp(9f)
        typeface = Typeface.MONOSPACE
        textAlign = Paint.Align.RIGHT
    }

    private val blockPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = MaterialColors.getColor(
            this@WeeklyScheduleView, MaterialR.attr.colorPrimaryContainer,
        )
    }

    private val blockTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = MaterialColors.getColor(
            this@WeeklyScheduleView, MaterialR.attr.colorOnPrimaryContainer,
        )
        textSize = sp(10f)
    }

    /**
     * Resultado de [recomputeLayout] para un momento: su rectángulo y el texto
     * ya maquetado. El índice de la lista coincide con el de [blocks];
     * [block] queda `null` cuando el bloque no tiene hueco que dibujar.
     */
    private class Slot {
        val rect = RectF()
        var block: WeeklyBlock? = null
        var text: StaticLayout? = null
        var textTop = 0f
    }

    private val slots = ArrayList<Slot>()
    private var layoutValid = false

    // Buffers de la colocación, reutilizados entre pasadas.
    private val dayBlocks = ArrayList<WeeklyBlock>()
    private val lanePrev = ArrayList<Int>()

    private var downX = 0f
    private var downY = 0f
    private var pressedBlock: WeeklyBlock? = null

    init {
        setWillNotDraw(false)
    }

    private fun sp(value: Float): Float =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, value, resources.displayMetrics)

    fun setBlocks(newBlocks: List<WeeklyBlock>) {
        if (blocks == newBlocks) return
        blocks = newBlocks
        layoutValid = false
        requestLayout()
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = resolveSize(suggestedMinimumWidth, widthMeasureSpec)
        val range = hourRange
        val desiredHeight = if (range == null) {
            0
        } else {
            ceil(verticalPad * 2 + range.hourCount * hourHeight).toInt()
        }
        setMeasuredDimension(width, resolveSize(desiredHeight, heightMeasureSpec))
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        layoutValid = false
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val range = hourRange ?: return
        if (!layoutValid) recomputeLayout(range)
        val w = width.toFloat()
        val gridTop = verticalPad
        val gridBottom = gridTop + range.hourCount * hourHeight

        // Líneas horizontales (cada hora) y verticales (cada día).
        for (i in 0..range.hourCount) {
            val y = gridTop + i * hourHeight
            canvas.drawLine(gutterWidth, y, w, y, gridLinePaint)
        }
        for (d in 0..DAYS_PER_WEEK) {
            val x = gutterWidth + d * columnWidth(w)
            canvas.drawLine(x, gridTop, x, gridBottom, gridLinePaint)
        }

        // Marcas de hora en la columna izquierda, centradas en su línea.
        for (i in 0..range.hourCount) {
            val minutes = (range.startHour + i) * 60
            val y = gridTop + i * hourHeight
            val baseline = y - (hourLabelPaint.ascent() + hourLabelPaint.descent()) / 2f
            val clamped = baseline.coerceIn(
                -hourLabelPaint.ascent(),
                height - hourLabelPaint.descent(),
            )
            canvas.drawText(hourLabel(minutes), gutterWidth - 4f * density, clamped, hourLabelPaint)
        }

        // Recuadros: aquí solo se pinta, todo lo demás viene ya calculado.
        for (slot in slots) {
            if (slot.block == null) continue
            canvas.drawRoundRect(slot.rect, blockRadius, blockRadius, blockPaint)
            val layout = slot.text ?: continue
            canvas.withClip(slot.rect) {
                translate(slot.rect.left + textPad, slot.textTop)
                layout.draw(this)
            }
        }
    }

    /** Anchura de una columna de día para un ancho de vista dado. */
    private fun columnWidth(viewWidth: Float): Float = (viewWidth - gutterWidth) / DAYS_PER_WEEK

    /**
     * Resuelve la posición de cada bloque. Los del mismo día se agrupan en
     * clústeres de solapamiento y, dentro de un clúster, se asignan a carriles:
     * el ancho de la columna se reparte entre el número de carriles del clúster,
     * así dos momentos que coinciden en el tiempo nunca se tapan.
     */
    private fun recomputeLayout(range: WeeklyHourRange) {
        layoutValid = true
        while (slots.size < blocks.size) slots.add(Slot())
        for (slot in slots) {
            slot.block = null
            slot.text = null
        }
        val viewWidth = width
        if (viewWidth == 0 || viewWidth.toFloat() <= gutterWidth) return

        val dayWidth = columnWidth(viewWidth.toFloat())
        val gridTop = verticalPad
        val gridBottom = gridTop + range.hourCount * hourHeight
        var cursor = 0

        for (d in 1..DAYS_PER_WEEK) {
            dayBlocks.clear()
            for (b in blocks) if (b.dayOfWeek == d) dayBlocks.add(b)
            if (dayBlocks.isEmpty()) continue

            var seenCluster = -1
            for (placed in weeklyLanes(dayBlocks)) {
                if (placed.cluster != seenCluster) {
                    seenCluster = placed.cluster
                    lanePrev.clear()
                    repeat(placed.laneCount) { lanePrev.add(-1) }
                }
                cursor = place(placed, cursor, dayWidth, d, range, gridTop, gridBottom)
            }
        }
        buildTexts()
    }

    /**
     * Escribe el rectángulo de [placed] en `slots[slotIndex]` y devuelve el
     * índice libre siguiente. El ancho de la columna se divide entre los carriles
     * del clúster, y si el bloque del mismo carril que queda encima empezaba muy
     * cerca se le recorta el fondo en vez de solaparlos.
     */
    private fun place(
        placed: WeeklyPlaced,
        slotIndex: Int,
        dayWidth: Float,
        day: Int,
        range: WeeklyHourRange,
        gridTop: Float,
        gridBottom: Float,
    ): Int {
        val b = placed.block
        val start = b.clampedStartMin()
        val end = max(b.effectiveEndMin(), start)
        val top = gridTop + (start - range.startMin) / 60f * hourHeight + blockGapY
        if (top >= gridBottom) return slotIndex

        val lane = placed.lane
        val laneWidth = (dayWidth - 2f * blockGapX) / placed.laneCount
        val inset = if (placed.laneCount > 1) laneInset else 0f
        val base = gutterWidth + (day - 1) * dayWidth + blockGapX
        val x1 = base + lane * laneWidth + inset
        val x2 = base + (lane + 1) * laneWidth - inset

        var bottom = (gridTop + (end - range.startMin) / 60f * hourHeight - blockGapY)
            .coerceIn(top + 1f, gridBottom)

        val prev = lanePrev[lane]
        if (prev >= 0) {
            val prevRect = slots[prev].rect
            if (prevRect.bottom > top - blockGapY) {
                prevRect.bottom = max(prevRect.top + 1f, top - blockGapY)
            }
        }
        if (bottom - top < minBlockHeight) bottom = min(top + minBlockHeight, gridBottom)

        val slot = slots[slotIndex]
        slot.rect.set(x1, top, x2, bottom)
        slot.block = b
        lanePrev[lane] = slotIndex
        return slotIndex + 1
    }

    /** Maqueta el nombre de cada bloque ya con su rectángulo definitivo. */
    private fun buildTexts() {
        for (slot in slots) {
            val b = slot.block ?: continue
            // Si no cabe ni una línea se deja el recuadro vacío, sin borrarlo.
            slot.text = buildText(b.activityName, slot.rect, slot)
        }
    }

    /** Texto centrado en el recuadro, con tantas líneas como quepan y «…» si no cabe. */
    private fun buildText(text: String, rect: RectF, slot: Slot): StaticLayout? {
        if (text.isEmpty()) return null
        val availWidth = (rect.width() - textPad * 2).toInt()
        val availHeight = rect.height() - textPad * 2
        if (availWidth <= 0 || availHeight <= 0) return null
        // Con muchos carriles la columna queda tan estrecha que el nombre se
        // partiría a una letra por línea: se deja el recuadro sin texto, que
        // sigue siendo tocable para ver el momento.
        if (availWidth < minTextWidth(text)) return null

        val metrics = blockTextPaint.fontMetrics
        val lineHeight = metrics.descent - metrics.ascent
        val maxLines = max(1, floor(availHeight / lineHeight).toInt())
        val layout = StaticLayout.Builder.obtain(text, 0, text.length, blockTextPaint, availWidth)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setIncludePad(false)
            .setLineSpacing(0f, 1f)
            .setMaxLines(maxLines)
            .setEllipsize(TextUtils.TruncateAt.END)
            .build()
        slot.textTop = rect.top + textPad + max(0f, (availHeight - layout.height) / 2f)
        return layout
    }

    /**
     * Ancho a partir del cual merece la pena escribir [text]: lo que ocupan
     * [MIN_CHARS_PER_LINE] caracteres de su propio arranque, para que la medida
     * dependa de la fuente y del texto y no de unos dp fijos.
     */
    private fun minTextWidth(text: String): Float {
        val sample = min(text.length, 8)
        return blockTextPaint.measureText(text, 0, sample) / sample * MIN_CHARS_PER_LINE
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.x
                downY = event.y
                pressedBlock = blockAt(event.x, event.y)
                return pressedBlock != null
            }
            MotionEvent.ACTION_UP -> {
                val block = pressedBlock
                pressedBlock = null
                if (block != null &&
                    abs(event.x - downX) <= touchSlop &&
                    abs(event.y - downY) <= touchSlop
                ) {
                    performClick()
                    onBlockClick?.invoke(block)
                }
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                pressedBlock = null
            }
        }
        return super.onTouchEvent(event)
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    private fun blockAt(x: Float, y: Float): WeeklyBlock? {
        if (!layoutValid) hourRange?.let { recomputeLayout(it) }
        for (i in slots.indices.reversed()) {
            val slot = slots[i]
            val block = slot.block ?: continue
            if (slot.rect.contains(x, y)) return block
        }
        return null
    }

    /** 24:00 no lo admite [minToHHMM] (coacciona la hora a 23); se formatea aparte. */
    private fun hourLabel(minutes: Int): String {
        if (minutes >= MINUTES_PER_DAY) {
            return if (AppPrefs.use24h) "24:00" else "12:00 AM"
        }
        return minToHHMM(minutes)
    }

    private companion object {
        const val HOUR_HEIGHT_DP = 64f
        const val VERTICAL_PAD_DP = 12f

        /** Por debajo de este número de caracteres por línea el nombre no se entiende. */
        const val MIN_CHARS_PER_LINE = 5f
    }
}
