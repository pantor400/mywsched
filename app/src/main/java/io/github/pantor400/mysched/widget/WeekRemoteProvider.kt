package io.github.pantor400.mysched.widget

import android.content.Context
import io.github.pantor400.mysched.data.prefs.WidgetPrefs

/**
 * Provider del widget grande: la semana completa con la hora en su columna y una
 * columna por día; cada momento se pinta con su nombre sobre el color de su
 * actividad y la cabecera de hoy queda resaltada. Al colocarlo se pregunta qué
 * horario quiere ver ([WeekWidgetConfigureActivity]); tocarlo abre la vista
 * semanal de ese horario.
 */
class WeekRemoteProvider : RemoteWidgetProvider<WeekWidgetModel>() {

    override suspend fun loadModel(context: Context, appWidgetId: Int): WeekWidgetModel =
        WidgetLoader.weekModel(context, WidgetPrefs.scheduleFor(context, appWidgetId))

    override fun views(context: Context, model: WeekWidgetModel) =
        WidgetRenderer.weekViews(context, model)

    override fun onWidgetDeleted(context: Context, appWidgetId: Int) {
        WidgetPrefs.forget(context, appWidgetId)
    }

    // El sistema reutiliza ids: sin esto, un widget nuevo heredaría el horario de
    // uno ya borrado.
    override fun onWidgetsListed(context: Context, liveIds: IntArray) {
        WidgetPrefs.prune(context, liveIds.toList())
    }

    /** Primer widget colocado: programa el refresco periódico. */
    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        WidgetUpdater.onWidgetAdded(context)
    }
}
