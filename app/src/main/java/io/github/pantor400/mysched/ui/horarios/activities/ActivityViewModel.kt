package io.github.pantor400.mysched.ui.horarios.activities

import android.app.Application
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.pantor400.mysched.MySchedApp
import io.github.pantor400.mysched.data.ScheduleRepository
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
 * ViewModel de la lista de actividades de un horario.
 *
 * El `scheduleId` actual se guarda en un [MutableStateFlow] para poder
 * re-suscribir la consulta reactiva sin re-crear el ViewModel.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ActivityViewModel(private val repo: ScheduleRepository) : ViewModel() {

    private val _scheduleId = MutableStateFlow(0L)
    val currentScheduleId: StateFlow<Long> = _scheduleId

    val activities: StateFlow<List<ScheduledActivity>> = _scheduleId
        .flatMapLatest { id -> if (id == 0L) flowOf(emptyList()) else repo.activitiesFor(id) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Horario padre, para pintar título y etiquetas heredadas. */
    val parentSchedule: StateFlow<Schedule?> = _scheduleId
        .flatMapLatest { id -> if (id == 0L) flowOf(null) else repo.schedule(id) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Todos los horarios (para el dropdown del editor). */
    val allSchedules: StateFlow<List<Schedule>> = repo.schedules
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun setSchedule(id: Long) {
        if (_scheduleId.value != id) _scheduleId.value = id
    }

    suspend fun byId(id: Long): ScheduledActivity? = repo.findActivity(id)
    suspend fun findSchedule(id: Long): Schedule? = repo.findSchedule(id)

    fun create(
        scheduleId: Long,
        name: String,
        description: String?,
        tags: List<String>,
        customFields: Map<String, String>,
    ) = viewModelScope.launch {
        repo.createActivity(scheduleId, name, description?.ifBlank { null }, tags, customFields)
    }

    fun update(entity: ScheduledActivity) = viewModelScope.launch { repo.updateActivity(entity) }
    fun rename(id: Long, newName: String) = viewModelScope.launch { repo.renameActivity(id, newName) }
    fun delete(id: Long) = viewModelScope.launch { repo.deleteActivity(id) }

    companion object {
        fun factory(app: Application): ViewModelProvider.Factory = viewModelFactory {
            initializer { ActivityViewModel((app as MySchedApp).repository) }
        }
    }
}
