package io.github.pantor400.mysched.ui.horarios

import android.app.Application
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.pantor400.mysched.MySchedApp
import io.github.pantor400.mysched.data.ScheduleRepository
import io.github.pantor400.mysched.data.entity.Schedule
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Expone la lista reactiva de horarios y las operaciones CRUD.
 * Nunca hace IO en el hilo principal: todo va por `viewModelScope`.
 */
class ScheduleViewModel(private val repo: ScheduleRepository) : ViewModel() {

    val schedules: StateFlow<List<Schedule>> = repo.schedules
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    suspend fun byId(id: Long): Schedule? = repo.findSchedule(id)

    fun create(name: String, description: String?, tags: List<String>, onCreated: (Long) -> Unit = {}) {
        viewModelScope.launch {
            val id = repo.createSchedule(name, description?.ifBlank { null }, tags)
            onCreated(id)
        }
    }

    fun update(entity: Schedule) {
        viewModelScope.launch { repo.updateSchedule(entity) }
    }

    fun rename(id: Long, newName: String) {
        viewModelScope.launch { repo.renameSchedule(id, newName) }
    }

    fun delete(id: Long) {
        viewModelScope.launch { repo.deleteSchedule(id) }
    }

    companion object {
        fun factory(app: Application): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val mysched = app as MySchedApp
                ScheduleViewModel(mysched.repository)
            }
        }
    }
}
