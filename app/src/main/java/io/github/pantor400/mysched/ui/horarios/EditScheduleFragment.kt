package io.github.pantor400.mysched.ui.horarios

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import io.github.pantor400.mysched.R
import io.github.pantor400.mysched.data.entity.Schedule
import io.github.pantor400.mysched.databinding.FragmentEditScheduleBinding
import io.github.pantor400.mysched.ui.common.renderTags
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.textfield.TextInputEditText
import kotlinx.coroutines.launch

/**
 * Editor full-screen de un [Schedule]. Se reutiliza para crear (arg
 * `scheduleId == 0L`) y para editar (arg `scheduleId > 0L`).
 *
 * Al cerrar con el ✓ guarda; si es edición, conserva el resto de campos
 * (createdAt, updatedAt) y sólo toca name/description/tags.
 */
class EditScheduleFragment : Fragment() {

    private var _binding: FragmentEditScheduleBinding? = null
    private val binding get() = _binding!!

    private val viewModel: ScheduleViewModel by viewModels {
        ScheduleViewModel.factory(requireActivity().application)
    }

    private val tags = mutableListOf<String>()
    private var editing: Schedule? = null
    private val scheduleId: Long get() = arguments?.getLong(ARG_ID, 0L) ?: 0L

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        _binding = FragmentEditScheduleBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.toolbar.setNavigationOnClickListener { findNavController().navigateUp() }
        binding.toolbar.setOnMenuItemClickListener { item ->
            if (item.itemId == R.id.menu_save) { save(); true } else false
        }

        if (scheduleId == 0L) {
            binding.toolbar.setTitle(R.string.edit_new_schedule_title)
            renderTagChips()
        } else {
            binding.toolbar.setTitle(R.string.edit_schedule_title)
            viewLifecycleOwner.lifecycleScope.launch {
                val s = viewModel.byId(scheduleId) ?: return@launch
                editing = s
                binding.nameInput.setText(s.name)
                binding.descriptionInput.setText(s.description.orEmpty())
                tags.clear()
                tags.addAll(s.tags)
                renderTagChips()
            }
        }
    }

    private fun renderTagChips() {
        renderTags(
            group = binding.tagsGroup,
            tags = tags,
            closable = true,
            onRemove = { t -> tags.remove(t); renderTagChips() },
            onAdd = { showAddTagDialog() },
        )
    }

    private fun showAddTagDialog() {
        val input = TextInputEditText(requireContext())
        val container = FrameLayout(requireContext()).apply {
            val pad = (resources.displayMetrics.density * 24).toInt()
            setPadding(pad, pad, pad, 0)
            addView(input)
        }
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.tag_input_title)
            .setView(container)
            .setPositiveButton(R.string.action_confirm) { _, _ ->
                val t = input.text?.toString()?.trim().orEmpty()
                if (t.isNotEmpty() && t !in tags) {
                    tags.add(t)
                    renderTagChips()
                }
            }
            .setNegativeButton(R.string.action_cancel, null)
            .show()
    }

    private fun save() {
        val name = binding.nameInput.text?.toString()?.trim().orEmpty()
        if (name.isEmpty()) {
            binding.nameLayout.error = getString(R.string.schedule_name_required)
            binding.nameInput.requestFocus()
            return
        }
        binding.nameLayout.error = null
        val desc = binding.descriptionInput.text?.toString()?.trim().orEmpty()
        val snapshotTags = tags.toList()
        val current = editing

        if (current == null) {
            // Crear: el callback corre en Main porque viewModelScope usa Dispatchers.Main.
            viewModel.create(name, desc, snapshotTags) {
                findNavController().navigateUp()
            }
        } else {
            viewModel.update(
                current.copy(
                    name = name,
                    description = desc.ifBlank { null },
                    tags = snapshotTags,
                )
            )
            findNavController().navigateUp()
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        const val ARG_ID = "scheduleId"
        fun args(id: Long) = bundleOf(ARG_ID to id)
    }
}
