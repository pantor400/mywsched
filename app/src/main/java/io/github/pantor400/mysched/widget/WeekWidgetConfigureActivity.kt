package io.github.pantor400.mysched.widget

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import android.widget.RemoteViews
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import io.github.pantor400.mysched.R
import io.github.pantor400.mysched.data.prefs.WidgetPrefs
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.launch

/**
 * Elección de horario al colocar el widget semanal.
 *
 * El launcher la abre como actividad normal con
 * [AppWidgetManager.EXTRA_APPWIDGET_ID] antes de añadir el widget a la pantalla.
 * Hay que devolver `RESULT_OK` con ese id en el Intent de resultado: si se
 * cancela, el sistema no coloca nada.
 *
 * Con un solo horario no se pregunta: se guarda y se pinta. El widget ya
 * colocado recuerda su elección en [WidgetPrefs] por `appWidgetId`, así que dos
 * instancias pueden enseñar semanas distintas.
 */
class WeekWidgetConfigureActivity : AppCompatActivity() {

    private var appWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Sin resultado hasta que se confirme: el launcher descarta el widget si
        // se sale por atrás, y así no queda una instancia sin pintar.
        appWidgetId = intent?.extras?.getInt(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID,
        ) ?: AppWidgetManager.INVALID_APPWIDGET_ID
        setResult(RESULT_CANCELED, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId))
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }

        lifecycleScope.launch {
            val choices = WidgetLoader.scheduleChoices(this@WeekWidgetConfigureActivity)
            if (choices.size <= 1) {
                saveAndPaint(choices.firstOrNull()?.first ?: 0L)
            } else {
                showPicker(choices)
            }
        }
    }

    private fun showPicker(choices: List<Pair<Long, String>>) {
        val labels = (listOf(getString(R.string.widget_config_all)) + choices.map { it.second })
            .toTypedArray()
        var picked = 0
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.widget_config_title)
            .setSingleChoiceItems(labels, 0) { _, which -> picked = which }
            .setNegativeButton(R.string.action_cancel, null)
            .setPositiveButton(R.string.action_accept) { _, _ ->
                saveAndPaint(if (picked == 0) 0L else choices[picked - 1].first)
            }
            .show()
    }

    /** Guarda la elección, pinta esa instancia y da el visto bueno al launcher. */
    private fun saveAndPaint(scheduleId: Long) {
        WidgetPrefs.setSchedule(this, appWidgetId, scheduleId)
        lifecycleScope.launch {
            val model = WidgetLoader.weekModel(this@WeekWidgetConfigureActivity, scheduleId)
            val views: RemoteViews = WidgetRenderer.weekViews(this@WeekWidgetConfigureActivity, model)
            AppWidgetManager.getInstance(this@WeekWidgetConfigureActivity)
                .updateAppWidget(appWidgetId, views)
            setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId))
            finish()
        }
    }
}
