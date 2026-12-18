package io.github.pantor400.mysched.ui.horarios.activities

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.LinearLayoutManager
import io.github.pantor400.mysched.R
import io.github.pantor400.mysched.data.entity.ScheduledActivity
import io.github.pantor400.mysched.databinding.FragmentActivityListBinding
import io.github.pantor400.mysched.ui.common.showCardMenu
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import com.google.android.material.textfield.TextInputEditText
import kotlinx.coroutines.launch

/**
 * Lista de actividades de un horario concreto.
 *
 * Se abre desde `ScheduleListFragment` al pulsar una tarjeta y recibe el
 * `scheduleId` por argumento.
 */
class ActivityListFragment : Fragment() {

    private var _binding: FragmentActivityListBinding? = null
    private val binding get() = _binding!!

    private val viewModel: ActivityViewModel by viewModels {
        ActivityViewModel.factory(requireActivity().application)
    }
    private lateinit var adapter: ActivityAdapter
    private val scheduleId: Long get() = arguments?.getLong(ARG_SCHEDULE_ID, 0L) ?: 0L

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        _binding = FragmentActivityListBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        viewModel.setSchedule(scheduleId)

        binding.toolbar.setNavigationOnClickListener { findNavController().navigateUp() }
        binding.toolbar.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                R.id.menu_weekly_view -> { openWeekly(); true }
                else -> false
            }
        }

        adapter = ActivityAdapter(
            onClick = { a -> openMomentList(a.id) },
            onLongClick = { a, anchor -> showLongMenu(a, anchor) },
        )
        binding.list.layoutManager = LinearLayoutManager(requireContext())
        binding.list.adapter = adapter

        binding.fabAdd.setOnClickListener { anchor -> showAddMenu(anchor) }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    viewModel.parentSchedule.collect { s ->
                        binding.toolbar.title = s?.name ?: getString(R.string.tab_schedules)
                    }
                }
                launch {
                    viewModel.activities.collect { list ->
                        adapter.submitList(list)
                        binding.empty.visibility = if (list.isEmpty()) View.VISIBLE else View.GONE
                    }
                }
                launch {
                    viewModel.parentSchedule.collect { s ->
                        adapter.updateParentTags(s?.tags ?: emptyList())
                    }
                }
            }
        }
    }

    private fun openMomentList(activityId: Long) {
        findNavController().navigate(
            R.id.action_activityList_to_momentList,
            bundleOf("activityId" to activityId),
        )
    }

    private fun openWeekly() {
        findNavController().navigate(
            R.id.action_activityList_to_weeklySchedule,
            bundleOf(ARG_SCHEDULE_ID to scheduleId),
        )
    }

    private fun openEdit(activityId: Long, defaultScheduleId: Long) {
        findNavController().navigate(
            R.id.action_activityList_to_editActivity,
            bundleOf(
                EditActivityFragment.ARG_ID to activityId,
                ARG_SCHEDULE_ID to defaultScheduleId,
            ),
        )
    }

    private fun showAddMenu(anchor: View) {
        anchor.showCardMenu(R.menu.menu_add) { id ->
            when (id) {
                R.id.menu_add_schedule -> {
                    // Volver a Horarios y abrir editor: es más simple llevarlo al destino.
                    findNavController().popBackStack(R.id.scheduleListFragment, false)
                    true
                }
                R.id.menu_add_activity -> { openEdit(0L, scheduleId); true }
                R.id.menu_add_moment -> {
                    // Falta elegir la actividad: hay que entrar antes en una.
                    Snackbar.make(binding.root, R.string.pick_parent_first, Snackbar.LENGTH_SHORT).show()
                    true
                }
                else -> false
            }
        }
    }

    private fun showLongMenu(activity: ScheduledActivity, anchor: View) {
        anchor.showCardMenu(R.menu.menu_item_longpress) { id ->
            when (id) {
                R.id.menu_item_edit -> { openEdit(activity.id, activity.scheduleId); true }
                R.id.menu_item_rename -> { showRenameDialog(activity); true }
                R.id.menu_item_delete -> { showDeleteDialog(activity); true }
                else -> false
            }
        }
    }

    private fun showRenameDialog(activity: ScheduledActivity) {
        val input = TextInputEditText(requireContext()).apply {
            setText(activity.name)
            setSelection(activity.name.length)
        }
        val container = FrameLayout(requireContext()).apply {
            val pad = (resources.displayMetrics.density * 24).toInt()
            setPadding(pad, pad, pad, 0)
            addView(input)
        }
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.rename_dialog_title)
            .setView(container)
            .setPositiveButton(R.string.action_save) { _, _ ->
                val newName = input.text?.toString()?.trim().orEmpty()
                if (newName.isNotEmpty()) viewModel.rename(activity.id, newName)
            }
            .setNegativeButton(R.string.action_cancel, null)
            .show()
    }

    private fun showDeleteDialog(activity: ScheduledActivity) {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(getString(R.string.delete_activity_title, activity.name))
            .setMessage(R.string.delete_activity_message)
            .setPositiveButton(R.string.action_delete) { _, _ ->
                viewModel.delete(activity.id)
                Snackbar.make(binding.root, R.string.activity_deleted, Snackbar.LENGTH_SHORT).show()
            }
            .setNegativeButton(R.string.action_cancel, null)
            .show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        binding.list.adapter = null
        _binding = null
    }

    companion object {
        const val ARG_SCHEDULE_ID = "scheduleId"
    }
}
