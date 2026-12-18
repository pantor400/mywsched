package io.github.pantor400.mysched.ui.horarios.moments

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
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * ViewModel para la lista de momentos de una actividad. Expone también
 * la actividad padre y su horario, para poder calcular etiquetas heredadas.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class MomentViewModel(private val repo: ScheduleRepository) : ViewModel() {

    private val _activityId = MutableStateFlow(0L)
    val currentActivityId: StateFlow<Long> = _activityId

    val moments: StateFlow<List<Moment>> = _activityId
        .flatMapLatest { id -> if (id == 0L) flowOf(emptyList()) else repo.momentsFor(id) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val parentActivity: StateFlow<ScheduledActivity?> = _activityId
        .flatMapLatest { id -> if (id == 0L) flowOf(null) else repo.activity(id) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val parentSchedule: StateFlow<Schedule?> = parentActivity
        .flatMapLatest { a -> if (a == null) flowOf(null) else repo.schedule(a.scheduleId) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Todas las actividades (para el dropdown del editor). */
    val allActivities: StateFlow<List<ScheduledActivity>> = repo.allActivities
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Todos los horarios (para saber el schedule del padre elegido). */
    val allSchedules: StateFlow<List<Schedule>> = repo.schedules
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun setActivity(id: Long) {
        if (_activityId.value != id) _activityId.value = id
    }

    suspend fun byId(id: Long): Moment? = repo.findMoment(id)

    fun create(
        activityId: Long,
        dayOfWeek: Int,
        startMin: Int,
        endMin: Int,
        description: String?,
        tags: List<String>,
        customFields: Map<String, String>,
    ) = viewModelScope.launch {
        repo.createMoment(
            activityId = activityId,
            dayOfWeek = dayOfWeek,
            startMin = startMin,
            endMin = endMin,
            description = description?.ifBlank { null },
            tags = tags,
            customFields = customFields,
        )
    }

    fun update(entity: Moment) = viewModelScope.launch { repo.updateMoment(entity) }
    fun delete(id: Long) = viewModelScope.launch { repo.deleteMoment(id) }

    companion object {
        fun factory(app: Application): ViewModelProvider.Factory = viewModelFactory {
            initializer { MomentViewModel((app as MySchedApp).repository) }
        }
    }
}
