package io.github.pantor400.mysched.data

import androidx.room.TypeConverter
import org.json.JSONObject

/**
 * Convertidores para persistir colecciones en columnas simples.
 *
 * - `List<String>` (etiquetas) → CSV con comas escapadas.
 * - `Map<String, String>` (campos personalizados) → JSON con `org.json`,
 *   ya disponible en Android sin dependencias extra.
 */
class RoomConverters {

    @TypeConverter
    fun tagsToCsv(tags: List<String>?): String =
        (tags ?: emptyList())
            .map { it.replace("\\", "\\\\").replace(",", "\\,") }
            .joinToString(",")

    @TypeConverter
    fun csvToTags(csv: String?): List<String> {
        if (csv.isNullOrEmpty()) return emptyList()
        val out = mutableListOf<String>()
        val sb = StringBuilder()
        var escaped = false
        for (c in csv) {
            when {
                escaped -> { sb.append(c); escaped = false }
                c == '\\' -> escaped = true
                c == ',' -> { out.add(sb.toString()); sb.setLength(0) }
                else -> sb.append(c)
            }
        }
        out.add(sb.toString())
        return out.map { it.trim() }.filter { it.isNotEmpty() }
    }

    @TypeConverter
    fun fieldsToJson(fields: Map<String, String>?): String {
        val obj = JSONObject()
        fields?.forEach { (k, v) -> obj.put(k, v) }
        return obj.toString()
    }

    @TypeConverter
    fun jsonToFields(json: String?): Map<String, String> {
        if (json.isNullOrEmpty()) return emptyMap()
        return try {
            val obj = JSONObject(json)
            val map = LinkedHashMap<String, String>()
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                map[k] = obj.optString(k, "")
            }
            map
        } catch (_: Exception) {
            emptyMap()
        }
    }
}
