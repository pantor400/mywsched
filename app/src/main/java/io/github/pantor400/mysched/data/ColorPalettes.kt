package io.github.pantor400.mysched.data

import io.github.pantor400.mysched.R

/**
 * Paletas fijas para pintar las actividades de cada horario.
 *
 * Los colores son enteros ARGB de tono medio: se leen bien encima tanto del
 * tema claro como del oscuro. El color del texto sobre cada recuadro lo
 * calcula [readableTextColor], así ninguna paleta tiene que declararlo.
 *
 * Las paletas viven en código (no en la base de datos) porque son un ajuste
 * estético local: no entran en el JSON de importar/exportar.
 */
object ColorPalettes {

    data class Palette(val id: String, val nameRes: Int, val colors: List<Int>)

    val all: List<Palette> = listOf(
        Palette(
            id = "pastel", nameRes = R.string.palette_pastel,
            colors = listOf(
                0xFFEF9A9A.toInt(), 0xFFFFCC80.toInt(), 0xFFFFF59D.toInt(), 0xFFA5D6A7.toInt(),
                0xFF80CBC4.toInt(), 0xFF90CAF9.toInt(), 0xFFCE93D8.toInt(), 0xFFF48FB1.toInt(),
            ),
        ),
        Palette(
            id = "vivid", nameRes = R.string.palette_vivid,
            colors = listOf(
                0xFFE53935.toInt(), 0xFFFB8C00.toInt(), 0xFFFDD835.toInt(), 0xFF43A047.toInt(),
                0xFF00ACC1.toInt(), 0xFF1E88E5.toInt(), 0xFF8E24AA.toInt(), 0xFFD81B60.toInt(),
            ),
        ),
        Palette(
            id = "earth", nameRes = R.string.palette_earth,
            colors = listOf(
                0xFF6D4C41.toInt(), 0xFF8D6E63.toInt(), 0xFFA1887F.toInt(), 0xFF827717.toInt(),
                0xFF33691E.toInt(), 0xFFBF360C.toInt(), 0xFFF9A825.toInt(), 0xFF4E342E.toInt(),
            ),
        ),
        Palette(
            id = "cool", nameRes = R.string.palette_cool,
            colors = listOf(
                0xFF0277BD.toInt(), 0xFF00838F.toInt(), 0xFF00695C.toInt(), 0xFF283593.toInt(),
                0xFF1565C0.toInt(), 0xFF0288D1.toInt(), 0xFF0097A7.toInt(), 0xFF4527A0.toInt(),
            ),
        ),
    )

    /** Paleta por id; la primera de la lista si falta o no existe. */
    fun byId(id: String?): Palette = all.firstOrNull { it.id == id } ?: all.first()

    /** Posición dentro de la paleta al repartir actividades por orden de creación. */
    fun cycle(index: Int, paletteSize: Int): Int = index.mod(paletteSize)

    /**
     * Color de texto legible sobre [bg]: casi negro en fondos claros y blanco
     * en fondos oscuros, decidido por la luminancia (pesos Rec. 709).
     */
    fun readableTextColor(bg: Int): Int {
        val r = (bg shr 16) and 0xFF
        val g = (bg shr 8) and 0xFF
        val b = bg and 0xFF
        val luma = 0.2126 * r + 0.7152 * g + 0.0722 * b
        return if (luma > DARK_TEXT_LUMA_THRESHOLD) DARK_TEXT else LIGHT_TEXT
    }

    private const val DARK_TEXT = 0xFF1C1B1F.toInt()
    private const val LIGHT_TEXT = 0xFFFFFFFF.toInt()

    /** Umbral de luminancia (0..255) por debajo del cual el texto es blanco. */
    private const val DARK_TEXT_LUMA_THRESHOLD = 140.0
}