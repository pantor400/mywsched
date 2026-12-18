package io.github.pantor400.mysched.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.os.Bundle
import android.util.Log
import android.widget.RemoteViews
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Base de los widgets clásicos: lee el modelo, lo pasa por [WidgetRenderer] y
 * entrega el [RemoteViews] al sistema.
 *
 * Se usa esto en lugar de Glance porque los `RemoteViews` que genera Glance
 * pueden contener acciones imposibles de inflar en el proceso del launcher (un
 * `View` fuera de la lista blanca, o un color ARGB pasado donde va un id de
 * recurso) y entonces el launcher —HyperOS en el teléfono de pruebas— muestra
 * su tarjeta de «No se pudo cargar el widget» sin más detalle. Aquí cada vista
 * la controla el layout de `res/layout/widget_*.xml`.
 *
 * [M] es el modelo de [WidgetLoader], que ya trae el texto resuelto y los
 * colores ARGB: el launcher no tiene nuestro tema, así que nada puede depender
 * de `?attr/`.
 */
abstract class RemoteWidgetProvider<M> : AppWidgetProvider() {

    /**
     * Lee Room y preferencias; puede correr en el hilo del receiver.
     *
     * Recibe el [appWidgetId] porque cada instancia puede estar configurada de
     * una manera (el semanal pinta un horario distinto por widget).
     */
    protected abstract suspend fun loadModel(context: Context, appWidgetId: Int): M

    /** Construye el contenido para [model]. */
    protected abstract fun views(context: Context, model: M): RemoteViews

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        refreshAsync(context, manager, ids)
    }

    /** Agrandar o achicar cambia el espacio disponible: se repinta. */
    override fun onAppWidgetOptionsChanged(
        context: Context,
        manager: AppWidgetManager,
        id: Int,
        newOptions: Bundle,
    ) {
        refreshAsync(context, manager, intArrayOf(id))
    }

    override fun onDeleted(context: Context, ids: IntArray) {
        super.onDeleted(context, ids)
        ids.forEach { onWidgetDeleted(context, it) }
    }

    /** El semanal borra aquí el horario elegido; a los demás no les aplica. */
    protected open fun onWidgetDeleted(context: Context, appWidgetId: Int) = Unit

    /** Aviso con los ids vivos antes de pintar, para limpiar configuración vieja. */
    protected open fun onWidgetsListed(context: Context, liveIds: IntArray) = Unit

    /** Repinta todas las instancias colocadas; lo llama [WidgetUpdater]. */
    suspend fun pushAll(context: Context) {
        val manager = AppWidgetManager.getInstance(context)
        val ids = manager.getAppWidgetIds(ComponentName(context, javaClass))
        onWidgetsListed(context, ids)
        paint(context, manager, ids)
    }

    /**
     * [loadModel] toca la base de datos y a un receiver solo se le dan unos
     * segundos: `goAsync()` + coroutine evita que maten el proceso a mitad.
     */
    private fun refreshAsync(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val app = context.applicationContext
        val pending = goAsync()
        scope.launch {
            try {
                paint(app, manager, ids)
            } finally {
                pending.finish()
            }
        }
    }

    /**
     * Se pinta id a id, no de golpe contra el `ComponentName`: cada instancia
     * tiene su propio modelo, y si una lectura falla se deja su contenido
     * anterior (mejor viejo que vacío) sin arrastrar a las demás.
     */
    private suspend fun paint(context: Context, manager: AppWidgetManager, ids: IntArray) {
        for (id in ids) {
            val model = runCatching { loadModel(context, id) }
                .onFailure { Log.w(TAG, "no se pudo calcular el contenido del widget", it) }
                .getOrNull() ?: continue
            manager.updateAppWidget(id, views(context, model))
        }
    }

    companion object {
        private const val TAG = "MySchedWidget"
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    }
}
