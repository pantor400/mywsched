package io.github.pantor400.mysched.ui.horarios.weekly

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
import io.github.pantor400.mysched.data.projection.MomentWithActivity
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn

/**
 * ViewModel de la vista semanal de un horario: expone el horario padre y
 * todos sus momentos con la actividad ya unida.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class WeeklyScheduleViewModel(private val repo: ScheduleRepository) : ViewModel() {

    private val _scheduleId = MutableStateFlow(0L)

    val schedule: StateFlow<Schedule?> = _scheduleId
        .flatMapLatest { id -> if (id == 0L) flowOf(null) else repo.schedule(id) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val moments: StateFlow<List<MomentWithActivity>> = _scheduleId
        .flatMapLatest { id -> if (id == 0L) flowOf(emptyList()) else repo.momentsForSchedule(id) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /**
     * Actividades del horario: hacen falta para repartir los colores de la
     * paleta por orden de creación, incluso las que no tienen momentos.
     */
    val activities: StateFlow<List<ScheduledActivity>> = _scheduleId
        .flatMapLatest { id -> if (id == 0L) flowOf(emptyList()) else repo.activitiesFor(id) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun setSchedule(id: Long) {
        if (_scheduleId.value != id) _scheduleId.value = id
    }

    companion object {
        fun factory(app: Application): ViewModelProvider.Factory = viewModelFactory {
            initializer { WeeklyScheduleViewModel((app as MySchedApp).repository) }
        }
    }
}
