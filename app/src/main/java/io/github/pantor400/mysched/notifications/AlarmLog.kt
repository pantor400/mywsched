package io.github.pantor400.mysched.notifications

import android.util.Log
import io.github.pantor400.mysched.BuildConfig

/**
 * Logs de diagnóstico del pipeline de avisos (programación, disparo y
 * publicación), solo en builds de desarrollo: en release no se emite nada,
 * para no ensuciar logcat en el dispositivo del usuario.
 */
object AlarmLog {

    private const val TAG = "MySchedAlarm"

    fun d(message: String) {
        if (BuildConfig.DEBUG) Log.d(TAG, message)
    }
}