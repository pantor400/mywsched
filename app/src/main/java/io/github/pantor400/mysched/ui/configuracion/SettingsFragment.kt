package io.github.pantor400.mysched.ui.configuracion

import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.net.toUri
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import io.github.pantor400.mysched.BuildConfig
import io.github.pantor400.mysched.MySchedApp
import io.github.pantor400.mysched.R
import io.github.pantor400.mysched.data.ScheduleRepository
import io.github.pantor400.mysched.data.prefs.AppPrefs
import io.github.pantor400.mysched.data.prefs.NotificationPrefs
import io.github.pantor400.mysched.databinding.FragmentSettingsBinding
import io.github.pantor400.mysched.util.BackupManager
import io.github.pantor400.mysched.util.JsonDocuments
import io.github.pantor400.mysched.util.ScheduleShare
import io.github.pantor400.mysched.widget.WidgetUpdater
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
 *   confirmación (escribir `BORRAR`). Al importar se pregunta el modo:
 *   **añadir** (no se pierde nada) o **reemplazar** (restaura la copia tal
 *   cual, y por eso exige confirmación explícita).
 *
 * El formato de hora se resolvió quitar: la app sigue a `DateFormat.
 * is24HourFormat(ctx)` del sistema y deja de exponerse aquí. La gestión
 * global de etiquetas tampoco se ofrece en esta pantalla; vive en cada
 * editor de horario/actividad/momento.
 *
 * Al final hay un bloque **Acerca de** con el enlace a la política de privacidad:
 * Google Play lo exige dentro de la app además de en la ficha de la tienda, así que
 * no es un adorno (ver `docs/publicacion.md`).
 */
class SettingsFragment : Fragment() {

    private var _binding: FragmentSettingsBinding? = null
    private val binding get() = _binding!!

    private val repo: ScheduleRepository
        get() = (requireActivity().application as MySchedApp).repository

    /** Modo elegido en [chooseImportMode]; se lee al volver del selector. */
    private enum class ImportMode { ADD, REPLACE }
    private var importMode = ImportMode.ADD

    private val exportLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        uri ?: return@registerForActivityResult
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val json = withContext(Dispatchers.IO) { BackupManager.export(repo) }
                JsonDocuments.write(requireContext(), uri, json)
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
        val replace = importMode == ImportMode.REPLACE
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val json = JsonDocuments.read(requireContext(), uri)
                if (replace) {
                    BackupManager.importReplace(repo, json)
                    toast(R.string.settings_import_ok)
                } else {
                    val added = BackupManager.importMerge(repo, json)
                    toast(
                        getString(
                            R.string.import_added_ok,
                            added.schedules, added.activities, added.moments,
                        ),
                    )
                }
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
        savedInstanceState?.getString(STATE_IMPORT_MODE)
            ?.let { runCatching { ImportMode.valueOf(it) }.getOrNull() }
            ?.let { importMode = it }
        setupThemePicker()
        setupNotificationsSection()
        setupDataSection()
        setupAboutSection()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    /**
     * El modo sobrevive a la rotación: si se gira el teléfono con el selector
     * abierto, el fragment se recrea y sin esto el resultado caería en ADD.
     */
    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(STATE_IMPORT_MODE, importMode.name)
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
     *
     * Los widgets se repintan a mano: los colores salen de `values/` o
     * `values-night/` según el tema, y un RemoteViews ya dibujado no sigue por
     * sí solo al `AppCompatDelegate`.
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
                        WidgetUpdater.refreshAll(requireContext())
                    }
                }
                .show()
        }
    }

    private fun updateThemeButton() {
        val idx = themeCodes.indexOf(AppPrefs.theme).coerceAtLeast(0)
        binding.themeButton.text = themeLabels[idx]
    }

    // ---------- Avisos ----------

    /**
     * Interruptor global de avisos y selector de antelación (minutos antes de
     * la hora prevista del momento). Cambiar cualquiera de los dos incrementa
     * NotificationPrefs.version y el observador de MySchedApp reprograma las
     * alarmas; aquí no hay que tocar AlarmManager.
     */
    private fun setupNotificationsSection() {
        binding.notifSwitch.isChecked = NotificationPrefs.isEnabled(requireContext())
        binding.notifSwitch.setOnCheckedChangeListener { _, checked ->
            NotificationPrefs.setEnabled(requireContext(), checked)
        }
        updateLeadButton()
        binding.leadButton.setOnClickListener {
            val options = NotificationPrefs.LEAD_OPTIONS
            val labels = options.map { leadLabel(it) }.toTypedArray()
            MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.settings_notifications_lead)
                .setItems(labels) { _, which ->
                    options.getOrNull(which)?.let {
                        NotificationPrefs.setLeadMinutes(requireContext(), it)
                        updateLeadButton()
                    }
                }
                .setNegativeButton(R.string.action_cancel, null)
                .show()
        }
    }

    private fun updateLeadButton() {
        binding.leadButton.text = leadLabel(NotificationPrefs.leadMinutes(requireContext()))
    }

    private fun leadLabel(minutes: Int): String =
        if (minutes == 0) getString(R.string.settings_lead_zero)
        else getString(R.string.settings_lead_minutes, minutes)

    // ---------- Datos ----------

    private fun setupDataSection() {
        binding.btnExport.setOnClickListener {
            val suggested = "mysched-" +
                SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date()) + ".json"
            exportLauncher.launch(suggested)
        }
        binding.btnImport.setOnClickListener { chooseImportMode() }
        binding.btnWipe.setOnClickListener { confirmWipe() }
    }

    /**
     * Antes de abrir el selector se decide el modo, porque el picker de
     * documentos no da ningún sitio para preguntar después. Añadir es la opción
     * por defecto y la única que no puede destruir datos.
     */
    private fun chooseImportMode() {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.settings_import_title)
            .setItems(R.array.import_modes) { _, which ->
                if (which == 0) launchPicker(ImportMode.ADD) else confirmReplace()
            }
            .setNegativeButton(R.string.action_cancel, null)
            .show()
    }

    private fun confirmReplace() {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.settings_import_replace_title)
            .setMessage(R.string.settings_import_replace_message)
            .setPositiveButton(R.string.settings_import_replace_confirm) { _, _ ->
                launchPicker(ImportMode.REPLACE)
            }
            .setNegativeButton(R.string.action_cancel, null)
            .show()
    }

    private fun launchPicker(mode: ImportMode) {
        importMode = mode
        importLauncher.launch(
            arrayOf(ScheduleShare.MIME_TYPE, "text/plain", "text/*", "*/*"),
        )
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

    // ---------- Acerca de ----------

    /**
     * Enlace a la política de privacidad y versión instalada.
     *
     * La URL vive en `@string/settings_privacy_url` para poder cambiarla sin tocar
     * código; se abre fuera, porque lo que hay que hospedar es el texto completo
     * (`PRIVACY.md`). Si el teléfono no tiene navegador se avisa por toast en lugar
     * de dejar el toque sin respuesta.
     */
    private fun setupAboutSection() {
        binding.versionText.text = getString(R.string.settings_version, BuildConfig.VERSION_NAME)
        binding.btnPrivacy.setOnClickListener {
            val url = getString(R.string.settings_privacy_url)
            try {
                startActivity(Intent(Intent.ACTION_VIEW, url.toUri()))
            } catch (e: ActivityNotFoundException) {
                toast(R.string.settings_privacy_fail)
            }
        }
    }

    private fun toast(msg: String) {
        if (isAdded) Toast.makeText(requireContext(), msg, Toast.LENGTH_SHORT).show()
    }

    private fun toast(res: Int) {
        if (isAdded) Toast.makeText(requireContext(), res, Toast.LENGTH_SHORT).show()
    }

    private companion object {
        const val STATE_IMPORT_MODE = "import_mode"
    }
}
