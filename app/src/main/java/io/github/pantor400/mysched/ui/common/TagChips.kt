package io.github.pantor400.mysched.ui.common

import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import io.github.pantor400.mysched.R

/**
 * Dibuja un conjunto de [tags] como chips dentro de [group].
 *
 * - Si [closable] = true, cada chip muestra la X y dispara [onRemove] al pulsarla.
 * - Si [onAdd] no es nulo, se añade al final un chip "+ etiqueta" que lo invoca.
 * - [extraTags] se dibuja después de [tags] en tono deshabilitado (para herencia); no es closeable.
 * - [maxVisible] acota el total de chips de contenido (tags + extraTags). Si
 *   se supera, se recorta y se añade un chip "…" al final. `0` = sin límite.
 */
fun renderTags(
    group: ChipGroup,
    tags: List<String>,
    extraTags: List<String> = emptyList(),
    closable: Boolean = false,
    onRemove: (String) -> Unit = {},
    onAdd: (() -> Unit)? = null,
    maxVisible: Int = 0,
) {
    val ctx: Context = group.context
    group.removeAllViews()
    val inflater = LayoutInflater.from(ctx)

    val capped = maxVisible > 0 && (tags.size + extraTags.size) > maxVisible
    val visibleOwn: List<String>
    val visibleExtra: List<String>
    if (capped) {
        visibleOwn = tags.take(maxVisible)
        visibleExtra = if (visibleOwn.size < maxVisible) {
            extraTags.take(maxVisible - visibleOwn.size)
        } else emptyList()
    } else {
        visibleOwn = tags
        visibleExtra = extraTags
    }

    visibleOwn.forEach { tag ->
        val chip = inflater.inflate(R.layout.chip_tag, group, false) as Chip
        chip.text = tag
        chip.isCloseIconVisible = closable
        chip.isClickable = true
        if (closable) {
            chip.setOnCloseIconClickListener { onRemove(tag) }
        }
        group.addView(chip)
    }
    visibleExtra.forEach { tag ->
        val chip = inflater.inflate(R.layout.chip_tag, group, false) as Chip
        chip.text = tag
        chip.isCloseIconVisible = false
        chip.isClickable = false
        chip.alpha = 0.6f
        group.addView(chip)
    }
    if (capped) {
        drawMoreChip(inflater, group)
    }
    if (onAdd != null) {
        val chip = inflater.inflate(R.layout.chip_tag_add, group, false) as Chip
        chip.setText(R.string.schedule_add_tag)
        chip.setOnClickListener { onAdd() }
        group.addView(chip)
    }
}

/**
 * Variante "predictiva": en lugar de un máximo fijo de chips, mide el ancho
 * de cada chip y simula su colocación en hasta [maxRows] filas. Si la lista
 * completa cabe, se dibuja entera; si no, se dibujan sólo los chips que
 * caben junto con un chip "…" (que no cuenta como etiqueta), garantizando
 * que nada queda recortado por el borde.
 *
 * Se pinta de forma síncrona: si el [group] ya tiene layout se usa su ancho
 * real (vistas recicladas); si no, se deduce restando [reservedWidthDp]
 * (suma determinista de paddings/márgenes del item: RecyclerView 12dp×2 +
 * márgenes de la card + padding interno + columnas/columna reservada) al
 * ancho de pantalla. Evita el doble pintado del `View.post`, que provocaba
 * el parpadeo «… → reposición» al hacer scroll.
 */
fun renderTagsFitted(
    group: ChipGroup,
    tags: List<String>,
    extraTags: List<String> = emptyList(),
    maxRows: Int = 2,
    reservedWidthDp: Float = 64f,
) {
    (group.tag as? Runnable)?.let { group.removeCallbacks(it) }
    group.tag = null

    val padH = group.paddingLeft + group.paddingRight
    val avail = if (group.width > 0) {
        group.width - padH
    } else {
        val res = group.resources
        val reservedPx = (reservedWidthDp * res.displayMetrics.density).toInt()
        res.displayMetrics.widthPixels - reservedPx - padH
    }
    if (avail <= 0) {
        // Caso extremo (pantalla inusualmente estrecha): límite conservador.
        renderTags(group, tags, extraTags, maxVisible = 3)
        return
    }
    val plan = planFitting(group, tags, extraTags, avail, maxRows)
    drawChips(group, plan.own, plan.extra, plan.overflow)
}

private class ChipPlan(val own: List<String>, val extra: List<String>, val overflow: Boolean)

private fun planFitting(
    group: ChipGroup,
    tags: List<String>,
    extras: List<String>,
    avail: Int,
    maxRows: Int,
): ChipPlan {
    val inflater = LayoutInflater.from(group.context)
    val spacing = group.chipSpacingHorizontal
    val entries = buildList {
        tags.forEach { add(it to false) }
        extras.forEach { add(it to true) }
    }
    if (entries.isEmpty()) return ChipPlan(emptyList(), emptyList(), false)

    val widths = entries.map { (text, faded) -> measureChipWidth(inflater, group, text, faded) }
    // Caso feliz: todo cabe en maxRows filas → sin recorte ni "…".
    if (fits(widths, spacing, avail, maxRows)) {
        return ChipPlan(tags, extras, false)
    }
    // Buscar el mayor k de chips visibles tal que k chips + chip "…" quepan.
    val moreWidth = measureChipWidth(inflater, group, group.context.getString(R.string.tags_more), false)
    var best = 0
    for (k in 1..entries.size) {
        if (fits(widths.take(k) + moreWidth, spacing, avail, maxRows)) best = k else break
    }
    val ownCount = best.coerceAtMost(tags.size)
    val extraCount = (best - ownCount).coerceAtLeast(0)
    return ChipPlan(tags.take(ownCount), extras.take(extraCount), overflow = true)
}

/** Simula la colocación de chips de [widths] en filas de ancho [avail]. */
private fun fits(widths: List<Int>, spacing: Int, avail: Int, maxRows: Int): Boolean {
    var row = 1
    var x = 0
    for (w in widths) {
        if (x == 0) {
            x = w
        } else if (x + spacing + w <= avail) {
            x += spacing + w
        } else {
            row++
            x = w
            if (row > maxRows) return false
        }
    }
    return true
}

private fun measureChipWidth(
    inflater: LayoutInflater,
    parent: ChipGroup,
    text: String,
    faded: Boolean,
): Int {
    val chip = inflater.inflate(R.layout.chip_tag, parent, false) as Chip
    chip.text = text
    chip.isClickable = false
    if (faded) chip.alpha = 0.6f
    val spec = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
    chip.measure(spec, spec)
    val margins = (chip.layoutParams as? ViewGroup.MarginLayoutParams)
        ?.let { it.leftMargin + it.rightMargin } ?: 0
    return chip.measuredWidth + margins
}

private fun drawChips(
    group: ChipGroup,
    own: List<String>,
    extra: List<String>,
    overflow: Boolean,
) {
    val inflater = LayoutInflater.from(group.context)
    group.removeAllViews()
    own.forEach { tag ->
        val chip = inflater.inflate(R.layout.chip_tag, group, false) as Chip
        chip.text = tag
        chip.isClickable = false
        group.addView(chip)
    }
    extra.forEach { tag ->
        val chip = inflater.inflate(R.layout.chip_tag, group, false) as Chip
        chip.text = tag
        chip.isClickable = false
        chip.alpha = 0.6f
        group.addView(chip)
    }
    if (overflow) drawMoreChip(inflater, group)
}

private fun drawMoreChip(inflater: LayoutInflater, group: ChipGroup) {
    val chip = inflater.inflate(R.layout.chip_tag, group, false) as Chip
    chip.setText(R.string.tags_more)
    chip.isCloseIconVisible = false
    chip.isClickable = false
    chip.alpha = 0.7f
    group.addView(chip)
}
