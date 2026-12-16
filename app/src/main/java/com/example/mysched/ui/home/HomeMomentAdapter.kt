package com.example.mysched.ui.home

import android.annotation.SuppressLint
import android.content.res.ColorStateList
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.example.mysched.R
import com.example.mysched.databinding.ItemHomeMomentBinding
import com.example.mysched.ui.common.renderTagsFitted
import com.example.mysched.util.dayLabelRes
import com.example.mysched.util.minToHHMM
import com.google.android.material.color.MaterialColors
import com.google.android.material.R as MaterialR

/**
 * Lista de Home (pestaña **Hoy**). Cada fila es un momento del día con
 * la actividad y el horario padre ya resueltos por [HomeViewModel.rows].
 *
 * Diseño: tarjeta de altura fija (144 dp). Encabezado horizontal
 * `Nombre · Hora`, cuerpo combinado de hasta 3 líneas (descripción +
 * campos personalizados), y hasta 3 chips de etiquetas antes del `…`.
 *
 * `onClick` abre la bottom sheet de detalle. `onLongClick` muestra el
 * menú contextual (Editar / Borrar) sobre la vista anclada.
 */
class HomeMomentAdapter(
    private val onClick: (HomeRow) -> Unit,
    private val onLongClick: (HomeRow, View) -> Unit,
) : ListAdapter<HomeRow, HomeMomentAdapter.VH>(DIFF) {

    /** Color efectivo por id de actividad; lo fija el fragmento al cambiar prefs. */
    var activityColors: Map<Long, Int> = emptyMap()

    // Cambiar la paleta afecta a todas las filas y es raro (ajuste local),
    // así que un repintado completo es suficiente.
    @SuppressLint("NotifyDataSetChanged")
    fun setColors(newColors: Map<Long, Int>) {
        activityColors = newColors
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val binding = ItemHomeMomentBinding.inflate(
            LayoutInflater.from(parent.context), parent, false,
        )
        return VH(binding)
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        holder.bind(getItem(position), activityColors, onClick, onLongClick)
    }

    class VH(val b: ItemHomeMomentBinding) : RecyclerView.ViewHolder(b.root) {
        fun bind(
            row: HomeRow,
            activityColors: Map<Long, Int>,
            onClick: (HomeRow) -> Unit,
            onLongClick: (HomeRow, View) -> Unit,
        ) {
            val m = row.item.moment
            val a = row.item.activity
            val ctx = b.root.context

            // --- Encabezado ---
            b.activityName.text = a.name
            val fallback = MaterialColors.getColor(
                b.root, MaterialR.attr.colorPrimaryContainer,
            )
            b.colorDot.backgroundTintList =
                ColorStateList.valueOf(activityColors[a.id] ?: fallback)
            // Hora comprimida: sin espacios alrededor del guión.
            val range = "${minToHHMM(m.startMin)}–${minToHHMM(m.endMin)}" +
                if (m.crossesMidnight) "→" else ""
            b.range.text = range

            // --- Cuerpo: descripción + campos personalizados (máx 3 líneas) ---
            val desc = m.description?.takeIf { it.isNotBlank() } ?: a.description.orEmpty()
            val combined = LinkedHashMap<String, String>().apply {
                putAll(a.customFields)
                putAll(m.customFields)
            }
            val body = buildString {
                if (desc.isNotBlank()) append(desc)
                if (combined.isNotEmpty()) {
                    if (isNotEmpty()) append("  ·  ")
                    append(
                        combined.entries.joinToString("  ·  ") { (k, v) ->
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

            // --- Chips: propias + heredadas, 2 filas con predicción de recorte ---
            val extra = row.inheritedTags.filterNot { it in m.tags }
            renderTagsFitted(b.tagsGroup, m.tags, extraTags = extra, maxRows = 2)

            b.root.setOnClickListener { onClick(row) }
            b.root.setOnLongClickListener {
                onLongClick(row, it)
                true
            }

            // Accesibilidad: etiqueta del día en contexto.
            b.root.contentDescription = ctx.getString(
                R.string.home_row_content_desc,
                a.name,
                ctx.getString(dayLabelRes(m.dayOfWeek)),
                range,
            )
        }
    }

    companion object {
        private val DIFF = object : DiffUtil.ItemCallback<HomeRow>() {
            override fun areItemsTheSame(oldItem: HomeRow, newItem: HomeRow): Boolean =
                oldItem.item.moment.id == newItem.item.moment.id

            override fun areContentsTheSame(oldItem: HomeRow, newItem: HomeRow): Boolean =
                oldItem == newItem
        }
    }
}
