package io.github.pantor400.mysched.data

import io.github.pantor400.mysched.data.entity.Moment

/**
 * Rellena la base con datos de ejemplo la primera vez que arranca la
 * app en un build debug (o tras borrar todo). Pensado para poder
 * inspeccionar la UI sin tener que crear horarios a mano.
 *
 * No toca nada si ya existen [io.github.pantor400.mysched.data.entity.Schedule].
 */
object DemoSeed {

    private const val PLACE = "Lugar"

    suspend fun seedIfEmpty(repo: ScheduleRepository) {
        if (repo.snapshotSchedules().isNotEmpty()) return
        val now = System.currentTimeMillis()

        val uniId = repo.createSchedule(
            name = "Universidad 2026",
            description = "Horario de ejemplo: Ingeniería de Sistemas",
            tags = listOf("2026", "oficial"),
        )
        val gymId = repo.createSchedule(
            name = "Rutina Gym",
            description = "Rutina de fuerza Push/Pull/Legs",
            tags = listOf("personal"),
        )

        // ---------- Actividades del horario "Universidad" ----------
        val matematica = repo.createActivity(
            scheduleId = uniId,
            name = "Matemática Discreta",
            description = "Traer el libro de Rosen, cap. 4.",
            tags = listOf("obligatorio", "1er semestre"),
            customFields = mapOf(PLACE to "Aula 204 · Bloque B"),
        )
        val calculo = repo.createActivity(
            scheduleId = uniId,
            name = "Cálculo Multivariable",
            description = null,
            tags = listOf("obligatorio"),
            customFields = mapOf(PLACE to "Aula 105"),
        )
        val prog = repo.createActivity(
            scheduleId = uniId,
            name = "Programación",
            description = "Entrega proyecto 2 el viernes.",
            tags = listOf("obligatorio", "laboratorio"),
            customFields = mapOf(PLACE to "Lab. 3"),
        )
        val ingl = repo.createActivity(
            scheduleId = uniId,
            name = "Inglés Técnico",
            description = null,
            tags = listOf("electivo"),
            customFields = mapOf(PLACE to "Centro de Idiomas"),
        )
        val cafe = repo.createActivity(
            scheduleId = uniId,
            name = "Almuerzo con amigos",
            description = "Capitalizamos el lugar para probar render.",
            tags = listOf("social"),
            customFields = mapOf(PLACE to "CAFETERÍA Central"),
        )
        // ---------- Actividades del horario "Gym" ----------
        val gym = repo.createActivity(
            scheduleId = gymId,
            name = "Entrenamiento",
            description = null,
            tags = listOf("rutina", "fuerza"),
            customFields = mapOf(PLACE to "Gym Titanes"),
        )

        // ---------- Momentos ----------
        val ms = mutableListOf<Moment>()
        fun add(
            actId: Long, day: Int,
            sH: Int, sM: Int, eH: Int, eM: Int,
            desc: String? = null,
        ) {
            ms += Moment(
                id = 0,
                activityId = actId,
                dayOfWeek = day,
                startMin = sH * 60 + sM,
                endMin = eH * 60 + eM,
                description = desc,
                createdAt = now,
                updatedAt = now,
            )
        }
        // Lunes
        add(matematica, 1, 8, 0, 9, 30)
        add(calculo, 1, 10, 0, 11, 30)
        add(ingl, 1, 14, 0, 15, 30)
        // Martes
        add(prog, 2, 9, 0, 12, 0, "Práctica en laboratorio")
        add(cafe, 2, 12, 30, 13, 30)
        // Miércoles
        add(matematica, 3, 8, 0, 9, 30)
        add(calculo, 3, 10, 0, 11, 30)
        add(gym, 3, 18, 0, 19, 30)
        // Jueves
        add(prog, 4, 9, 0, 12, 0)
        add(ingl, 4, 14, 0, 15, 30)
        // Viernes
        add(matematica, 5, 8, 0, 9, 30)
        add(cafe, 5, 13, 0, 14, 0)
        add(gym, 5, 18, 30, 20, 0)
        // Sábado
        add(gym, 6, 10, 0, 11, 30)

        // Insertamos por el DAO directamente a través del repo. No existe
        // un `addMoments` público, así que creamos uno a uno.
        ms.forEach { repo.insertMomentsRaw(listOf(it)) }
    }
}
