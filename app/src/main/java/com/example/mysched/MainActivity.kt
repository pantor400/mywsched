package com.example.mysched

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.lifecycle.lifecycleScope
import androidx.navigation.NavController
import androidx.navigation.fragment.NavHostFragment
import androidx.navigation.ui.setupWithNavController
import com.example.mysched.data.DemoSeed
import com.example.mysched.data.ScheduleRepository
import com.example.mysched.databinding.ActivityMainBinding
import com.example.mysched.util.BackupManager
import com.example.mysched.util.JsonDocuments
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var navController: NavController

    private val repo: ScheduleRepository
        get() = MySchedApp.from(application).repository

    override fun onCreate(savedInstanceState: Bundle?) {
        // Android 15+ fuerza edge-to-edge; lo habilitamos explícitamente
        // para que los `WindowInsets` lleguen de forma consistente y
        // podamos consumirlos manualmente debajo.
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val navHost = supportFragmentManager
            .findFragmentById(R.id.nav_host) as NavHostFragment
        navController = navHost.navController
        binding.bottomNav.setupWithNavController(navController)
        fixTabHighlightForSubDestinations()

        applySystemBarInsets()

        // Datos de ejemplo sólo en builds debug para poder inspeccionar
        // la UI sin crear horarios a mano. No pisa datos existentes.
        if (BuildConfig.DEBUG) {
            lifecycleScope.launch(Dispatchers.IO) { DemoSeed.seedIfEmpty(repo) }
        }

        // savedInstanceState == null evita reimportar al girar el teléfono:
        // la actividad recibe el mismo Intent ACTION_SEND en cada onCreate.
        if (savedInstanceState == null) handleIncomingShare(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        // La actividad ya estaba viva (el launcher la trae al frente): el
        // archivo compartido también hay que procesarlo aquí.
        handleIncomingShare(intent)
    }

    /**
     * Un JSON compartido hacia mySched se **añade** a lo que ya haya; por esta
     * ruta nunca se reemplaza la base de datos, para que recibir no pueda
     * borrar datos de nadie. Después se salta a la lista de horarios para que
     * el resultado sea visible.
     */
    private fun handleIncomingShare(intent: Intent) {
        if (intent.action != Intent.ACTION_SEND) return
        val uri = shareStreamOf(intent) ?: return
        lifecycleScope.launch {
            val message = runCatching {
                BackupManager.importMerge(repo, JsonDocuments.read(this@MainActivity, uri))
            }.fold(
                onSuccess = {
                    binding.bottomNav.selectedItemId = R.id.scheduleListFragment
                    getString(R.string.import_added_ok, it.schedules, it.activities, it.moments)
                },
                onFailure = {
                    Log.w(TAG_IMPORT, "fallo al importar un JSON recibido", it)
                    getString(R.string.settings_import_fail, it.message ?: it.javaClass.simpleName)
                },
            )
            Toast.makeText(this@MainActivity, message, Toast.LENGTH_LONG).show()
        }
    }

    /** Lee EXTRA_STREAM usando el getter tipado que exige Android 13+. */
    private fun shareStreamOf(intent: Intent): Uri? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(Intent.EXTRA_STREAM)
        }

    /**
     * El nav graph es plano: los sub-destinos (listas anidadas y editores) no
     * tienen un `parentDestId` enlazado a un item del menú, así que
     * `setupWithNavController` deja resaltada la última pestaña pulsada
     * (p. ej. Configuración) al volver a un editor de Horarios. Mapeamos
     * cada destino a su pestaña y actualizamos sólo el estado visual con
     * `isChecked`, nunca `selectedItemId`, para no re-disparar navegación.
     */
    private fun fixTabHighlightForSubDestinations() {
        navController.addOnDestinationChangedListener { _, destination, _ ->
            val tabId = TAB_FOR_DESTINATION[destination.id] ?: return@addOnDestinationChangedListener
            binding.bottomNav.menu.findItem(tabId)?.isChecked = true
        }
    }

    /**
     * Añade padding superior (status bar + cutout) al root y padding
     * inferior (navigation bar de gestos) al [bottomNav] para que la UI
     * no quede tapada por las barras del sistema.
     */
    private fun applySystemBarInsets() {
        val root = binding.root
        val initialRootPadTop = root.paddingTop
        val initialRootPadLeft = root.paddingLeft
        val initialRootPadRight = root.paddingRight
        val initialBottomPad = binding.bottomNav.paddingBottom

        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or
                    WindowInsetsCompat.Type.displayCutout(),
            )
            v.updatePadding(
                left = initialRootPadLeft + bars.left,
                top = initialRootPadTop + bars.top,
                right = initialRootPadRight + bars.right,
            )
            // El BottomNav vive *dentro* del root, así que sólo le
            // afecta el borde inferior (la barra de gestos).
            binding.bottomNav.updatePadding(bottom = initialBottomPad + bars.bottom)
            insets
        }
    }

    companion object {
        private const val TAG_IMPORT = "mySchedImport"
        private val TAB_FOR_DESTINATION = mapOf(
            R.id.homeFragment to R.id.homeFragment,
            R.id.scheduleListFragment to R.id.scheduleListFragment,
            R.id.editScheduleFragment to R.id.scheduleListFragment,
            R.id.activityListFragment to R.id.scheduleListFragment,
            R.id.weeklyScheduleFragment to R.id.scheduleListFragment,
            R.id.editActivityFragment to R.id.scheduleListFragment,
            R.id.momentListFragment to R.id.scheduleListFragment,
            R.id.editMomentFragment to R.id.scheduleListFragment,
            R.id.settingsFragment to R.id.settingsFragment,
        )
    }
}
