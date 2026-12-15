package com.example.mysched.ui.home

import android.graphics.Typeface
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.os.bundleOf
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.lifecycleScope
import com.example.mysched.R
import com.example.mysched.databinding.SheetMomentDetailBinding
import com.example.mysched.ui.common.renderTags
import com.example.mysched.util.dayLabelRes
import com.example.mysched.util.rangeLabel
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.google.android.material.color.MaterialColors
import kotlinx.coroutines.launch

/**
 * Bottom sheet que se abre al tocar un momento de Home.
 *
 * Muestra: nombre de la actividad, descripción como subtítulo,
 * etiquetas heredadas (transitivas) y la lista de **todos** los
 * momentos de esa actividad, resaltando el pulsado. La altura del
 * sheet es ~45% de la pantalla (peek).
 */
class MomentDetailSheet : BottomSheetDialogFragment() {

    private var _binding: SheetMomentDetailBinding? = null
    private val binding get() = _binding!!

    private val viewModel: HomeViewModel by activityViewModels {
        HomeViewModel.factory(requireActivity().application)
    }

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
    }

    private suspend fun populate(momentId: Long) {
        val m = viewModel.findMoment(momentId)
        if (m == null || !isAdded) {
            dismissAllowingStateLoss()
            return
        }
        val a = viewModel.findActivity(m.activityId) ?: return
        val s = viewModel.findSchedule(a.scheduleId)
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
        val target = (resources.displayMetrics.heightPixels * PEEK_FRACTION).toInt()
        sheet.layoutParams = sheet.layoutParams.apply { height = target }
        BottomSheetBehavior.from(sheet).apply {
            isFitToContents = true
            peekHeight = target
            skipCollapsed = true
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

        fun newInstance(momentId: Long) = MomentDetailSheet().apply {
            arguments = bundleOf(ARG_MOMENT_ID to momentId)
        }
    }
}
