package io.github.pantor400.mysched.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Round-trip de los TypeConverters usados por Room.
 * Corre en JVM puro (testDebugUnitTest) porque añadimos la
 * implementación de referencia de `org.json` como test dep.
 */
class RoomConvertersTest {

    private val c = RoomConverters()

    @Test
    fun tags_roundTrip_simple() {
        val tags = listOf("mate", "1er semestre", "optativa")
        val csv = c.tagsToCsv(tags)
        assertEquals(tags, c.csvToTags(csv))
    }

    @Test
    fun tags_roundTrip_withComma() {
        val tags = listOf("con,coma", "normal")
        val csv = c.tagsToCsv(tags)
        // La coma interna debe haberse escapado: la lista reconstruida mantiene 2 elementos.
        assertEquals(2, c.csvToTags(csv).size)
        assertEquals(tags, c.csvToTags(csv))
    }

    @Test
    fun tags_nullAndEmpty() {
        assertTrue(c.csvToTags(null).isEmpty())
        assertTrue(c.csvToTags("").isEmpty())
        assertEquals("", c.tagsToCsv(null))
        assertEquals("", c.tagsToCsv(emptyList()))
    }

    @Test
    fun fields_roundTrip_simple() {
        val map = linkedMapOf("lugar" to "Aula 3", "precio" to "15")
        val json = c.fieldsToJson(map)
        assertEquals(map, c.jsonToFields(json))
    }

    @Test
    fun fields_roundTrip_withSpecialChars() {
        val map = linkedMapOf("clave" to "con:valor,y coma", "otra" to "línea\nsalto")
        val json = c.fieldsToJson(map)
        assertEquals(map, c.jsonToFields(json))
    }

    @Test
    fun fields_nullAndEmpty() {
        assertTrue(c.jsonToFields(null).isEmpty())
        assertTrue(c.jsonToFields("").isEmpty())
        assertEquals("{}", c.fieldsToJson(null))
        assertEquals("{}", c.fieldsToJson(emptyMap()))
    }
}
