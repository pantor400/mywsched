package com.example.mysched.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import androidx.glance.appwidget.updateAll
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit

/**
 * Mantiene los widgets al día.
 *
 * - [refreshAll]: lo llama [com.example.mysched.MySchedApp] cuando cambian los
 *   momentos o los colores, para que el cambio se vea al instante.
 * - [ensurePeriodic]: refresco periódico de 15 min (lo mínimo que permite
 *   WorkManager), para que «la que toca» avance aunque nadie edite nada. Solo
 *   se programa si hay algún widget colocado.
 *
 * El launcher también llama a `onUpdate` de los receivers al refrescar la
 * pantalla de inicio, y [onWidgetAdded] asegura el worker en el momento en que
 * se coloca el primer widget.
 *
 * [updateAllNow] es la versión suspend, para poder repintar desde un
 * BroadcastReceiver dentro de un `goAsync()` sin que maten el proceso a mitad.
 */
object WidgetUpdater {

    private const val PERIODIC_WORK = "mysched_widget_refresh"
    private const val PERIOD_MINUTES = 15L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val receivers = listOf(
        NextMomentsWidgetReceiver::class.java,
        WeekWidgetReceiver::class.java,
    )

    fun refreshAll(context: Context) {
        val app = context.applicationContext
        scope.launch { updateAllNow(app) }
    }

    suspend fun updateAllNow(context: Context) {
        val app = context.applicationContext
        runCatching { NextMomentsWidget().updateAll(app) }
        runCatching { WeekWidget().updateAll(app) }
    }

    /** Refresco periódico solo si realmente hay widgets colocados. */
    fun ensurePeriodic(context: Context) {
        val app = context.applicationContext
        scope.launch {
            if (hasAnyWidget(app)) enqueuePeriodic(app)
        }
    }

    /** Llamado desde `onEnabled` de los receivers: ahí puede que aún no haya ids. */
    fun onWidgetAdded(context: Context) = enqueuePeriodic(context.applicationContext)

    private fun hasAnyWidget(context: Context): Boolean {
        val manager = AppWidgetManager.getInstance(context)
        return receivers.any { component ->
            manager.getAppWidgetIds(ComponentName(context, component)).isNotEmpty()
        }
    }

    private fun enqueuePeriodic(context: Context) {
        val request = PeriodicWorkRequestBuilder<WidgetRefreshWorker>(
            PERIOD_MINUTES,
            TimeUnit.MINUTES,
        ).build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            PERIODIC_WORK,
            ExistingPeriodicWorkPolicy.UPDATE,
            request,
        )
    }
}

/** Refresco programado: releer la base de datos y repintar ambos widgets. */
class WidgetRefreshWorker(context: Context, params: WorkerParameters) :
    CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        WidgetUpdater.updateAllNow(applicationContext)
        return Result.success()
    }
}
