package io.github.pantor400.mysched.util

import io.github.pantor400.mysched.data.ScheduleRepository
import io.github.pantor400.mysched.data.entity.Moment
import io.github.pantor400.mysched.data.entity.Schedule
import io.github.pantor400.mysched.data.entity.ScheduledActivity
import org.json.JSONArray
import org.json.JSONObject

/**
 * Serializa / deserializa la base de datos a JSON usando `org.json`.
 *
 * Formato:
 * ```
 * {
 *   "version": 1,
 *   "exportedAt": <millis>,
 *   "schedules":  [ { id, name, description, tags[], createdAt, updatedAt } ],
 *   "activities": [ { id, scheduleId, name, description, tags[], customFields{}, createdAt, updatedAt } ],
 *   "moments":    [ { id, activityId, dayOfWeek, startMin, endMin, description, tags[], customFields{}, createdAt, updatedAt } ]
 * }
 * ```
 *
 * Hay dos modos de lectura, y un archivo puede contener uno o varios
 * horarios (compartir un horario genera exactamente el mismo formato, sólo
 * que con una entrada en `schedules`):
 *
 * - [importReplace]: reemplaza las tablas enteras conservando los IDs del
 *   archivo. Es la ruta de restauración de una copia de seguridad.
 * - [importMerge]: añade el contenido creando IDs nuevos. No borra nada y
 *   no puede pisar filas locales; es la ruta de "compartir un horario".
 *
 * Cualquier JSON de otra versión, con claves huérfanas o con relaciones
 * rotas se rechaza antes de tocar la BD.
 */
object BackupManager {

    const val VERSION: Int = 1

    data class Payload(
        val schedules: List<Schedule>,
        val activities: List<ScheduledActivity>,
        val moments: List<Moment>,
    )

    // ---------- API de Repository ----------

    suspend fun export(repo: ScheduleRepository): String = serialize(
        repo.snapshotSchedules(), repo.snapshotActivities(), repo.snapshotMoments(),
    )

    /**
     * JSON de **un solo horario** con sus actividades y momentos, listo para
     * compartir. Devuelve null si el horario ya no existe. El archivo resultante
     * es un backup válido: se puede volver a abrir con cualquiera de los dos
     * modos de importación.
     */
    suspend fun exportSchedule(repo: ScheduleRepository, scheduleId: Long): String? {
        val schedule = repo.findSchedule(scheduleId) ?: return null
        val activities = repo.snapshotActivities().filter { it.scheduleId == scheduleId }
        val activityIds = activities.mapTo(HashSet()) { it.id }
        val moments = repo.snapshotMoments().filter { it.activityId in activityIds }
        return serialize(listOf(schedule), activities, moments)
    }

    /** Restauración completa: borra lo actual y escribe el archivo tal cual. */
    suspend fun importReplace(repo: ScheduleRepository, json: String) {
        val payload = deserialize(json)
        repo.wipeAll()
        if (payload.schedules.isNotEmpty()) repo.insertSchedulesRaw(payload.schedules)
        if (payload.activities.isNotEmpty()) repo.insertActivitiesRaw(payload.activities)
        if (payload.moments.isNotEmpty()) repo.insertMomentsRaw(payload.moments)
    }

    /**
     * Añade el contenido del archivo sin borrar nada (ver
     * [ScheduleRepository.mergeBackup]). Importar dos veces el mismo horario
     * crea dos copias independientes; es intencionado, así nadie pierde datos
     * por un doble clic.
     */
    suspend fun importMerge(repo: ScheduleRepository, json: String): ScheduleRepository.MergeCounts {
        val payload = deserialize(json)
        return repo.mergeBackup(payload.schedules, payload.activities, payload.moments)
    }

    // ---------- Núcleo puro (testable en JVM) ----------

    fun serialize(
        schedules: List<Schedule>,
        activities: List<ScheduledActivity>,
        moments: List<Moment>,
        exportedAt: Long = System.currentTimeMillis(),
    ): String {
        val root = JSONObject()
        root.put("version", VERSION)
        root.put("exportedAt", exportedAt)
        root.put("schedules", JSONArray().apply { schedules.forEach { put(scheduleToJson(it)) } })
        root.put("activities", JSONArray().apply { activities.forEach { put(activityToJson(it)) } })
        root.put("moments", JSONArray().apply { moments.forEach { put(momentToJson(it)) } })
        return root.toString(2)
    }

    /** Lanza [IllegalArgumentException] si la versión no coincide o hay claves huérfanas. */
    fun deserialize(json: String): Payload {
        val root = try {
            JSONObject(json)
        } catch (e: Exception) {
            throw IllegalArgumentException("JSON inválido: ${e.message}", e)
        }
        val version = root.optInt("version", -1)
        require(version == VERSION) { "Versión incompatible: $version (esperada $VERSION)" }
        val schedList = parseSchedules(root.optJSONArray("schedules"))
        val actList = parseActivities(root.optJSONArray("activities"))
        val momList = parseMoments(root.optJSONArray("moments"))

        val scheduleIds = schedList.mapTo(HashSet<Long>()) { it.id }
        val activityIds = actList.mapTo(HashSet<Long>()) { it.id }
        actList.forEach { a ->
            require(a.scheduleId in scheduleIds) {
                "Actividad ${a.id} huérfana (scheduleId ${a.scheduleId})"
            }
        }
        momList.forEach { m ->
            require(m.activityId in activityIds) {
                "Momento ${m.id} huérfano (activityId ${m.activityId})"
            }
        }
        return Payload(schedList, actList, momList)
    }

    // ---------- to JSON ----------

    private fun scheduleToJson(s: Schedule) = JSONObject().apply {
        put("id", s.id)
        put("name", s.name)
        put("description", s.description ?: JSONObject.NULL)
        put("tags", JSONArray(s.tags))
        put("createdAt", s.createdAt)
        put("updatedAt", s.updatedAt)
    }

    private fun activityToJson(a: ScheduledActivity) = JSONObject().apply {
        put("id", a.id)
        put("scheduleId", a.scheduleId)
        put("name", a.name)
        put("description", a.description ?: JSONObject.NULL)
        put("tags", JSONArray(a.tags))
        put("customFields", JSONObject(a.customFields))
        put("createdAt", a.createdAt)
        put("updatedAt", a.updatedAt)
    }

    private fun momentToJson(m: Moment) = JSONObject().apply {
        put("id", m.id)
        put("activityId", m.activityId)
        put("dayOfWeek", m.dayOfWeek)
        put("startMin", m.startMin)
        put("endMin", m.endMin)
        put("description", m.description ?: JSONObject.NULL)
        put("tags", JSONArray(m.tags))
        put("customFields", JSONObject(m.customFields))
        put("createdAt", m.createdAt)
        put("updatedAt", m.updatedAt)
    }

    // ---------- from JSON ----------

    private fun parseSchedules(arr: JSONArray?): List<Schedule> {
        if (arr == null) return emptyList()
        return (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            Schedule(
                id = o.getLong("id"),
                name = o.getString("name"),
                description = o.optStringOrNull("description"),
                tags = o.optStringList("tags"),
                createdAt = o.optLong("createdAt"),
                updatedAt = o.optLong("updatedAt"),
            )
        }
    }

    private fun parseActivities(arr: JSONArray?): List<ScheduledActivity> {
        if (arr == null) return emptyList()
        return (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            ScheduledActivity(
                id = o.getLong("id"),
                scheduleId = o.getLong("scheduleId"),
                name = o.getString("name"),
                description = o.optStringOrNull("description"),
                tags = o.optStringList("tags"),
                customFields = o.optStringMap("customFields"),
                createdAt = o.optLong("createdAt"),
                updatedAt = o.optLong("updatedAt"),
            )
        }
    }

    private fun parseMoments(arr: JSONArray?): List<Moment> {
        if (arr == null) return emptyList()
        return (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            Moment(
                id = o.getLong("id"),
                activityId = o.getLong("activityId"),
                dayOfWeek = o.getInt("dayOfWeek"),
                startMin = o.getInt("startMin"),
                endMin = o.getInt("endMin"),
                description = o.optStringOrNull("description"),
                tags = o.optStringList("tags"),
                customFields = o.optStringMap("customFields"),
                createdAt = o.optLong("createdAt"),
                updatedAt = o.optLong("updatedAt"),
            )
        }
    }

    private fun JSONObject.optStringOrNull(key: String): String? =
        if (isNull(key)) null else optString(key, "").takeIf { it.isNotEmpty() }

    private fun JSONObject.optStringList(key: String): List<String> {
        val arr = optJSONArray(key) ?: return emptyList()
        return (0 until arr.length()).map { arr.getString(it) }
    }

    private fun JSONObject.optStringMap(key: String): Map<String, String> {
        val obj = optJSONObject(key) ?: return emptyMap()
        val out = LinkedHashMap<String, String>()
        val it = obj.keys()
        while (it.hasNext()) {
            val k = it.next()
            out[k] = obj.optString(k, "")
        }
        return out
    }
}
