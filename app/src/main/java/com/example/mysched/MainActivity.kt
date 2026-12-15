package com.example.mysched

import android.os.Bundle
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.navigation.NavController
import androidx.navigation.fragment.NavHostFragment
import com.example.mysched.data.DemoSeed
import com.example.mysched.databinding.ActivityMainBinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Actividad única con tres pestañas. Cada una tiene su propio
 * `NavHostFragment` vivo (patrón multi-back-stack clásico): cambiar de
 * tab es un show/hide que conserva pila de destinos, scroll y vistas,
 * eliminando el delay de recreación de `popUpTo(saveState)`.
 *
 * Control de Atrás: en Navigation 2.9 el callback del `NavController` se
 * habilita sólo con `enableOnBackPressed && profundidad > 1`, sin mirar el
 * ciclo de vida; como los hosts ocultos siguen STARTED, [showTab] apaga
 * el flag de los inactivos para que Atrás afecte únicamente a la pestaña
 * visible (y al llegar a la raíz del tab, salga como siempre).
 */
class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private val controllers = mutableMapOf<Int, NavController>() // menuId -> host

    override fun onCreate(savedInstanceState: Bundle?) {
        // Android 15+ fuerza edge-to-edge; lo habilitamos explícitamente
        // para que los `WindowInsets` lleguen de forma consistente y
        // podamos consumirlos manualmente debajo.
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        TABS.forEach { (menuId, containerId) ->
            val host = supportFragmentManager.findFragmentById(containerId) as NavHostFragment
            controllers[menuId] = host.navController
        }
        binding.bottomNav.setOnItemSelectedListener { item ->
            showTab(item.itemId)
            true
        }
        // Sin restauración: arranca Hoy. Si la hay, showTab usa el tab
        // guardado; el propio BottomNavigationView restaura su resaltado
        // después (mismo valor, y el listener reentrante es idempotente).
        val startTab = savedInstanceState?.getInt(KEY_TAB) ?: R.id.homeFragment
        showTab(startTab)

        applySystemBarInsets()

        // Datos de ejemplo sólo en builds debug para poder inspeccionar
        // la UI sin crear horarios a mano. No pisa datos existentes.
        if (BuildConfig.DEBUG) {
            val repo = MySchedApp.from(application).repository
            lifecycleScope.launch(Dispatchers.IO) { DemoSeed.seedIfEmpty(repo) }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(KEY_TAB, binding.bottomNav.selectedItemId)
    }

    /**
     * Deja visible el host de [menuId]. `hide`/`show` conservan la vista
     * del fragment; `setMaxLifecycle` mantiene las pestañas ocultas en
     * STARTED para que la visible reciba `onResume` al volver (Home
     * refresca así el "hoy" tras cruzar la medianoche) sin detener sus
     * colecciones de Flow.
     */
    private fun showTab(menuId: Int) {
        if (menuId !in controllers.keys) return
        val fm = supportFragmentManager
        TABS.forEach { (id, containerId) ->
            val shown = id == menuId
            fm.findFragmentById(containerId)?.let { host ->
                fm.beginTransaction().apply {
                    if (shown) show(host) else hide(host)
                    setMaxLifecycle(host, if (shown) Lifecycle.State.RESUMED else Lifecycle.State.STARTED)
                }.commit()
            }
            controllers.getValue(id).enableOnBackPressed(shown)
        }
        if (binding.bottomNav.selectedItemId != menuId) {
            // Sincroniza el resaltado cuando showTab no viene del toque
            // (restauración); el listener reentrante es idempotente.
            binding.bottomNav.selectedItemId = menuId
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
        private const val KEY_TAB = "selected_tab"

        /** menuId del bottom nav -> contenedor de su NavHostFragment. */
        private val TABS = mapOf(
            R.id.homeFragment to R.id.home_nav_host,
            R.id.scheduleListFragment to R.id.schedules_nav_host,
            R.id.settingsFragment to R.id.settings_nav_host,
        )
    }
}
