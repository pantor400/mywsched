package io.github.pantor400.mysched.ui.horarios.activities

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import io.github.pantor400.mysched.R
import io.github.pantor400.mysched.data.entity.ScheduledActivity
import io.github.pantor400.mysched.databinding.FragmentEditActivityBinding
import io.github.pantor400.mysched.ui.common.renderTags
import com.google.android.material.chip.Chip
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.textfield.TextInputEditText
import kotlinx.coroutines.launch

/**
 * Editor full-screen de una [ScheduledActivity]. Reutiliza el mismo
 * layout para crear (arg `activityId == 0L`) y para editar.
 *
 * Permite elegir horario padre (dropdown), añadir/quitar etiquetas propias,
 * ver etiquetas heredadas del horario y definir campos personalizados inline.
 */
class EditActivityFragment : Fragment() {

    private var _binding: FragmentEditActivityBinding? = null
    private val binding get() = _binding!!

    private val viewModel: ActivityViewModel by viewModels {
        ActivityViewModel.factory(requireActivity().application)
    }

    private val tags = mutableListOf<String>()
    private val customFields = LinkedHashMap<String, String>()
    private var editing: ScheduledActivity? = null
    private var selectedScheduleId: Long = 0L
    private lateinit var dropdownAdapter: ArrayAdapter<String>

    private val activityId: Long get() = arguments?.getLong(ARG_ID, 0L) ?: 0L
    private val initialScheduleId: Long get() = arguments?.getLong(ARG_SCHEDULE_ID, 0L) ?: 0L

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        _binding = FragmentEditActivityBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.toolbar.setNavigationOnClickListener { findNavController().navigateUp() }
        binding.toolbar.setOnMenuItemClickListener { item ->
            if (item.itemId == R.id.menu_save) { save(); true } else false
        }

        dropdownAdapter = ArrayAdapter(requireContext(), android.R.layout.simple_list_item_1, mutableListOf())
        binding.scheduleInput.setAdapter(dropdownAdapter)
        binding.scheduleInput.setOnItemClickListener { _, _, position, _ ->
            val chosen = viewModel.allSchedules.value.getOrNull(position) ?: return@setOnItemClickListener
            selectedScheduleId = chosen.id
            binding.scheduleLayout.error = null
            renderParentTags()
        }

        binding.btnAddField.setOnClickListener { showFieldDialog(existingKey = null) }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch { viewModel.allSchedules.collect { renderScheduleDropdown() } }
            }
        }

        if (activityId == 0L) {
            binding.toolbar.setTitle(R.string.edit_new_activity_title)
            selectedScheduleId = initialScheduleId
            renderTagChips()
            renderCustomFieldChips()
            renderParentTags()
            renderScheduleDropdown()
        } else {
            binding.toolbar.setTitle(R.string.edit_activity_title)
            viewLifecycleOwner.lifecycleScope.launch {
                val a = viewModel.byId(activityId) ?: return@launch
                editing = a
                selectedScheduleId = a.scheduleId
                binding.nameInput.setText(a.name)
                binding.descriptionInput.setText(a.description.orEmpty())
                tags.clear(); tags.addAll(a.tags)
                customFields.clear(); customFields.putAll(a.customFields)
                renderTagChips()
                renderCustomFieldChips()
                renderParentTags()
                renderScheduleDropdown()
            }
        }
    }

    private fun renderScheduleDropdown() {
        val schedules = viewModel.allSchedules.value
        val names = schedules.map { it.name }
        dropdownAdapter.clear()
        dropdownAdapter.addAll(names)
        if (selectedScheduleId != 0L) {
            val chosen = schedules.firstOrNull { it.id == selectedScheduleId }
            binding.scheduleInput.setText(chosen?.name.orEmpty(), false)
        } else {
            binding.scheduleInput.setText("", false)
        }
    }

    private fun renderParentTags() {
        val parent = viewModel.allSchedules.value.firstOrNull { it.id == selectedScheduleId }
        val parentTags = parent?.tags ?: emptyList()
        binding.parentTagsTitle.visibility = if (parentTags.isEmpty()) View.GONE else View.VISIBLE
        binding.parentTagsGroup.visibility = if (parentTags.isEmpty()) View.GONE else View.VISIBLE
        // Parent tags se muestran read-only en tono deshabilitado (extraTags).
        renderTags(binding.parentTagsGroup, tags = emptyList(), extraTags = parentTags)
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

    private fun renderCustomFieldChips() {
        val group = binding.fieldsGroup
        group.removeAllViews()
        val inflater = LayoutInflater.from(requireContext())
        customFields.forEach { (k, v) ->
            val chip = inflater.inflate(R.layout.chip_tag, group, false) as Chip
            chip.text = if (v.isBlank()) k else "$k: $v"
            chip.isCloseIconVisible = true
            chip.isClickable = true
            chip.setOnCloseIconClickListener {
                customFields.remove(k)
                renderCustomFieldChips()
            }
            chip.setOnClickListener { showFieldDialog(existingKey = k) }
            group.addView(chip)
        }
    }

    private fun showAddTagDialog() {
        val container = LayoutInflater.from(requireContext())
            .inflate(R.layout.dialog_single_input, null)
        val input = container.findViewById<TextInputEditText>(R.id.single_input)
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

    private fun showFieldDialog(existingKey: String?) {
        val view = LayoutInflater.from(requireContext())
            .inflate(R.layout.dialog_custom_field, null)
        val nameEdit = view.findViewById<TextInputEditText>(R.id.field_name_input)
        val valueEdit = view.findViewById<TextInputEditText>(R.id.field_value_input)
        if (existingKey != null) {
            nameEdit.setText(existingKey)
            valueEdit.setText(customFields[existingKey].orEmpty())
        }
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(
                if (existingKey == null) R.string.field_dialog_new_title
                else R.string.field_dialog_edit_title
            )
            .setView(view)
            .setPositiveButton(R.string.action_confirm) { _, _ ->
                val n = nameEdit.text?.toString()?.trim().orEmpty()
                if (n.isEmpty()) return@setPositiveButton
                val v = valueEdit.text?.toString()?.trim().orEmpty()
                // Mantener orden: si el nombre cambia, quitamos la clave vieja.
                if (existingKey != null && existingKey != n) customFields.remove(existingKey)
                customFields[n] = v
                renderCustomFieldChips()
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
        if (selectedScheduleId == 0L) {
            binding.scheduleLayout.error = getString(R.string.activity_parent_required)
            return
        }
        binding.scheduleLayout.error = null
        val desc = binding.descriptionInput.text?.toString()?.trim().orEmpty()
        val snapshotTags = tags.toList()
        val snapshotFields = LinkedHashMap(customFields)
        val current = editing

        if (current == null) {
            viewModel.create(selectedScheduleId, name, desc, snapshotTags, snapshotFields)
        } else {
            viewModel.update(
                current.copy(
                    scheduleId = selectedScheduleId,
                    name = name,
                    description = desc.ifBlank { null },
                    tags = snapshotTags,
                    customFields = snapshotFields,
                )
            )
        }
        findNavController().navigateUp()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        const val ARG_ID = "activityId"
        const val ARG_SCHEDULE_ID = "scheduleId"
        fun args(id: Long, scheduleId: Long) = bundleOf(ARG_ID to id, ARG_SCHEDULE_ID to scheduleId)
    }
}
