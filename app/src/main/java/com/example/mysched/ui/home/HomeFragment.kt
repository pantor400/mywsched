package com.example.mysched.ui.home

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.mysched.MainActivity
import com.example.mysched.R
import com.example.mysched.data.entity.Moment
import com.example.mysched.data.entity.ScheduledActivity
import com.example.mysched.data.prefs.ColorPrefs
import com.example.mysched.databinding.FragmentHomeBinding
import com.example.mysched.ui.common.showCardMenu
import com.example.mysched.ui.horarios.moments.EditMomentFragment
import com.example.mysched.util.dayLabelRes
import com.google.android.material.chip.Chip
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.launch

/**
 * Pestaña **Hoy**: selector horizontal de día + lista de momentos del
 * día seleccionado + bottom sheet con el detalle de la actividad al
 * pulsar una tarjeta.
 */
class HomeFragment : Fragment() {

    private var _binding: FragmentHomeBinding? = null
    private val binding get() = _binding!!

    private val viewModel: HomeViewModel by viewModels {
        HomeViewModel.factory(requireActivity().application)
    }

    private lateinit var adapter: HomeMomentAdapter

    /** Última lista de actividades vista, para recalcular colores al cambiar prefs. */
    private var lastActivities: List<ScheduledActivity> = emptyList()

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        _binding = FragmentHomeBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        buildDayChips()
        adapter = HomeMomentAdapter(
            onClick = { row -> openSheet(row.item.moment.id) },
            onLongClick = { row, anchor -> showLongMenu(row, anchor) },
        )
        binding.list.layoutManager = LinearLayoutManager(requireContext())
        binding.list.adapter = adapter
        binding.fabAdd.setOnClickListener { anchor -> showAddMenu(anchor) }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch { viewModel.currentDay.collect { renderDay(it) } }
                launch { viewModel.rows.collect { renderRows(it) } }
                launch {
                    viewModel.activities.collect { list ->
                        lastActivities = list
                        applyColors()
                    }
                }
                launch {
                    // Los colores viven solo en local: al cambiarlos en la hoja
                    // de detalle hay que repintar los puntos.
                    ColorPrefs.version.collect { applyColors() }
                }
            }
        }
    }

    /**
     * Si un widget pidió abrir una tarjeta, la petición puede haber llegado cuando
     * Home aún no existía: se recoge al reanudarse, que cubre tanto el crearlo como
     * volver a él por Atrás desde otro destino.
     */
    override fun onResume() {
        super.onResume()
        (activity as? MainActivity)?.takePendingHomeRequest()?.let {
            showMomentFromWidget(it.dayIso, it.momentId)
        }
    }

    /**
     * Lo pide un toque en el widget pequeño: ir al día [dayIso] y abrir la
     * tarjeta de [momentId]. El día se cambia antes de mostrar la hoja para que,
     * al cerrarla, la lista ya esté en el día al que se saltó.
     */
    fun showMomentFromWidget(dayIso: Int, momentId: Long) {
        if (dayIso in 1..7) viewModel.setDay(dayIso)
        openSheet(momentId)
    }

    override fun onDestroyView() {
        super.onDestroyView()
        binding.list.adapter = null
        _binding = null
    }

    // ---------- día ----------

    private fun buildDayChips() {
        binding.dayGroup.removeAllViews()
        val inflater = LayoutInflater.from(requireContext())
        for (i in 1..7) {
            val chip = inflater.inflate(R.layout.chip_day, binding.dayGroup, false) as Chip
            chip.id = i
            chip.text = getString(dayLabelRes(i))
            binding.dayGroup.addView(chip)
        }
        // Se selecciona en renderDay(); evitamos recursion setando listener después.
        binding.dayGroup.setOnCheckedStateChangeListener { _, ids ->
            ids.firstOrNull()?.let { viewModel.setDay(it) }
        }
    }

    private fun renderDay(iso: Int) {
        val today = Moment.todayIsoDay()
        binding.toolbar.setTitle(
            if (iso == today) R.string.tab_home else dayLabelRes(iso),
        )
        if (binding.dayGroup.checkedChipId != iso) {
            binding.dayGroup.check(iso)
        }
        centerDay(iso)
    }

    /**
     * Centra el chip del día [iso] dentro del [HorizontalScrollView].
     * Usa `coerceIn(0, maxScroll)` para que los días en los extremos
     * (Lunes / Domingo) se acerquen lo máximo posible sin crear un
     * bucle: nunca se hace wrap-around a la otra punta de la barra.
     */
    private fun centerDay(iso: Int) {
        if (iso !in 1..7) return
        val scroll = binding.dayScroll
        val group = binding.dayGroup
        val chip = group.getChildAt(iso - 1) ?: return
        scroll.post {
            val viewport = scroll.width
            if (viewport == 0) return@post
            val chipCenterInContent = scroll.paddingLeft + chip.left + chip.width / 2
            val desired = chipCenterInContent - viewport / 2
            val content = group.width + scroll.paddingLeft + scroll.paddingRight
            val max = (content - viewport).coerceAtLeast(0)
            scroll.smoothScrollTo(desired.coerceIn(0, max), 0)
        }
    }

    private fun renderRows(rows: List<HomeRow>) {
        adapter.submitList(rows)
        binding.empty.visibility = if (rows.isEmpty()) View.VISIBLE else View.GONE
    }

    /** Recalcula el mapa de colores efectivo y lo pasa al adaptador. */
    private fun applyColors() {
        adapter.setColors(ColorPrefs.effectiveColors(requireContext(), lastActivities))
    }

    // ---------- bottom sheet ----------

    private fun openSheet(momentId: Long) {
        MomentDetailSheet.newInstance(momentId).show(childFragmentManager, "sheet")
    }

    // ---------- FAB ----------

    private fun showAddMenu(anchor: View) {
        anchor.showCardMenu(R.menu.menu_add) { id ->
            when (id) {
                R.id.menu_add_schedule -> {
                    findNavController().navigate(
                        R.id.action_home_to_editSchedule, bundleOf("scheduleId" to 0L),
                    )
                    true
                }
                R.id.menu_add_activity -> {
                    findNavController().navigate(
                        R.id.action_home_to_editActivity,
                        bundleOf("activityId" to 0L, "scheduleId" to 0L),
                    )
                    true
                }
                R.id.menu_add_moment -> {
                    findNavController().navigate(
                        R.id.action_home_to_editMoment,
                        bundleOf("momentId" to 0L, "activityId" to 0L),
                    )
                    true
                }
                else -> false
            }
        }
    }

    // ---------- long press ----------

    private fun showLongMenu(row: HomeRow, anchor: View) {
        anchor.showCardMenu(R.menu.menu_moment_longpress) { id ->
            when (id) {
                R.id.menu_item_edit -> {
                    findNavController().navigate(
                        R.id.action_home_to_editMoment,
                        bundleOf(
                            EditMomentFragment.ARG_ID to row.item.moment.id,
                            EditMomentFragment.ARG_ACTIVITY_ID to row.item.activity.id,
                        ),
                    )
                    true
                }
                R.id.menu_item_delete -> {
                    MaterialAlertDialogBuilder(requireContext())
                        .setTitle(R.string.delete_moment_title)
                        .setMessage(R.string.delete_moment_message)
                        .setNegativeButton(R.string.action_cancel, null)
                        .setPositiveButton(R.string.action_delete) { _, _ ->
                            viewModel.deleteMoment(row.item.moment.id)
                        }
                        .show()
                    true
                }
                else -> false
            }
        }
    }
}
