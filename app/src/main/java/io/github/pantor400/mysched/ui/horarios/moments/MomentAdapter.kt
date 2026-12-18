package io.github.pantor400.mysched.ui.horarios.moments

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import io.github.pantor400.mysched.data.entity.Moment
import io.github.pantor400.mysched.databinding.ItemMomentBinding
import io.github.pantor400.mysched.ui.common.renderTagsFitted
import io.github.pantor400.mysched.util.dayLabelRes
import io.github.pantor400.mysched.util.minToHHMM

/**
 * Lista de momentos de una actividad. [inheritedTags] son las etiquetas
 * que llegan de la actividad y del horario padre; se dibujan detrás de
 * las propias, en tono deshabilitado.
 */
class MomentAdapter(
    private val onClick: (Moment) -> Unit,
    private val onLongClick: (Moment, View) -> Unit,
) : ListAdapter<Moment, MomentAdapter.VH>(DIFF) {

    private var inheritedTags: List<String> = emptyList()

    fun updateInheritedTags(tags: List<String>) {
        if (inheritedTags == tags) return
        inheritedTags = tags
        notifyItemRangeChanged(0, itemCount)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val b = ItemMomentBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return VH(b)
    }

    override fun onBindViewHolder(holder: VH, position: Int) =
        holder.bind(getItem(position), inheritedTags, onClick, onLongClick)

    class VH(val b: ItemMomentBinding) : RecyclerView.ViewHolder(b.root) {
        fun bind(
            item: Moment,
            inherited: List<String>,
            onClick: (Moment) -> Unit,
            onLongClick: (Moment, View) -> Unit,
        ) {
            b.day.setText(dayLabelRes(item.dayOfWeek))
            b.range.text = "${minToHHMM(item.startMin)} – ${minToHHMM(item.endMin)}"
            b.crossMidnight.visibility = if (item.crossesMidnight) View.VISIBLE else View.GONE

            // Descripción + campos combinados, máx 3 líneas.
            val body = buildString {
                if (!item.description.isNullOrBlank()) append(item.description)
                if (item.customFields.isNotEmpty()) {
                    if (isNotEmpty()) append("  ·  ")
                    append(
                        item.customFields.entries.joinToString("  ·  ") { (k, v) ->
                            if (v.isBlank()) k else "$k: $v"
                        },
                    )
                }
            }
            if (body.isBlank()) {
                b.body.visibility = View.GONE
            } else {
                b.body.visibility = View.VISIBLE
                b.body.text = body
            }

            // Reserva: recycler 24 + margen card 8 + padding interno 32 + columna
            // izquierda (rango monoespaciado ~112) + separación 12 + hueco botón 36.
            renderTagsFitted(b.tagsGroup, item.tags, extraTags = inherited, maxRows = 2, reservedWidthDp = 224f)

            b.root.setOnClickListener { onClick(item) }
            b.root.setOnLongClickListener { onLongClick(item, it); true }
            b.menuButton.setOnClickListener { onLongClick(item, it) }
        }
    }

    companion object {
        private val DIFF = object : DiffUtil.ItemCallback<Moment>() {
            override fun areItemsTheSame(oldItem: Moment, newItem: Moment) = oldItem.id == newItem.id
            override fun areContentsTheSame(oldItem: Moment, newItem: Moment) = oldItem == newItem
        }
    }
}
