package io.github.pantor400.mysched.ui.home

import android.annotation.SuppressLint
import android.content.res.ColorStateList
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import io.github.pantor400.mysched.R
import io.github.pantor400.mysched.data.entity.Moment
import io.github.pantor400.mysched.databinding.ItemHomeMomentBinding
import io.github.pantor400.mysched.ui.common.renderTagsFitted
import io.github.pantor400.mysched.util.dayLabelRes
import io.github.pantor400.mysched.util.minToHHMM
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
 *
 * Las tarjetas del día de hoy cambian de aspecto con el reloj: lo terminado se
 * atenúa y lo que se está haciendo se orla con el color de su actividad. El estado
 * lo calcula [HomeClock] leyendo la hora en cada fijado, y [refreshClock] pide el
 * repintado al cruzar el minuto.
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

    /**
     * Al llegar el minuto solo hay que repintar el estado temporal: el payload
     * evita rehacer las chips de etiquetas (que miden y predicen recorte) y el
     * texto, que no dependen del reloj.
     */
    override fun onBindViewHolder(holder: VH, position: Int, payloads: MutableList<Any>) {
        if (payloads.contains(PAYLOAD_CLOCK)) {
            val row = getItem(position)
            holder.applyClock(row, holder.momentColor(row.item.activity.id, activityColors))
        } else {
            super.onBindViewHolder(holder, position, payloads)
        }
    }

    /** Repinta el sombreado/realce de las filas visibles. Lo llama el ticker de [HomeFragment]. */
    fun refreshClock() {
        notifyItemRangeChanged(0, itemCount, PAYLOAD_CLOCK)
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
            val color = momentColor(a.id, activityColors)
            b.colorDot.backgroundTintList = ColorStateList.valueOf(color)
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

            applyClock(row, color)
        }

        /** Color efectivo de la actividad, con el del tema como respaldo. */
        fun momentColor(activityId: Long, colors: Map<Long, Int>): Int {
            val fallback = MaterialColors.getColor(b.root, MaterialR.attr.colorPrimaryContainer)
            return colors[activityId] ?: fallback
        }

        /**
         * Sombrea [MomentClock.PAST] y orla con su color [MomentClock.RUNNING]; lo
         * llama también el repintado por payload, así que escribe los tres casos para
         * que una tarjeta reciclada no conserve el aspecto de la anterior.
         *
         * El oscurecido va en el contenido (`card_content`) y no en la card: el
         * `DefaultItemAnimator` usa el alpha de la vista del item para su animación de
         * entrada y lo deja en 1 al terminar, borrando el sombreado.
         */
        fun applyClock(row: HomeRow, colorArgb: Int) {
            val card = b.root
            val density = card.resources.displayMetrics.density
            val state = HomeClock.stateOf(row.item.moment, Moment.todayIsoDay(), Moment.nowMinutes())
            b.cardContent.alpha = if (state == MomentClock.PAST) PAST_ALPHA else 1f
            card.strokeWidth = if (state == MomentClock.RUNNING) {
                (RUNNING_STROKE_DP * density).toInt().coerceAtLeast(1)
            } else {
                0
            }
            if (state == MomentClock.RUNNING) card.setStrokeColor(ColorStateList.valueOf(colorArgb))
            card.cardElevation =
                (if (state == MomentClock.RUNNING) RUNNING_ELEVATION_DP else BASE_ELEVATION_DP) * density
        }
    }

    companion object {
        /** Marca del repintado por reloj: cambia el aspecto, no el contenido. */
        private val PAYLOAD_CLOCK = Any()

        /** Tarjeta atenuada: legible, pero claramente por detrás de las demás. */
        private const val PAST_ALPHA = 0.55f

        /** Sombra y borde del layout base (item_home_moment: 1dp, sin trazo). */
        private const val BASE_ELEVATION_DP = 1f
        private const val RUNNING_ELEVATION_DP = 4f
        private const val RUNNING_STROKE_DP = 2f

        private val DIFF = object : DiffUtil.ItemCallback<HomeRow>() {
            override fun areItemsTheSame(oldItem: HomeRow, newItem: HomeRow): Boolean =
                oldItem.item.moment.id == newItem.item.moment.id

            override fun areContentsTheSame(oldItem: HomeRow, newItem: HomeRow): Boolean =
                oldItem == newItem
        }
    }
}
