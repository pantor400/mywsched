package io.github.pantor400.mysched.util

import io.github.pantor400.mysched.R
import io.github.pantor400.mysched.data.prefs.AppPrefs

/** Formatea minutos desde medianoche según [AppPrefs.use24h] (24 h o 12 h AM/PM). */
fun minToHHMM(min: Int): String {
    val h = (min / 60).coerceIn(0, 23)
    val m = (min % 60).coerceIn(0, 59)
    return if (AppPrefs.use24h) {
        "%02d:%02d".format(h, m)
    } else {
        val hh = when {
            h == 0 -> 12
            h > 12 -> h - 12
            else -> h
        }
        val suffix = if (h < 12) "AM" else "PM"
        "%d:%02d %s".format(hh, m, suffix)
    }
}

/** Rango de horas para la tarjeta de un momento. */
fun rangeLabel(startMin: Int, endMin: Int): String =
    "${minToHHMM(startMin)} – ${minToHHMM(endMin)}"

/** Recurso de string para el nombre largo de un día ISO (1=Lun..7=Dom). */
fun dayLabelRes(iso: Int): Int = when (iso) {
    1 -> R.string.day_1
    2 -> R.string.day_2
    3 -> R.string.day_3
    4 -> R.string.day_4
    5 -> R.string.day_5
    6 -> R.string.day_6
    7 -> R.string.day_7
    else -> R.string.day_1
}

/** Recurso de string para el nombre abreviado (tres letras) de un día ISO. */
fun dayAbbrRes(iso: Int): Int = when (iso) {
    1 -> R.string.day_abbr_1
    2 -> R.string.day_abbr_2
    3 -> R.string.day_abbr_3
    4 -> R.string.day_abbr_4
    5 -> R.string.day_abbr_5
    6 -> R.string.day_abbr_6
    7 -> R.string.day_abbr_7
    else -> R.string.day_abbr_1
}

/** Recurso de string para el nombre corto (una letra) de un día ISO. */
fun dayShortRes(iso: Int): Int = when (iso) {
    1 -> R.string.day_short_1
    2 -> R.string.day_short_2
    3 -> R.string.day_short_3
    4 -> R.string.day_short_4
    5 -> R.string.day_short_5
    6 -> R.string.day_short_6
    7 -> R.string.day_short_7
    else -> R.string.day_short_1
}
