package io.github.pantor400.mysched

import android.app.AlarmManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.util.Log
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.os.bundleOf
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.lifecycle.lifecycleScope
import androidx.navigation.NavController
import androidx.navigation.fragment.NavHostFragment
import androidx.navigation.ui.setupWithNavController
import androidx.navigation.navOptions
import io.github.pantor400.mysched.data.DemoSeed
import io.github.pantor400.mysched.data.ScheduleRepository
import io.github.pantor400.mysched.data.prefs.NotificationPrefs
import io.github.pantor400.mysched.databinding.ActivityMainBinding
import io.github.pantor400.mysched.notifications.MomentNotifications
import io.github.pantor400.mysched.ui.home.HomeFragment
import io.github.pantor400.mysched.ui.horarios.weekly.WeeklyScheduleFragment
import io.github.pantor400.mysched.util.BackupManager
import io.github.pantor400.mysched.util.JsonDocuments
import io.github.pantor400.mysched.widget.WidgetLaunch
import io.github.pantor400.mysched.widget.WidgetRequest
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var navController: NavController

    /** Destino pedido al tocar un widget, pendiente de que la navegación exista. */
    private var widgetRequest: WidgetRequest? = null
    private var pendingHomeRequest: WidgetRequest.Moment? = null

    private val repo: ScheduleRepository
        get() = MySchedApp.from(application).repository

    /** Solicita POST_NOTIFICATIONS (Android 13+); si se deniega, no hay avisos. */
    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        NotificationPrefs.setNotifPermissionAsked(this)
        // Denegación definitiva: el sistema no volverá a preguntar.
        if (!granted &&
            !shouldShowRequestPermissionRationale(android.Manifest.permission.POST_NOTIFICATIONS)
        ) {
            showNotificationPermissionHelp()
        }
    }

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
        if (savedInstanceState == null) {
            handleIncomingShare(intent)
            widgetRequest = WidgetLaunch.requestOf(intent)
            requestNotificationPermissionIfNeeded()
            promptExactAlarmIfNeeded()
            promptBatteryExemptionIfNeeded()
        }
    }

    /**
     * Pide el permiso de notificaciones solo con los avisos activos (sin
     * ellos no hay nada que notificar). Tras una denegación definitiva el
     * sistema ya no vuelve a preguntar: entonces se guía a los ajustes de la
     * app en vez de dejar los avisos muertos en silencio.
     */
    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        if (!NotificationPrefs.isEnabled(this)) return
        if (MomentNotifications.hasPermission(this)) return
        val asked = NotificationPrefs.isNotifPermissionAsked(this)
        val rationale = shouldShowRequestPermissionRationale(
            android.Manifest.permission.POST_NOTIFICATIONS,
        )
        if (asked && !rationale) {
            showNotificationPermissionHelp()
            return
        }
        // Nunca se pidió, o se denegó una vez (el sistema aún permite
        // volver a preguntar en lanzamientos posteriores).
        notificationPermissionLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
    }

    /** Guía a la pantalla de notificaciones de la app (denegación definitiva). */
    private fun showNotificationPermissionHelp() {
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.notif_perm_help_title)
            .setMessage(R.string.notif_perm_help_message)
            .setNegativeButton(R.string.action_cancel, null)
            .setPositiveButton(R.string.notif_exact_alarm_open) { _, _ ->
                val detailsIntent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                    data = Uri.fromParts("package", packageName, null)
                }
                // minSdk 26: ACTION_APP_NOTIFICATION_SETTINGS siempre está
                // disponible; se mantiene el fallback por ROMs que lo omiten.
                val settingsIntent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                    putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
                }
                runCatching { startActivity(settingsIntent) }.onFailure {
                    startActivity(detailsIntent)
                }
            }
            .show()
    }

    /**
     * En Android 12+ las alarmas exactas necesitan «Alarmas y recordatorios».
     * Si no se concedió (y los avisos están activos), se explica y se abre la
     * pantalla del sistema; sin ella el programador cae a alarmas inexactas.
     */
    private fun promptExactAlarmIfNeeded() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        if (!NotificationPrefs.isEnabled(this)) return
        val am = getSystemService(AlarmManager::class.java)
        if (am.canScheduleExactAlarms()) return
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.notif_exact_alarm_title)
            .setMessage(R.string.notif_exact_alarm_message)
            .setNegativeButton(R.string.action_cancel, null)
            .setPositiveButton(R.string.notif_exact_alarm_open) { _, _ ->
                val settingsIntent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                    data = Uri.fromParts("package", packageName, null)
                }
                startActivity(settingsIntent)
            }
            .show()
    }

    /**
     * Sin exención de optimización de batería, en ROMs como HyperOS las
     * alarmas exactas de apps en segundo plano se retrasan minutos. Se pregunta
     * una sola vez: si ya se eximió (o ya se preguntó), no se molesta más.
     *
     * El `@Suppress` es la política de Play Store sobre
     * REQUEST_IGNORE_BATTERY_OPTIMIZATIONS: publicada en la tienda, la justificación
     * se escribe en su formulario de permisos (ver `docs/publicacion.md`), y mientras
     * tanto el permiso se sigue ofreciendo sólo detrás de un diálogo que se puede
     * rechazar, porque sin la exención HyperOS retrasa las alarmas minutos.
     */
    @Suppress("BatteryLife")
    private fun promptBatteryExemptionIfNeeded() {
        if (!NotificationPrefs.isEnabled(this)) return
        if (NotificationPrefs.isBatteryExemptionAsked(this)) return
        val pm = getSystemService(PowerManager::class.java)
        if (pm.isIgnoringBatteryOptimizations(packageName)) {
            NotificationPrefs.setBatteryExemptionAsked(this)
            return
        }
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.notif_battery_title)
            .setMessage(R.string.notif_battery_message)
            .setNegativeButton(R.string.action_cancel, null)
            .setPositiveButton(R.string.notif_exact_alarm_open) { _, _ ->
                NotificationPrefs.setBatteryExemptionAsked(this)
                val settingsIntent = Intent(
                    Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                ).apply {
                    data = Uri.fromParts("package", packageName, null)
                }
                runCatching { startActivity(settingsIntent) }.onFailure {
                    startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                }
            }
            .show()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        // La actividad ya estaba viva (el launcher la trae al frente): el
        // archivo compartido también hay que procesarlo aquí.
        handleIncomingShare(intent)
        widgetRequest = WidgetLaunch.requestOf(intent)
        applyWidgetRequest()
    }

    /**
     * En [onResume] y no en [onCreate]: al abrir en frío desde un widget,
     * el NavHostFragment aún no ha montado su destino inicial y navegar antes de
     * eso se pierde.
     */
    override fun onResume() {
        super.onResume()
        applyWidgetRequest()
    }

    /** Reparte lo que pidió un toque en un widget; se consume al tomarlo. */
    private fun applyWidgetRequest() {
        when (val request = widgetRequest) {
            null -> Unit
            is WidgetRequest.Week -> {
                widgetRequest = null
                openWeekOfWidget(request.scheduleId)
            }

            is WidgetRequest.Moment -> {
                widgetRequest = null
                openMomentOfWidget(request)
            }
        }
    }

    /**
     * Vista semanal del horario; si el widget pintaba todos, la lista de horarios.
     *
     * Se navega con el [navController] en vez de tocar `bottomNav.selectedItemId`:
     * [fixTabHighlightForSubDestinations] marca la pestaña con `isChecked`, así que el
     * menú puede tener Horarios seleccionada sin estar la app en Horarios, y volver a
     * asignar `selectedItemId` no dispara nada.
     */
    private fun openWeekOfWidget(scheduleId: Long) {
        // La lista de horarios queda debajo de la semanal: es el destino al que debe
        // devolver el botón «volver» de la cabecera (`navigateUp`), igual que al entrar
        // desde la app. Al volver a ella se quita cualquier semanal anterior, así que
        // dos toques seguidos a dos widgets no apilan dos vistas semanales.
        ensureScheduleListOnTop()
        if (scheduleId == 0L) return
        navController.navigate(
            R.id.weeklyScheduleFragment,
            bundleOf(WeeklyScheduleFragment.ARG_SCHEDULE_ID to scheduleId),
        )
    }

    /**
     * Deja [R.id.scheduleListFragment] en la cima de la pila. Si ya está, se regresa a
     * ella y se descarta lo de encima; si no, se navega partiendo de Home.
     *
     * `launchSingleTop` con `popUpTo(Home) { saveState = true }` son lo que aplica
     * `setupWithNavController` al pulsar una pestaña, y hacen falta los dos: con un
     * `popUpTo` a secas el estado guardado de Home queda incoherente y luego pulsar Hoy
     * no navega (`NavigationUI.onNavDestinationSelected` devuelve false, la barra
     * mantiene Horarios resaltada y sólo se ve la animación del item).
     *
     * No se añade `restoreState` aunque la pestaña lo lleve: restauraría la cadena
     * [lista, semanal] guardada de un toque anterior y quedarían dos semanales apiladas.
     */
    private fun ensureScheduleListOnTop() {
        if (navController.currentDestination?.id == R.id.scheduleListFragment) return
        if (navController.popBackStack(R.id.scheduleListFragment, false)) return
        navController.navigate(
            R.id.scheduleListFragment,
            null,
            navOptions {
                launchSingleTop = true
                popUpTo(R.id.homeFragment) { saveState = true }
            },
        )
    }

    /**
     * Pestaña Hoy en el día del momento y con su tarjeta abierta. Se usa el
     * [navController] en vez de la pestaña: el estado interno del menú no coincide
     * con el destino actual cuando a un sub-destino se llega programáticamente.
     *
     * Si ya se está en Home hay que actuar sobre ESE fragmento: navegar lo
     * recrearía y la petición caería en la instancia que se está destruyendo.
     */
    private fun openMomentOfWidget(request: WidgetRequest.Moment) {
        if (navController.currentDestination?.id != R.id.homeFragment) {
            if (!navController.popBackStack(R.id.homeFragment, false)) {
                navController.navigate(
                    R.id.homeFragment,
                    null,
                    navOptions { popUpTo(R.id.homeFragment) { inclusive = true } },
                )
            }
            // La transacción es asíncrona: la recoge HomeFragment al reanudarse.
            pendingHomeRequest = request
            return
        }
        val home = homeFragment()
        if (home == null) {
            pendingHomeRequest = request
        } else {
            home.showMomentFromWidget(request.dayIso, request.momentId)
        }
    }

    private fun homeFragment(): HomeFragment? =
        (supportFragmentManager.findFragmentById(R.id.nav_host) as? NavHostFragment)
            ?.childFragmentManager?.primaryNavigationFragment as? HomeFragment

    /** Lo recoge [HomeFragment] al reanudarse; solo hay caso en frío. */
    fun takePendingHomeRequest(): WidgetRequest.Moment? =
        pendingHomeRequest.also { pendingHomeRequest = null }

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
