package com.example.mysched.ui.horarios.weekly

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import com.example.mysched.R
import com.example.mysched.databinding.FragmentWeeklyScheduleBinding
import com.example.mysched.ui.home.MomentDetailSheet
import kotlinx.coroutines.launch

/**
 * Vista semanal de un horario: horas desde el primer inicio hasta el último
 * fin de sus momentos y 7 columnas (lun–dom). Los recuadros muestran solo el
 * nombre de la actividad; al pulsar uno se abre el mismo [MomentDetailSheet]
 * que usa Home.
 */
class WeeklyScheduleFragment : Fragment() {

    private var _binding: FragmentWeeklyScheduleBinding? = null
    private val binding get() = _binding!!

    private val viewModel: WeeklyScheduleViewModel by viewModels {
        WeeklyScheduleViewModel.factory(requireActivity().application)
    }

    private val scheduleId: Long get() = arguments?.getLong(ARG_SCHEDULE_ID, 0L) ?: 0L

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
        binding.toolbar.setNavigationOnClickListener { findNavController().navigateUp() }
        binding.grid.onBlockClick = { block ->
            MomentDetailSheet.newInstance(block.momentId)
                .show(childFragmentManager, "sheet")
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    viewModel.schedule.collect { s ->
                        binding.toolbar.title = s?.name ?: getString(R.string.weekly_view_title)
                    }
                }
                launch {
                    viewModel.moments.collect { list ->
                        val blocks = list.map { mwa ->
                            WeeklyBlock(
                                momentId = mwa.moment.id,
                                activityName = mwa.activity.name,
                                dayOfWeek = mwa.moment.dayOfWeek,
                                startMin = mwa.moment.startMin,
                                endMin = mwa.moment.endMin,
                            )
                        }
                        binding.grid.setBlocks(blocks)
                        val empty = blocks.isEmpty()
                        binding.dayHeader.visibility = if (empty) View.GONE else View.VISIBLE
                        binding.grid.visibility = if (empty) View.GONE else View.VISIBLE
                        binding.empty.visibility = if (empty) View.VISIBLE else View.GONE
                    }
                }
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        const val ARG_SCHEDULE_ID = "scheduleId"
    }
}
