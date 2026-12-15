package com.example.mysched.ui.horarios.moments

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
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
import com.example.mysched.data.entity.Moment
import com.example.mysched.databinding.FragmentMomentListBinding
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import kotlinx.coroutines.launch

/**
 * Lista de momentos de una actividad. Se abre desde el tap en
 * [com.example.mysched.ui.horarios.activities.ActivityListFragment].
 */
class MomentListFragment : Fragment() {

    private var _binding: FragmentMomentListBinding? = null
    private val binding get() = _binding!!

    private val viewModel: MomentViewModel by viewModels {
        MomentViewModel.factory(requireActivity().application)
    }
    private lateinit var adapter: MomentAdapter
    private val activityId: Long get() = arguments?.getLong(ARG_ACTIVITY_ID, 0L) ?: 0L

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        _binding = FragmentMomentListBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        viewModel.setActivity(activityId)
        binding.toolbar.setNavigationOnClickListener { findNavController().navigateUp() }

        adapter = MomentAdapter(
            onClick = { m -> openEdit(m.id) },
            onLongClick = { m, anchor -> showLongMenu(m, anchor) },
        )
        binding.list.layoutManager = LinearLayoutManager(requireContext())
        binding.list.adapter = adapter

        binding.fabAdd.setOnClickListener { anchor -> showAddMenu(anchor) }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    viewModel.parentActivity.collect { a ->
                        binding.toolbar.title = a?.name ?: getString(R.string.tab_schedules)
                    }
                }
                launch {
                    viewModel.moments.collect { list ->
                        adapter.submitList(list)
                        binding.empty.visibility = if (list.isEmpty()) View.VISIBLE else View.GONE
                    }
                }
                launch {
                    // Herencia transitiva: etiquetas de la actividad + del horario.
                    combine3(viewModel.parentActivity, viewModel.parentSchedule) { a, s ->
                        (a?.tags ?: emptyList()) + (s?.tags ?: emptyList())
                    }.collect { tags -> adapter.updateInheritedTags(tags) }
                }
            }
        }
    }

    private fun openEdit(momentId: Long) {
        findNavController().navigate(
            R.id.action_momentList_to_editMoment,
            bundleOf(
                EditMomentFragment.ARG_ID to momentId,
                ARG_ACTIVITY_ID to activityId,
            ),
        )
    }

    private fun showAddMenu(anchor: View) {
        val popup = PopupMenu(requireContext(), anchor)
        popup.menuInflater.inflate(R.menu.menu_add, popup.menu)
        popup.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                R.id.menu_add_schedule -> {
                    findNavController().popBackStack(R.id.scheduleListFragment, false); true
                }
                R.id.menu_add_activity -> {
                    findNavController().popBackStack(R.id.activityListFragment, false); true
                }
                R.id.menu_add_moment -> { openEdit(0L); true }
                else -> false
            }
        }
        popup.show()
    }

    private fun showLongMenu(moment: Moment, anchor: View) {
        val popup = PopupMenu(requireContext(), anchor)
        popup.menuInflater.inflate(R.menu.menu_moment_longpress, popup.menu)
        popup.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                R.id.menu_item_edit -> { openEdit(moment.id); true }
                R.id.menu_item_delete -> { showDeleteDialog(moment); true }
                else -> false
            }
        }
        popup.show()
    }

    private fun showDeleteDialog(moment: Moment) {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.delete_moment_title)
            .setMessage(R.string.delete_moment_message)
            .setPositiveButton(R.string.action_delete) { _, _ ->
                viewModel.delete(moment.id)
                Snackbar.make(binding.root, R.string.moment_deleted, Snackbar.LENGTH_SHORT).show()
            }
            .setNegativeButton(R.string.action_cancel, null)
            .show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        binding.list.adapter = null
        _binding = null
    }

    /** Combinador local para 2 flujos + lambda, evita añadir `kotlinx-coroutines-core` extra. */
    private fun <A, B, R> combine3(
        a: kotlinx.coroutines.flow.Flow<A>,
        b: kotlinx.coroutines.flow.Flow<B>,
        transform: suspend (A, B) -> R,
    ): kotlinx.coroutines.flow.Flow<R> =
        kotlinx.coroutines.flow.combine(a, b) { x, y -> transform(x, y) }

    companion object {
        const val ARG_ACTIVITY_ID = "activityId"
    }
}
