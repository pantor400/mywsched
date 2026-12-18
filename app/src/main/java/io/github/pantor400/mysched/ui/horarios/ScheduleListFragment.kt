package io.github.pantor400.mysched.ui.horarios

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.LinearLayoutManager
import io.github.pantor400.mysched.MySchedApp
import io.github.pantor400.mysched.R
import io.github.pantor400.mysched.data.ScheduleRepository
import io.github.pantor400.mysched.data.entity.Schedule
import io.github.pantor400.mysched.databinding.FragmentScheduleListBinding
import io.github.pantor400.mysched.util.BackupManager
import io.github.pantor400.mysched.util.JsonDocuments
import io.github.pantor400.mysched.util.ScheduleShare
import io.github.pantor400.mysched.ui.common.showCardMenu
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import com.google.android.material.textfield.TextInputEditText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ScheduleListFragment : Fragment() {

    private var _binding: FragmentScheduleListBinding? = null
    private val binding get() = _binding!!

    private val repo: ScheduleRepository
        get() = (requireActivity().application as MySchedApp).repository

    private val viewModel: ScheduleViewModel by viewModels {
        ScheduleViewModel.factory(requireActivity().application)
    }
    private lateinit var adapter: ScheduleAdapter

    /** Importa un JSON y lo AÑADE a lo existente: ids nuevos, nada se borra. */
    private val importLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        uri ?: return@registerForActivityResult
        viewLifecycleOwner.lifecycleScope.launch {
            val message = runCatching {
                BackupManager.importMerge(repo, JsonDocuments.read(requireContext(), uri))
            }.fold(
                onSuccess = {
                    getString(R.string.import_added_ok, it.schedules, it.activities, it.moments)
                },
                onFailure = {
                    getString(R.string.settings_import_fail, it.message ?: it.javaClass.simpleName)
                },
            )
            Snackbar.make(binding.root, message, Snackbar.LENGTH_LONG).show()
        }
    }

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
            onWeeklyClick = { s -> openWeekly(s.id) },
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

    private fun openWeekly(scheduleId: Long) {
        findNavController().navigate(
            R.id.action_scheduleList_to_weeklySchedule,
            bundleOf("scheduleId" to scheduleId),
        )
    }

    private fun showAddMenu(anchor: View) {
        anchor.showCardMenu(R.menu.menu_schedule_list_add) { id ->
            when (id) {
                R.id.menu_add_schedule -> { openEdit(0L); true }
                R.id.menu_add_activity -> { showPickParentHint(); true }
                R.id.menu_add_moment -> { showPickParentHint(); true }
                R.id.menu_import_schedule -> {
                    importLauncher.launch(
                        arrayOf(ScheduleShare.MIME_TYPE, "text/plain", "text/*"),
                    )
                    true
                }
                else -> false
            }
        }
    }

    private fun showLongMenu(schedule: Schedule, anchor: View) {
        anchor.showCardMenu(R.menu.menu_schedule_longpress) { id ->
            when (id) {
                R.id.menu_item_edit -> { openEdit(schedule.id); true }
                R.id.menu_item_rename -> { showRenameDialog(schedule); true }
                R.id.menu_schedule_share -> { shareSchedule(schedule); true }
                R.id.menu_item_delete -> { showDeleteDialog(schedule); true }
                else -> false
            }
        }
    }

    /**
     * Genera el JSON de este horario (con sus actividades y momentos) y abre el
     * selector de destino. Se escribe en cacheDir y se entrega vía FileProvider,
     * nunca con una ruta file:// (Android 7+ lo rechazaría).
     */
    private fun shareSchedule(schedule: Schedule) {
        viewLifecycleOwner.lifecycleScope.launch {
            val failure = runCatching {
                val json = withContext(Dispatchers.IO) {
                    BackupManager.exportSchedule(repo, schedule.id)
                } ?: error(getString(R.string.share_schedule_gone))
                startActivity(
                    ScheduleShare.sendIntent(
                        requireContext(),
                        ScheduleShare.fileNameFor(schedule.name),
                        json,
                        getString(R.string.share_schedule_text, schedule.name),
                    ),
                )
            }.exceptionOrNull()
            failure?.let {
                Snackbar.make(binding.root, it.message ?: it.javaClass.simpleName, Snackbar.LENGTH_SHORT)
                    .show()
            }
        }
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

    /**
     * Desde la lista de horarios no hay contexto suficiente para crear una
     * actividad o un momento: falta el padre. Se avisa de que hay que entrar
     * antes en el horario / la actividad donde debe quedar.
     */
    private fun showPickParentHint() {
        Snackbar.make(binding.root, R.string.pick_parent_first, Snackbar.LENGTH_SHORT).show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        binding.list.adapter = null
        _binding = null
    }
}
