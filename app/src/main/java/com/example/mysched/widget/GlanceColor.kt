package com.example.mysched.widget

import androidx.compose.ui.graphics.Color
import androidx.glance.color.ColorProvider
import androidx.glance.unit.ColorProvider as GlanceColorProvider

/**
 * [GlanceColorProvider] a partir de un ARGB ya resuelto por [WidgetLoader].
 *
 * Hace falta este rodeo porque `androidx.glance.unit.ColorProvider(Int)` es
 * `@RestrictedApi` (lint lo marca como error) y lo público es el factory
 * day/night de [androidx.glance.color]. Como el ARGB que llega ya sale de
 * `values/colors.xml` o `values-night/colors.xml` según la configuración del
 * proceso, se repite el mismo color en las dos franjas.
 */
internal fun providerFor(argb: Int): GlanceColorProvider {
    val color = Color(argb)
    return ColorProvider(color, color)
}
