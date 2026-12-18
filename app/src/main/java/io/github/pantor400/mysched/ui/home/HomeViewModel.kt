package io.github.pantor400.mysched.ui.home

import android.app.Application
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.pantor400.mysched.MySchedApp
import io.github.pantor400.mysched.data.ScheduleRepository
import io.github.pantor400.mysched.data.entity.Moment
import io.github.pantor400.mysched.data.entity.Schedule
import io.github.pantor400.mysched.data.entity.ScheduledActivity
import io.github.pantor400.mysched.data.projection.MomentWithActivity
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * ViewModel de la pestaña **Hoy**. Mantiene el día ISO seleccionado
 * (default: `Moment.todayIsoDay()`) y expone la lista de momentos del
 * día ya combinada con la actividad y el horario padre, para poder
 * calcular las etiquetas heredadas transitivas.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModel(private val repo: ScheduleRepository) : ViewModel() {

    private val _day = MutableStateFlow(Moment.todayIsoDay())
    val currentDay: StateFlow<Int> = _day

    fun setDay(iso: Int) {
        if (iso in 1..7 && _day.value != iso) _day.value = iso
    }

    fun resetToToday() = setDay(Moment.todayIsoDay())

    /**
     * Desplaza el día seleccionado [delta] posiciones (±1 al deslizar en la lista).
     * No da la vuelta a la semana: en Lunes hacia atrás y en Domingo hacia delante
     * [setDay] descarta el valor, así que el gesto se queda sin efecto en los bordes.
     */
    fun stepDay(delta: Int) = setDay(_day.value + delta)

    /** Momentos del día seleccionado, uniendo su actividad. */
    private val momentsFlow = _day
        .flatMapLatest { repo.momentsForDay(it) }

    /** Todos los horarios, para resolver el nombre y tags del ancestro. */
    private val schedulesFlow = repo.schedules

    /**
     * Filas ya combinadas: (moment, actividad, horario, etiquetas heredadas).
     * `combine` re-emite cuando cualquiera de los dos flujos cambia.
     */
    val rows: StateFlow<List<HomeRow>> =
        combine(momentsFlow, schedulesFlow) { list, schedules ->
            list.map { mwa ->
                val schedule = schedules.firstOrNull { it.id == mwa.activity.scheduleId }
                val inherited = (mwa.activity.tags + (schedule?.tags ?: emptyList())).distinct()
                HomeRow(mwa, schedule, inherited)
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Todas las actividades, para repartir la paleta de colores por orden de creación. */
    val activities: StateFlow<List<ScheduledActivity>> = repo.allActivities
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    // Helpers para la bottom sheet: lectura puntual, sin reactive flow.
    suspend fun findMoment(id: Long): Moment? = repo.findMoment(id)
    suspend fun findActivity(id: Long): ScheduledActivity? = repo.findActivity(id)
    suspend fun findSchedule(id: Long): Schedule? = repo.findSchedule(id)
    suspend fun momentsSnapshot(activityId: Long): List<Moment> = repo.momentsSnapshot(activityId)
    suspend fun allSchedules(): List<Schedule> = repo.findSchedulesSnapshot()

    /** Actividades de un horario, para repartir la paleta por orden de creación. */
    suspend fun activitiesOf(scheduleId: Long): List<ScheduledActivity> =
        repo.snapshotActivities().filter { it.scheduleId == scheduleId }

    fun deleteMoment(id: Long) = viewModelScope.launch { repo.deleteMoment(id) }
    fun deleteActivity(id: Long) = viewModelScope.launch { repo.deleteActivity(id) }
    fun deleteSchedule(id: Long) = viewModelScope.launch { repo.deleteSchedule(id) }

    companion object {
        fun factory(app: Application): ViewModelProvider.Factory = viewModelFactory {
            initializer { HomeViewModel((app as MySchedApp).repository) }
        }
    }
}

/** Fila de la lista de Home: momento + sus dos ancestros + etiqueta heredada precalculada. */
data class HomeRow(
    val item: MomentWithActivity,
    val schedule: Schedule?,
    val inheritedTags: List<String>,
)
