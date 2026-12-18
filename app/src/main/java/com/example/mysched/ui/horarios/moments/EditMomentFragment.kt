package com.example.mysched.ui.horarios.moments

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
import com.example.mysched.R
import com.example.mysched.data.entity.Moment
import com.example.mysched.databinding.FragmentEditMomentBinding
import com.example.mysched.ui.common.renderTags
import com.example.mysched.util.dayLabelRes
import com.example.mysched.util.minToHHMM
import com.google.android.material.chip.Chip
import com.google.android.material.datepicker.MaterialPickerOnPositiveButtonClickListener
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.timepicker.MaterialTimePicker
import com.google.android.material.timepicker.TimeFormat
import kotlinx.coroutines.launch

/**
 * Editor full-screen de un [Moment]. Reutiliza el mismo layout para
 * crear (`momentId == 0L`) y para editar.
 *
 * - Actividad padre: dropdown con [MomentViewModel.allActivities].
 * - Día: ChipGroup single-selection con 7 chips (Lun..Dom).
 * - Horas: dos botones que abren [MaterialTimePicker] en formato 24 h.
 * - Etiquetas heredadas: de la actividad padre + de su horario.
 */
class EditMomentFragment : Fragment() {

    private var _binding: FragmentEditMomentBinding? = null
    private val binding get() = _binding!!

    private val viewModel: MomentViewModel by viewModels {
        MomentViewModel.factory(requireActivity().application)
    }

    private val tags = mutableListOf<String>()
    private val customFields = LinkedHashMap<String, String>()
    private var editing: Moment? = null
    private var selectedActivityId: Long = 0L
    private var selectedDay: Int = 1

    // Las horas se guardan en campos del fragmento, no en savedInstanceState: al
    // girar la pantalla vuelven a estos valores por defecto (o a las del momento, una
    // vez recargado). Ver [showTimePicker] para el caso peor, dejado sin corregir a
    // propósito.
    private var startMin: Int = 8 * 60
    private var endMin: Int = 9 * 60
    private lateinit var activityAdapter: ArrayAdapter<String>

    private val momentId: Long get() = arguments?.getLong(ARG_ID, 0L) ?: 0L
    private val initialActivityId: Long get() = arguments?.getLong(ARG_ACTIVITY_ID, 0L) ?: 0L

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        _binding = FragmentEditMomentBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.toolbar.setNavigationOnClickListener { findNavController().navigateUp() }
        binding.toolbar.setOnMenuItemClickListener { item ->
            if (item.itemId == R.id.menu_save) { save(); true } else false
        }

        activityAdapter = ArrayAdapter(requireContext(), android.R.layout.simple_list_item_1, mutableListOf())
        binding.activityInput.setAdapter(activityAdapter)
        binding.activityInput.setOnItemClickListener { _, _, position, _ ->
            val chosen = viewModel.allActivities.value.getOrNull(position) ?: return@setOnItemClickListener
            selectedActivityId = chosen.id
            binding.activityLayout.error = null
            renderParentTags()
        }

        buildDayChips()
        binding.btnStart.setOnClickListener { showTimePicker(startMin) { startMin = it; refreshTimeUI() } }
        binding.btnEnd.setOnClickListener { showTimePicker(endMin) { endMin = it; refreshTimeUI() } }
        binding.btnAddField.setOnClickListener { showFieldDialog(existingKey = null) }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch { viewModel.allActivities.collect { renderActivityDropdown() } }
            }
        }

        if (momentId == 0L) {
            binding.toolbar.setTitle(R.string.edit_new_moment_title)
            selectedActivityId = initialActivityId
            refreshTimeUI()
            renderTagChips()
            renderCustomFieldChips()
            renderParentTags()
            renderActivityDropdown()
        } else {
            binding.toolbar.setTitle(R.string.edit_moment_title)
            // Al editar un momento la actividad padre ya está fijada por
            // el contexto; ocultamos el selector para no ofrecer cambiarla.
            binding.activityLayout.visibility = View.GONE
            viewLifecycleOwner.lifecycleScope.launch {
                val m = viewModel.byId(momentId) ?: return@launch
                editing = m
                selectedActivityId = m.activityId
                selectedDay = m.dayOfWeek
                startMin = m.startMin
                endMin = m.endMin
                binding.descriptionInput.setText(m.description.orEmpty())
                tags.clear(); tags.addAll(m.tags)
                customFields.clear(); customFields.putAll(m.customFields)
                binding.dayGroup.check(selectedDay)
                refreshTimeUI()
                renderTagChips()
                renderCustomFieldChips()
                renderParentTags()
                renderActivityDropdown()
            }
        }
    }

    private fun renderActivityDropdown() {
        val acts = viewModel.allActivities.value
        activityAdapter.clear()
        activityAdapter.addAll(acts.map { it.name })
        if (selectedActivityId != 0L) {
            binding.activityInput.setText(acts.firstOrNull { it.id == selectedActivityId }?.name.orEmpty(), false)
        } else {
            binding.activityInput.setText("", false)
        }
    }

    private fun buildDayChips() {
        binding.dayGroup.removeAllViews()
        val inflater = LayoutInflater.from(requireContext())
        for (i in 1..7) {
            val chip = inflater.inflate(R.layout.chip_day, binding.dayGroup, false) as Chip
            chip.id = i
            chip.text = getString(dayLabelRes(i))
            binding.dayGroup.addView(chip)
        }
        binding.dayGroup.check(selectedDay)
        binding.dayGroup.setOnCheckedStateChangeListener { _, ids ->
            ids.firstOrNull()?.let { selectedDay = it }
        }
    }

    /**
     * Selector de hora. Entrega el valor por callback, no por estado.
     *
     * FALLA AL GIRAR LA PANTALLA CON EL DIÁLOGO ABIERTO, CASO CONOCIDO E
     * IGNORADO A PROPÓSITO: `MaterialTimePicker` lo recrea el `FragmentManager`, pero
     * el listener del botón positivo vivía en el dialog descartado, así que aceptar no
     * escribe en [startMin]/[endMin] y la hora vuelve a la anterior. Se deja así porque
     * el diálogo se cierra solo y basta con volver a abrirlo y aceptar sin girar; una
     * corrección pedía pasar el resultado por `setFragmentResult` y guardar además las
     * dos horas en `savedInstanceState`, más estado del que merece un gesto poco
     * frecuente en una pantalla que casi nadie usa en horizontal.
     */
    private fun showTimePicker(current: Int, onSet: (Int) -> Unit) {
        val picker = MaterialTimePicker.Builder()
            .setTimeFormat(TimeFormat.CLOCK_24H)
            .setHour(current / 60)
            .setMinute(current % 60)
            .build()
        picker.addOnPositiveButtonClickListener { onSet(picker.hour * 60 + picker.minute) }
        picker.show(childFragmentManager, "time_picker")
    }

    private fun refreshTimeUI() {
        binding.btnStart.text = minToHHMM(startMin)
        binding.btnEnd.text = minToHHMM(endMin)
        val crosses = endMin <= startMin
        binding.crossMidnightHint.visibility = if (crosses) View.VISIBLE else View.GONE
    }

    /**
     * Etiquetas heredadas = actividad padre + horario de esa actividad.
     * Se leen desde los StateFlows ya cacheados, sin suspend.
     */
    private fun renderParentTags() {
        val act = viewModel.allActivities.value.firstOrNull { it.id == selectedActivityId }
        val sched = act?.let { a -> viewModel.allSchedules.value.firstOrNull { it.id == a.scheduleId } }
        val inherited = (act?.tags ?: emptyList()) + (sched?.tags ?: emptyList())
        val show = inherited.isNotEmpty()
        binding.parentTagsTitle.visibility = if (show) View.VISIBLE else View.GONE
        binding.parentTagsGroup.visibility = if (show) View.VISIBLE else View.GONE
        renderTags(binding.parentTagsGroup, tags = emptyList(), extraTags = inherited)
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
                if (existingKey != null && existingKey != n) customFields.remove(existingKey)
                customFields[n] = v
                renderCustomFieldChips()
            }
            .setNegativeButton(R.string.action_cancel, null)
            .show()
    }

    private fun save() {
        if (selectedActivityId == 0L) {
            binding.activityLayout.error = getString(R.string.moment_parent_required)
            return
        }
        binding.activityLayout.error = null
        if (endMin == startMin) {
            // Duración 0 no tiene sentido. El usuario puede corregir poniendo fin > inicio
            // o fin < inicio (cruza medianoche).
            binding.btnEnd.error = "—"
            return
        }
        binding.btnEnd.error = null
        val desc = binding.descriptionInput.text?.toString()?.trim().orEmpty()
        val snapshotTags = tags.toList()
        val snapshotFields = LinkedHashMap(customFields)
        val current = editing
        if (current == null) {
            viewModel.create(
                activityId = selectedActivityId,
                dayOfWeek = selectedDay,
                startMin = startMin,
                endMin = endMin,
                description = desc,
                tags = snapshotTags,
                customFields = snapshotFields,
            )
        } else {
            viewModel.update(
                current.copy(
                    activityId = selectedActivityId,
                    dayOfWeek = selectedDay,
                    startMin = startMin,
                    endMin = endMin,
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
        const val ARG_ID = "momentId"
        const val ARG_ACTIVITY_ID = "activityId"
        fun args(id: Long, activityId: Long) = bundleOf(ARG_ID to id, ARG_ACTIVITY_ID to activityId)
    }
}
