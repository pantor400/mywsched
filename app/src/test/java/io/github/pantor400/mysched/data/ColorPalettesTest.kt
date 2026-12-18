package io.github.pantor400.mysched.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Tests de [ColorPalettes]: reparto por orden de creación, resolución de
 * paletas y contraste del texto sobre cada color.
 */
class ColorPalettesTest {

    // ---------- byId ----------

    @Test
    fun byId_returnsThePaletteWithThatId() {
        assertEquals("vivid", ColorPalettes.byId("vivid").id)
        assertEquals("cool", ColorPalettes.byId("cool").id)
    }

    @Test
    fun byId_fallsBackToTheFirstPaletteWhenMissingOrUnknown() {
        assertEquals(ColorPalettes.all.first().id, ColorPalettes.byId(null).id)
        assertEquals(ColorPalettes.all.first().id, ColorPalettes.byId("no-existe").id)
    }

    @Test
    fun everyPaletteHasAUniqueNonEmptyIdAndColors() {
        val ids = ColorPalettes.all.map { it.id }
        assertEquals(ids.size, ids.distinct().size)
        for (palette in ColorPalettes.all) {
            assertEquals("paleta ${palette.id} sin colores", 8, palette.colors.size)
        }
    }

    // ---------- cycle ----------

    @Test
    fun cycle_wrapsAroundThePaletteSize() {
        assertEquals(0, ColorPalettes.cycle(0, 8))
        assertEquals(7, ColorPalettes.cycle(7, 8))
        assertEquals(0, ColorPalettes.cycle(8, 8))
        assertEquals(1, ColorPalettes.cycle(9, 8))
    }

    @Test
    fun cycle_isAlwaysInsideThePalette() {
        // Kotlin `mod` da resultado no negativo incluso con índices negativos.
        for (index in listOf(-3, -1, 0, 31)) {
            val position = ColorPalettes.cycle(index, 8)
            assertTrue("posición $position fuera de la paleta", position in 0 until 8)
        }
    }

    // ---------- readableTextColor ----------

    @Test
    fun readableTextColor_isDarkOnLightBackgrounds() {
        assertEquals(0xFF1C1B1F.toInt(), ColorPalettes.readableTextColor(0xFFFFF59D.toInt()))
    }

    @Test
    fun readableTextColor_isWhiteOnDarkBackgrounds() {
        assertEquals(0xFFFFFFFF.toInt(), ColorPalettes.readableTextColor(0xFF0277BD.toInt()))
    }

    @Test
    fun readableTextColor_choosesAContrastingColorForEveryPaletteColor() {
        for (palette in ColorPalettes.all) {
            for (color in palette.colors) {
                val text = ColorPalettes.readableTextColor(color)
                // Claro → texto oscuro, oscuro → blanco; nunca el mismo color.
                assertEquals(false, text == color)
                val r = (color shr 16) and 0xFF
                val g = (color shr 8) and 0xFF
                val b = color and 0xFF
                val luma = 0.2126 * r + 0.7152 * g + 0.0722 * b
                if (luma > 140.0) {
                    assertEquals("fondo claro de ${palette.id}", 0xFF1C1B1F.toInt(), text)
                } else {
                    assertEquals("fondo oscuro de ${palette.id}", 0xFFFFFFFF.toInt(), text)
                }
            }
        }
    }
}