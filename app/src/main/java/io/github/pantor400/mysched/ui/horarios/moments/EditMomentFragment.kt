package io.github.pantor400.mysched.ui.horarios.moments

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
import io.github.pantor400.mysched.data.entity.Moment
import io.github.pantor400.mysched.databinding.FragmentEditMomentBinding
import io.github.pantor400.mysched.ui.common.renderTags
import io.github.pantor400.mysched.util.dayLabelRes
import io.github.pantor400.mysched.util.minToHHMM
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
 *
 * Al girar la pantalla se conservan el día y las dos horas ([onSaveInstanceState]) y el
 * selector de hora abierto sigue funcionando ([rehookTimePickers]). Los cuadros de texto
 * (etiquetas y campos personalizados) NO: son `AlertDialog` anónimos que el sistema
 * descarta con la rotación y lo escrito se pierde; caso conocido y dejado sin corregir
 * a propósito, ver [showFieldDialog].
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

    // Día y horas son el estado propio del editor: se restauran en
    // [onSaveInstanceState] para que girar la pantalla no los devuelva a los valores de
    // origen (ni a los del momento guardado, que llegan después por coroutine).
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
        savedInstanceState?.let {
            selectedDay = it.getInt(STATE_DAY, selectedDay)
            startMin = it.getInt(STATE_START, startMin)
            endMin = it.getInt(STATE_END, endMin)
        }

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
        binding.btnStart.setOnClickListener { showTimePicker(TAG_PICKER_START, startMin) { startMin = it } }
        binding.btnEnd.setOnClickListener { showTimePicker(TAG_PICKER_END, endMin) { endMin = it } }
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
                // Tras un giro, lo que el usuario ya había tocado manda sobre lo
                // guardado: si no, esta recarga lo revertiría a las horas del momento.
                if (savedInstanceState == null) {
                    selectedDay = m.dayOfWeek
                    startMin = m.startMin
                    endMin = m.endMin
                    binding.dayGroup.check(selectedDay)
                }
                binding.descriptionInput.setText(m.description.orEmpty())
                tags.clear(); tags.addAll(m.tags)
                customFields.clear(); customFields.putAll(m.customFields)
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
     * Abre el [MaterialTimePicker] del campo [tag] ([TAG_PICKER_START] o
     * [TAG_PICKER_END]) y enlaza su botón positivo sobre [onSet].
     *
     * La etiqueta es lo que permite reencontrar el diálogo después de girar: el
     * `FragmentManager` recrea el `MaterialTimePicker` (que sí conserva la hora
     * elegida, la guarda en su propio estado), pero el listener vivía en la instancia
     * descartada, así que aceptar no escribía nada. [rehookTimePickers] lo vuelve a
     * enganchar en la recreación.
     */
    private fun showTimePicker(tag: String, current: Int, onSet: (Int) -> Unit) {
        if (childFragmentManager.findFragmentByTag(tag) != null) return
        val picker = MaterialTimePicker.Builder()
            .setTimeFormat(TimeFormat.CLOCK_24H)
            .setHour(current / 60)
            .setMinute(current % 60)
            .build()
        linkPositive(picker, onSet)
        picker.show(childFragmentManager, tag)
    }

    /** Al recrearse el fragmento, los selectores que siguen abiertos pierden su listener. */
    override fun onStart() {
        super.onStart()
        rehookTimePickers()
    }

    /**
     * Reengancha el botón positivo de los [MaterialTimePicker] que siguen vivos.
     *
     * `executePendingTransactions` antes de buscar: la restauración de los fragments
     * hijos llega como transacción pendiente, y sin ejecutarla el diálogo aún no
     * aparecería por etiqueta.
     */
    private fun rehookTimePickers() {
        childFragmentManager.executePendingTransactions()
        (childFragmentManager.findFragmentByTag(TAG_PICKER_START) as? MaterialTimePicker)
            ?.let { linkPositive(it) { value -> startMin = value } }
        (childFragmentManager.findFragmentByTag(TAG_PICKER_END) as? MaterialTimePicker)
            ?.let { linkPositive(it) { value -> endMin = value } }
    }

    /** Un solo listener por diálogo: se limpia antes por si [rehookTimePickers] repite. */
    private fun linkPositive(picker: MaterialTimePicker, onSet: (Int) -> Unit) {
        picker.clearOnPositiveButtonClickListeners()
        picker.addOnPositiveButtonClickListener {
            onSet(picker.hour * 60 + picker.minute)
            refreshTimeUI()
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(STATE_DAY, selectedDay)
        outState.putInt(STATE_START, startMin)
        outState.putInt(STATE_END, endMin)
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

    /**
     * Diálogo de texto de una etiqueta.
     *
     * CASO CONOCIDO E IGNORADO A PROPÓSITO: es un `AlertDialog` construido a mano, sin
     * fragmento propio ni estado guardado, así que al girar la pantalla se cierra y lo
     * escrito se pierde (y lo mismo pasa con las etiquetas y los campos añadidos en esta
     * sesión, que se recargan desde la base de datos). Corregirlo pide convertir cada
     * diálogo a un `DialogFragment` con su clave en `savedInstanceState`, más estructura
     * de la que merece una rotación a mitad de edición.
     */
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

    /** Igual que [showAddTagDialog]: se cierra al girar y pierde lo escrito, sin corregir. */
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

        /** Etiquetas de los dos `MaterialTimePicker`: identifican el campo al girar. */
        private const val TAG_PICKER_START = "time_picker_start"
        private const val TAG_PICKER_END = "time_picker_end"
        private const val STATE_DAY = "day"
        private const val STATE_START = "startMin"
        private const val STATE_END = "endMin"

        fun args(id: Long, activityId: Long) = bundleOf(ARG_ID to id, ARG_ACTIVITY_ID to activityId)
    }
}
