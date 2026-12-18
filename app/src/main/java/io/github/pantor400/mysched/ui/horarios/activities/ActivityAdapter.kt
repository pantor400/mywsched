package io.github.pantor400.mysched.ui.horarios.activities

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import io.github.pantor400.mysched.data.entity.ScheduledActivity
import io.github.pantor400.mysched.databinding.ItemActivityBinding
import io.github.pantor400.mysched.ui.common.renderTagsFitted

/**
 * Lista de actividades de un horario.
 *
 * [parentTags] son las etiquetas heredadas del horario; se re-renderizan
 * cuando cambian vía [updateParentTags].
 */
class ActivityAdapter(
    private val onClick: (ScheduledActivity) -> Unit,
    private val onLongClick: (ScheduledActivity, View) -> Unit,
) : ListAdapter<ScheduledActivity, ActivityAdapter.VH>(DIFF) {

    private var parentTags: List<String> = emptyList()

    fun updateParentTags(tags: List<String>) {
        if (parentTags == tags) return
        parentTags = tags
        notifyItemRangeChanged(0, itemCount)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val b = ItemActivityBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return VH(b)
    }

    override fun onBindViewHolder(holder: VH, position: Int) =
        holder.bind(getItem(position), parentTags, onClick, onLongClick)

    class VH(val b: ItemActivityBinding) : RecyclerView.ViewHolder(b.root) {
        fun bind(
            item: ScheduledActivity,
            parentTags: List<String>,
            onClick: (ScheduledActivity) -> Unit,
            onLongClick: (ScheduledActivity, View) -> Unit,
        ) {
            b.name.text = item.name

            // Descripción + campos combinados, máx 3 líneas (lo recorta el XML).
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

            // Etiquetas propias al frente; heredadas del horario detrás en tono deshabilitado.
            // 2 filas con predicción de recorte por ancho.
            renderTagsFitted(b.tagsGroup, item.tags, extraTags = parentTags, maxRows = 2)

            b.root.setOnClickListener { onClick(item) }
            b.root.setOnLongClickListener { onLongClick(item, it); true }
            b.menuButton.setOnClickListener { onLongClick(item, it) }
        }
    }

    companion object {
        private val DIFF = object : DiffUtil.ItemCallback<ScheduledActivity>() {
            override fun areItemsTheSame(oldItem: ScheduledActivity, newItem: ScheduledActivity) =
                oldItem.id == newItem.id

            override fun areContentsTheSame(oldItem: ScheduledActivity, newItem: ScheduledActivity) =
                oldItem == newItem
        }
    }
}
