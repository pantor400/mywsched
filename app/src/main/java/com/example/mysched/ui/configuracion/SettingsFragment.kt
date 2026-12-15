package com.example.mysched.ui.configuracion

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.example.mysched.MySchedApp
import com.example.mysched.R
import com.example.mysched.data.ScheduleRepository
import com.example.mysched.data.prefs.AppPrefs
import com.example.mysched.databinding.FragmentSettingsBinding
import com.example.mysched.util.BackupManager
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.textfield.TextInputEditText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Pestaña **Configuración**.
 *
 * - Apariencia: selector de tema (auto/claro/oscuro).
 * - Datos: exportar/importar JSON vía SAF y borrado total con doble
 *   confirmación (escribir `BORRAR`).
 *
 * El formato de hora se resolvió quitar: la app sigue a `DateFormat.
 * is24HourFormat(ctx)` del sistema y deja de exponerse aquí. La gestión
 * global de etiquetas tampoco se ofrece en esta pantalla; vive en cada
 * editor de horario/actividad/momento.
 */
class SettingsFragment : Fragment() {

    private var _binding: FragmentSettingsBinding? = null
    private val binding get() = _binding!!

    private val repo: ScheduleRepository
        get() = (requireActivity().application as MySchedApp).repository

    private val exportLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        uri ?: return@registerForActivityResult
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val json = withContext(Dispatchers.IO) { BackupManager.export(repo) }
                withContext(Dispatchers.IO) {
                    requireContext().contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(json.toByteArray())
                    } ?: error("No se pudo abrir el flujo de salida")
                }
                toast(R.string.settings_export_ok)
            } catch (e: Exception) {
                toast(getString(R.string.settings_export_fail, e.message ?: e.javaClass.simpleName))
            }
        }
    }

    private val importLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        uri ?: return@registerForActivityResult
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val json = withContext(Dispatchers.IO) {
                    requireContext().contentResolver.openInputStream(uri)?.use { input ->
                        input.readBytes().decodeToString()
                    } ?: error("No se pudo abrir el flujo de entrada")
                }
                BackupManager.import(repo, json)
                toast(R.string.settings_import_ok)
            } catch (e: Exception) {
                toast(getString(R.string.settings_import_fail, e.message ?: e.javaClass.simpleName))
            }
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        _binding = FragmentSettingsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        setupThemePicker()
        setupDataSection()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    // ---------- Apariencia ----------

    private val themeLabels by lazy {
        arrayOf(
            getString(R.string.settings_theme_auto),
            getString(R.string.settings_theme_light),
            getString(R.string.settings_theme_dark),
        )
    }
    private val themeCodes = listOf(AppPrefs.THEME_AUTO, AppPrefs.THEME_LIGHT, AppPrefs.THEME_DARK)

    /**
     * Botón + diálogo de opciones. Se usó un ExposedDropdownMenu
     * (MaterialAutoCompleteTextView) pero su filtrado interno ocultaba las
     * demás opciones una vez seleccionado un valor; el diálogo con
     * [setItems] muestra siempre las tres y no recorta el texto.
     */
    private fun setupThemePicker() {
        updateThemeButton()
        binding.themeButton.setOnClickListener {
            MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.settings_theme_label)
                .setItems(themeLabels) { _, which ->
                    themeCodes.getOrNull(which)?.let {
                        AppPrefs.setTheme(requireContext(), it)
                        updateThemeButton()
                    }
                }
                .show()
        }
    }

    private fun updateThemeButton() {
        val idx = themeCodes.indexOf(AppPrefs.theme).coerceAtLeast(0)
        binding.themeButton.text = themeLabels[idx]
    }

    // ---------- Datos ----------

    private fun setupDataSection() {
        binding.btnExport.setOnClickListener {
            val suggested = "mysched-" +
                SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date()) + ".json"
            exportLauncher.launch(suggested)
        }
        binding.btnImport.setOnClickListener {
            importLauncher.launch(arrayOf("application/json", "text/plain", "text/*", "*/*"))
        }
        binding.btnWipe.setOnClickListener { confirmWipe() }
    }

    private fun confirmWipe() {
        val view = layoutInflater.inflate(R.layout.dialog_single_input, null)
        val input = view.findViewById<TextInputEditText>(R.id.single_input)
        input.hint = getString(R.string.settings_wipe_confirm_hint)
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.settings_wipe_title)
            .setMessage(R.string.settings_wipe_message)
            .setView(view)
            .setNegativeButton(R.string.action_cancel, null)
            .setPositiveButton(R.string.settings_wipe_confirm) { _, _ ->
                val typed = input.text?.toString()?.trim().orEmpty()
                if (!typed.equals("BORRAR", ignoreCase = true)) {
                    toast(R.string.settings_wipe_bad_confirm)
                    return@setPositiveButton
                }
                viewLifecycleOwner.lifecycleScope.launch {
                    repo.wipeAll()
                    toast(R.string.settings_wipe_done)
                }
            }
            .show()
    }

    private fun toast(msg: String) {
        if (isAdded) Toast.makeText(requireContext(), msg, Toast.LENGTH_SHORT).show()
    }

    private fun toast(res: Int) {
        if (isAdded) Toast.makeText(requireContext(), res, Toast.LENGTH_SHORT).show()
    }
}
