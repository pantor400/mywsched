package io.github.pantor400.mysched.ui.home

import android.content.res.Configuration
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.os.bundleOf
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import io.github.pantor400.mysched.R
import io.github.pantor400.mysched.data.entity.ScheduledActivity
import io.github.pantor400.mysched.data.prefs.ColorPrefs
import io.github.pantor400.mysched.databinding.SheetMomentDetailBinding
import io.github.pantor400.mysched.ui.common.renderTags
import io.github.pantor400.mysched.ui.common.showCardMenu
import io.github.pantor400.mysched.ui.horarios.moments.EditMomentFragment
import io.github.pantor400.mysched.util.ColorPickerDialog
import io.github.pantor400.mysched.util.dayLabelRes
import io.github.pantor400.mysched.util.rangeLabel
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.google.android.material.color.MaterialColors
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.R as MaterialR
import kotlinx.coroutines.launch

/**
 * Bottom sheet que se abre al tocar un momento de Home o un recuadro de la
 * vista semanal.
 *
 * Muestra: nombre de la actividad, descripción como subtítulo,
 * etiquetas heredadas (transitivas) y la lista de **todos** los
 * momentos de esa actividad, resaltando el pulsado.
 *
 * El alto es **fijo** en las dos orientaciones: la cabecera, los chips y
 * el encabezado de sección no se mueven, y solo «Momentos de esta
 * actividad» se desplaza en vertical dentro de su NestedScrollView. En
 * horizontal el 45% de la pantalla son ~162 dp y no dejaba sitio a la
 * lista, así que allí el fijo es un porcentaje mayor.
 *
 * La lista tiene que ser `NestedScrollView` (no `ScrollView`) para que
 * [com.google.android.material.bottomsheet.BottomSheetBehavior] la reconozca
 * como child desplazable y le deje el gesto; y el behavior no es arrastrable
 * para que deslizar no pueda cerrar la tarjeta.
 */
class MomentDetailSheet : BottomSheetDialogFragment() {

    private var _binding: SheetMomentDetailBinding? = null
    private val binding get() = _binding!!

    private val viewModel: HomeViewModel by activityViewModels {
        HomeViewModel.factory(requireActivity().application)
    }

    /** Actividad del momento mostrado: la pide el menú al navegar al editor. */
    private var activityId: Long = 0L

    /** Actividades del horario, para resolver el color efectivo del swatch. */
    private var scheduleActivities: List<ScheduledActivity> = emptyList()

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        _binding = SheetMomentDetailBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val momentId = requireArguments().getLong(ARG_MOMENT_ID)
        viewLifecycleOwner.lifecycleScope.launch { populate(momentId) }
        binding.menuButton.setOnClickListener { anchor -> showMomentMenu(anchor, momentId) }
        binding.colorSwatch.setOnClickListener {
            ColorPickerDialog.show(
                context = requireContext(),
                initial = currentActivityColor(),
                onAccept = { color ->
                    ColorPrefs.setActivityColor(requireContext(), activityId, color)
                    refreshSwatch()
                },
                onAuto = {
                    ColorPrefs.setActivityColor(requireContext(), activityId, null)
                    refreshSwatch()
                },
            )
        }
    }

    /** Color efectivo de la actividad (manual o el de la paleta). */
    private fun currentActivityColor(): Int =
        ColorPrefs.effectiveColors(requireContext(), scheduleActivities)[activityId]
            ?: MaterialColors.getColor(
                binding.root, MaterialR.attr.colorPrimaryContainer,
            )

    private fun refreshSwatch() {
        binding.colorSwatch.backgroundTintList =
            ColorStateList.valueOf(currentActivityColor())
    }

    /** El mismo desplegable de las cards de Home: editar o borrar el momento. */
    private fun showMomentMenu(anchor: View, momentId: Long) {
        anchor.showCardMenu(R.menu.menu_moment_longpress) { id ->
            when (id) {
                R.id.menu_item_edit -> {
                    val nav = findNavController()
                    dismissAllowingStateLoss()
                    nav.navigate(
                        R.id.editMomentFragment,
                        bundleOf(
                            EditMomentFragment.ARG_ID to momentId,
                            EditMomentFragment.ARG_ACTIVITY_ID to activityId,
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
                            viewModel.deleteMoment(momentId)
                            dismissAllowingStateLoss()
                        }
                        .show()
                    true
                }
                else -> false
            }
        }
    }

    private suspend fun populate(momentId: Long) {
        val m = viewModel.findMoment(momentId)
        if (m == null || !isAdded) {
            dismissAllowingStateLoss()
            return
        }
        val a = viewModel.findActivity(m.activityId) ?: return
        activityId = a.id
        val s = viewModel.findSchedule(a.scheduleId)
        scheduleActivities = viewModel.activitiesOf(a.scheduleId)
        refreshSwatch()
        val siblings = viewModel.momentsSnapshot(a.id)
        val inherited = (a.tags + (s?.tags ?: emptyList())).distinct()

        val ctx = requireContext()
        binding.title.text = a.name
        if (a.description.isNullOrBlank()) {
            binding.subtitle.visibility = View.GONE
        } else {
            binding.subtitle.visibility = View.VISIBLE
            binding.subtitle.text = a.description
        }

        // Chips: primero las propias del momento, luego las heredadas.
        val extras = inherited.filterNot { it in m.tags }
        renderTags(binding.inheritedGroup, tags = m.tags, extraTags = extras)

        binding.sectionHeader.visibility =
            if (siblings.size > 1) View.VISIBLE else View.GONE

        binding.momentsList.removeAllViews()
        val inflater = LayoutInflater.from(ctx)
        val accent = MaterialColors.getColor(
            binding.momentsList, androidx.appcompat.R.attr.colorPrimary,
        )
        siblings.forEach { sib ->
            val row = inflater.inflate(R.layout.item_sheet_moment, binding.momentsList, false)
                as android.widget.TextView
            val dayLabel = getString(dayLabelRes(sib.dayOfWeek))
            val range = rangeLabel(sib.startMin, sib.endMin)
            row.text = "$range  ·  $dayLabel"
            if (sib.id == momentId) {
                row.setTypeface(null, Typeface.BOLD)
                row.setTextColor(accent)
            }
            binding.momentsList.addView(row)
        }
    }

    override fun onStart() {
        super.onStart()
        val dialog = dialog as? BottomSheetDialog ?: return
        val sheet: View = dialog.findViewById(
            com.google.android.material.R.id.design_bottom_sheet,
        ) ?: return
        val behavior = BottomSheetBehavior.from(sheet)
        // Alto fijo: la cabecera queda quieta y solo la lista de momentos
        // se desplaza. Un LinearLayout hijo con wrap_content dentro de un
        // padre de alto exacto recibe AT_MOST(resto), y es lo que hace que
        // el ScrollView recorte y scrolle en vez de desbordar la tarjeta.
        val fraction =
            if (resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE) {
                LANDSCAPE_FRACTION
            } else {
                PEEK_FRACTION
            }
        val target = (resources.displayMetrics.heightPixels * fraction).toInt()
        sheet.layoutParams = sheet.layoutParams.apply { height = target }
        behavior.apply {
            peekHeight = target
            maxHeight = target
            isFitToContents = true
            skipCollapsed = true
            // La tarjeta no se arrastra: solo tiene una posición (peek ==
            // expandido), así que arrastrarla no lleva a ningún sitio y lo que
            // hacía era robarle el gesto a la lista de momentos (cerrando el
            // sheet al intentar subirlo). Se cierra pulsando fuera o con Atrás:
            // `isHideable` se deja como está porque BottomSheetDialog lo liga a
            // `cancelable` y el manejo de Atrás depende de él.
            isDraggable = false
            state = BottomSheetBehavior.STATE_EXPANDED
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        private const val ARG_MOMENT_ID = "momentId"
        private const val PEEK_FRACTION = 0.45f

        // ~260 dp de los 360 dp de alto: cabecera + chips + dos filas de
        // momentos, el resto se alcanza deslizando la lista.
        private const val LANDSCAPE_FRACTION = 0.72f

        fun newInstance(momentId: Long) = MomentDetailSheet().apply {
            arguments = bundleOf(ARG_MOMENT_ID to momentId)
        }
    }
}
