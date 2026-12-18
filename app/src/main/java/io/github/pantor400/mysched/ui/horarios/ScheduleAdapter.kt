package io.github.pantor400.mysched.ui.horarios

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import io.github.pantor400.mysched.data.entity.Schedule
import io.github.pantor400.mysched.databinding.ItemScheduleBinding
import io.github.pantor400.mysched.ui.common.renderTagsFitted

/**
 * Lista reactiva de horarios. El padre define qué hacer al pulsar
 * (abrir editor) y al mantener pulsado (mostrar menú contextual).
 */
class ScheduleAdapter(
    private val onClick: (Schedule) -> Unit,
    private val onWeeklyClick: (Schedule) -> Unit,
    private val onLongClick: (Schedule, View) -> Unit,
) : ListAdapter<Schedule, ScheduleAdapter.VH>(DIFF) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val b = ItemScheduleBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return VH(b)
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        holder.bind(getItem(position), onClick, onWeeklyClick, onLongClick)
    }

    class VH(val b: ItemScheduleBinding) : RecyclerView.ViewHolder(b.root) {
        fun bind(
            item: Schedule,
            onClick: (Schedule) -> Unit,
            onWeeklyClick: (Schedule) -> Unit,
            onLongClick: (Schedule, View) -> Unit,
        ) {
            b.name.text = item.name
            val hasDesc = !item.description.isNullOrBlank()
            b.description.visibility = if (hasDesc) View.VISIBLE else View.GONE
            b.description.text = item.description.orEmpty()
            renderTagsFitted(b.tagsGroup, item.tags, maxRows = 1)
            b.root.setOnClickListener { onClick(item) }
            b.root.setOnLongClickListener { onLongClick(item, it); true }
            b.weeklyButton.setOnClickListener { onWeeklyClick(item) }
            b.menuButton.setOnClickListener { onLongClick(item, it) }
        }
    }

    companion object {
        private val DIFF = object : DiffUtil.ItemCallback<Schedule>() {
            override fun areItemsTheSame(oldItem: Schedule, newItem: Schedule) =
                oldItem.id == newItem.id

            override fun areContentsTheSame(oldItem: Schedule, newItem: Schedule) =
                oldItem == newItem
        }
    }
}
