package io.github.pantor400.mysched.widget

import android.content.Context

/**
 * Provider del widget pequeño (anterior · próxima · siguiente), resaltando la
 * del medio. Tocar un recuadro lleva a ese día con su tarjeta abierta.
 */
class NextMomentsRemoteProvider : RemoteWidgetProvider<NextWidgetModel>() {

    // Sin configuración por instancia: muestra la siguiente ocurrencia de
    // cualquier horario; filtrar por uno dejaría el widget vacío a medias.
    override suspend fun loadModel(context: Context, appWidgetId: Int): NextWidgetModel =
        WidgetLoader.nextModel(context)

    override fun views(context: Context, model: NextWidgetModel) =
        WidgetRenderer.nextViews(context, model)

    /** Primer widget colocado: sin esto, el refresco de 15 min no existiría. */
    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        WidgetUpdater.onWidgetAdded(context)
    }
}
