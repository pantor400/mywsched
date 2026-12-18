package io.github.pantor400.mysched.ui.horarios.weekly

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.R as AppcompatR
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import io.github.pantor400.mysched.R
import io.github.pantor400.mysched.data.ColorPalettes
import io.github.pantor400.mysched.data.entity.ScheduledActivity
import io.github.pantor400.mysched.data.prefs.ColorPrefs
import io.github.pantor400.mysched.databinding.FragmentWeeklyScheduleBinding
import io.github.pantor400.mysched.ui.home.MomentDetailSheet
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.launch

/**
 * Vista semanal de un horario: horas desde el primer inicio hasta el último
 * fin de sus momentos y 7 columnas (lun–dom) de ancho fijo, con scroll
 * horizontal cuando no caben en pantalla.
 *
 * Los dos ejes se sincronizan a mano: la cabecera de días se traslada en
 * horizontal siguiendo el scroll horizontal, y la columna de horas en vertical
 * siguiendo el scroll vertical, de modo que ambos quedan fijos frente a lo que
 * se desplaza (como una tabla con cabeceras).
 *
 * Los recuadros muestran solo el nombre de la actividad; al pulsar uno se
 * abre el mismo [MomentDetailSheet] que usa Home.
 */
class WeeklyScheduleFragment : Fragment() {

    private var _binding: FragmentWeeklyScheduleBinding? = null
    private val binding get() = _binding!!

    private val viewModel: WeeklyScheduleViewModel by viewModels {
        WeeklyScheduleViewModel.factory(requireActivity().application)
    }

    private val scheduleId: Long get() = arguments?.getLong(ARG_SCHEDULE_ID, 0L) ?: 0L

    /** Última lista de actividades vista, para recalcular colores al cambiar prefs. */
    private var lastActivities: List<ScheduledActivity> = emptyList()

    /**
     * Anchura de columna calculada con los mismos valores que usa
     * [WeeklyScheduleView], para que cabecera y cuadrícula queden alineadas.
     */
    private val columnWidthPx: Int
        get() {
            val res = resources
            return weeklyColumnWidth(
                res.displayMetrics.widthPixels.toFloat(),
                res.getDimension(R.dimen.weekly_time_gutter),
                res.getDimension(R.dimen.weekly_column_min),
            ).toInt()
        }

    private val headerLabels by lazy {
        listOf(
            binding.dayAbbr1, binding.dayAbbr2, binding.dayAbbr3, binding.dayAbbr4,
            binding.dayAbbr5, binding.dayAbbr6, binding.dayAbbr7,
        )
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        _binding = FragmentWeeklyScheduleBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        viewModel.setSchedule(scheduleId)
        binding.backButton.setOnClickListener { findNavController().navigateUp() }
        binding.paletteButton.setOnClickListener { showPaletteDialog() }
        binding.grid.onBlockClick = { block ->
            MomentDetailSheet.newInstance(block.momentId)
                .show(childFragmentManager, "sheet")
        }

        // Cabecera con el mismo ancho de columna que la cuadrícula. El ancho
        // total se fija a 7 columnas porque el FrameLayout la mediría con
        // AT_MOST y recortaría las etiquetas que salen de su hueco.
        val labelWidth = columnWidthPx
        for (label in headerLabels) {
            label.layoutParams = label.layoutParams.apply { width = labelWidth }
        }
        binding.headerInner.layoutParams = binding.headerInner.layoutParams.apply {
            width = labelWidth * DAYS_PER_WEEK
        }

        // Ejes fijos: la cabecera sigue el scroll horizontal y la columna de
        // horas el vertical, al revés del desplazamiento. El orden de los
        // parámetros es (view, oldX, oldY, x, y).
        binding.hscroll.setOnScrollChangeListener { _, _, _, scrollX, _ ->
            binding.headerInner.translationX = -scrollX.toFloat()
        }
        binding.vscroll.setOnScrollChangeListener { _, _, _, _, scrollY ->
            binding.hours.translationY = -scrollY.toFloat()
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    viewModel.schedule.collect { s ->
                        binding.toolbarTitle.text =
                            s?.name ?: getString(R.string.weekly_view_title)
                    }
                }
                launch {
                    viewModel.activities.collect { list ->
                        lastActivities = list
                        applyColors()
                    }
                }
                launch {
                    // Los colores viven solo en local: al cambiarlos en la hoja
                    // de detalle o en el diálogo de paleta hay que repintar.
                    ColorPrefs.version.collect { applyColors() }
                }
                launch {
                    viewModel.moments.collect { list ->
                        val blocks = list.map { mwa ->
                            WeeklyBlock(
                                momentId = mwa.moment.id,
                                activityId = mwa.activity.id,
                                activityName = mwa.activity.name,
                                dayOfWeek = mwa.moment.dayOfWeek,
                                startMin = mwa.moment.startMin,
                                endMin = mwa.moment.endMin,
                            )
                        }
                        binding.grid.setBlocks(blocks)
                        binding.hours.setRange(weeklyHourRange(blocks))
                        val empty = blocks.isEmpty()
                        val visibility = if (empty) View.GONE else View.VISIBLE
                        binding.headerClip.visibility = visibility
                        binding.hscroll.visibility = visibility
                        binding.hours.visibility = visibility
                        binding.empty.visibility = if (empty) View.VISIBLE else View.GONE
                    }
                }
            }
        }
    }

    /** Recalcula el mapa de colores efectivo y lo pasa a la cuadrícula. */
    private fun applyColors() {
        binding.grid.setActivityColors(ColorPrefs.effectiveColors(requireContext(), lastActivities))
    }

    /**
     * Diálogo de paleta del horario: una fila por paleta con su nombre y una
     * tira con sus colores; al pulsar una se aplica y se cierra.
     */
    private fun showPaletteDialog() {
        val ctx = requireContext()
        val current = ColorPrefs.paletteFor(ctx, scheduleId)
        val tv = android.util.TypedValue()
        ctx.theme.resolveAttribute(
            AppcompatR.attr.selectableItemBackgroundBorderless, tv, true,
        )
        val ripple = tv.resourceId
        // Estilo de título resuelto del tema para los nombres de paleta.
        val titleTv = android.util.TypedValue()
        ctx.theme.resolveAttribute(
            com.google.android.material.R.attr.textAppearanceTitleLarge, titleTv, true,
        )
        // El diálogo se cierra al elegir paleta; la referencia vive fuera del
        // bucle para que el listener de cada fila pueda descartarla.
        var dialog: androidx.appcompat.app.AlertDialog? = null
        val container = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            val pad = (resources.displayMetrics.density * 8).toInt()
            setPadding(pad, pad / 2, pad, pad / 2)
        }
        for (palette in ColorPalettes.all) {
            val row = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = android.view.Gravity.CENTER_VERTICAL
                isClickable = true
                setBackgroundResource(ripple)
                val pad = (resources.displayMetrics.density * 8).toInt()
                setPadding(pad, pad, pad, pad)
            }
            val name = TextView(ctx).apply {
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                text = getString(palette.nameRes)
                setTextAppearance(ctx, titleTv.resourceId)
                if (palette.id == current.id) setTypeface(null, android.graphics.Typeface.BOLD)
            }
            val strip = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
            }
            val size = (resources.displayMetrics.density * 14).toInt()
            for (color in palette.colors) {
                strip.addView(
                    View(ctx).apply {
                        layoutParams = LinearLayout.LayoutParams(size, size).apply {
                            marginStart = (resources.displayMetrics.density * 2).toInt()
                        }
                        setBackgroundResource(R.drawable.bg_color_swatch)
                        backgroundTintList =
                            android.content.res.ColorStateList.valueOf(color)
                    },
                )
            }
            row.addView(name)
            row.addView(strip)
            row.setOnClickListener {
                ColorPrefs.setSchedulePalette(ctx, scheduleId, palette.id)
                dialog?.dismiss()
            }
            container.addView(row)
        }
        val created = MaterialAlertDialogBuilder(ctx)
            .setTitle(R.string.palette_title)
            .setView(container)
            .setNegativeButton(R.string.action_cancel, null)
            .create()
        dialog = created
        created.show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        const val ARG_SCHEDULE_ID = "scheduleId"
    }
}
