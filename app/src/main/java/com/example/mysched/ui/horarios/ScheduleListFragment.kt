package com.example.mysched.ui.horarios

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.appcompat.widget.PopupMenu
import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.mysched.R
import com.example.mysched.data.entity.Schedule
import com.example.mysched.databinding.FragmentScheduleListBinding
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import com.google.android.material.textfield.TextInputEditText
import kotlinx.coroutines.launch

class ScheduleListFragment : Fragment() {

    private var _binding: FragmentScheduleListBinding? = null
    private val binding get() = _binding!!

    private val viewModel: ScheduleViewModel by viewModels {
        ScheduleViewModel.factory(requireActivity().application)
    }
    private lateinit var adapter: ScheduleAdapter

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        _binding = FragmentScheduleListBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        adapter = ScheduleAdapter(
            onClick = { s -> openActivities(s.id) },
            onLongClick = { s, anchor -> showLongMenu(s, anchor) },
        )
        binding.list.layoutManager = LinearLayoutManager(requireContext())
        binding.list.adapter = adapter

        binding.fabAdd.setOnClickListener { anchor -> showAddMenu(anchor) }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.schedules.collect { list ->
                    adapter.submitList(list)
                    binding.empty.visibility = if (list.isEmpty()) View.VISIBLE else View.GONE
                }
            }
        }
    }

    private fun openEdit(id: Long) {
        findNavController().navigate(
            R.id.action_scheduleList_to_editSchedule,
            bundleOf("scheduleId" to id),
        )
    }

    private fun openActivities(scheduleId: Long) {
        findNavController().navigate(
            R.id.action_scheduleList_to_activityList,
            bundleOf("scheduleId" to scheduleId),
        )
    }

    private fun showAddMenu(anchor: View) {
        val popup = PopupMenu(requireContext(), anchor)
        popup.menuInflater.inflate(R.menu.menu_add, popup.menu)
        popup.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                R.id.menu_add_schedule -> { openEdit(0L); true }
                R.id.menu_add_activity -> { pending(); true }
                R.id.menu_add_moment -> { pending(); true }
                else -> false
            }
        }
        popup.show()
    }

    private fun showLongMenu(schedule: Schedule, anchor: View) {
        val popup = PopupMenu(requireContext(), anchor)
        popup.menuInflater.inflate(R.menu.menu_item_longpress, popup.menu)
        popup.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                R.id.menu_item_edit -> { openEdit(schedule.id); true }
                R.id.menu_item_rename -> { showRenameDialog(schedule); true }
                R.id.menu_item_delete -> { showDeleteDialog(schedule); true }
                else -> false
            }
        }
        popup.show()
    }

    private fun showRenameDialog(schedule: Schedule) {
        val input = TextInputEditText(requireContext()).apply {
            setText(schedule.name)
            setSelection(schedule.name.length)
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
                if (newName.isNotEmpty()) viewModel.rename(schedule.id, newName)
            }
            .setNegativeButton(R.string.action_cancel, null)
            .show()
    }

    private fun showDeleteDialog(schedule: Schedule) {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(getString(R.string.delete_schedule_title, schedule.name))
            .setMessage(R.string.delete_schedule_message)
            .setPositiveButton(R.string.action_delete) { _, _ ->
                viewModel.delete(schedule.id)
                Snackbar.make(binding.root, R.string.schedule_deleted, Snackbar.LENGTH_SHORT).show()
            }
            .setNegativeButton(R.string.action_cancel, null)
            .show()
    }

    private fun pending() {
        Snackbar.make(binding.root, R.string.todo_pending, Snackbar.LENGTH_SHORT).show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        binding.list.adapter = null
        _binding = null
    }
}
