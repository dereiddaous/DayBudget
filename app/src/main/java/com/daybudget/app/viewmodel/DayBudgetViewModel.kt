package com.daybudget.app.viewmodel

import android.app.Application
import android.content.Intent
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.daybudget.app.data.BudgetStorage
import com.daybudget.app.model.BudgetTask
import com.daybudget.app.model.DayState
import com.daybudget.app.model.TaskType
import com.daybudget.app.service.TimerController
import com.daybudget.app.service.TimerForegroundService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlin.math.ceil

class DayBudgetViewModel(application: Application) : AndroidViewModel(application) {
    private val storage = BudgetStorage(application)

    private val _dayState = MutableStateFlow(storage.loadState())
    val dayState = _dayState.asStateFlow()

    val timerState = TimerController.state

    private val _unfinishedFromYesterday = MutableStateFlow<List<BudgetTask>>(emptyList())
    val unfinishedFromYesterday = _unfinishedFromYesterday.asStateFlow()

    init {
        checkMorningReset()
        observeTimerCompletions()
    }

    private fun checkMorningReset() {
        val current = _dayState.value
        val today = storage.todayKey()
        if (current.dateKey != today) {
            val leftovers = current.tasks.filter { !it.isCompleted && it.type != TaskType.EMERGENCY }
            if (leftovers.isNotEmpty()) {
                _unfinishedFromYesterday.value = leftovers
            } else {
                updateAndSave(current.copy(dateKey = today, tasks = emptyList()))
            }
        }
    }

    fun resolveMorningReset(keepUnfinished: Boolean) {
        val today = storage.todayKey()
        val newTasks = if (keepUnfinished) _unfinishedFromYesterday.value else emptyList()
        _unfinishedFromYesterday.value = emptyList()
        updateAndSave(_dayState.value.copy(dateKey = today, tasks = newTasks))
    }

    private fun observeTimerCompletions() {
        viewModelScope.launch {
            TimerController.completionEvents.collect { event ->
                val actualMinutes = ceil(event.elapsedMillis / 60_000.0).toInt().coerceAtLeast(1)
                val updatedTasks = _dayState.value.tasks.map { task ->
                    if (task.id == event.taskId) {
                        task.copy(isCompleted = true, actualMinutes = actualMinutes)
                    } else task
                }
                updateAndSave(_dayState.value.copy(tasks = updatedTasks))
            }
        }
    }

    fun setDailyBudgetHours(hours: Int) {
        updateAndSave(_dayState.value.copy(dailyBudgetMinutes = hours.coerceIn(1, 24) * 60))
    }

    fun addMajorTask(title: String, durationMinutes: Int): Boolean {
        val activeMajorCount = _dayState.value.tasks.count { it.type == TaskType.MAJOR && !it.isCompleted }
        if (activeMajorCount >= 3 || durationMinutes <= 0) return false

        val task = BudgetTask(
            title = title.trim().ifEmpty { "مهمة تركيز" },
            type = TaskType.MAJOR,
            plannedMinutes = durationMinutes
        )
        updateAndSave(_dayState.value.copy(tasks = _dayState.value.tasks + task))
        return true
    }

    fun addQuickTask(title: String) {
        if (title.isBlank()) return
        val task = BudgetTask(title = title.trim(), type = TaskType.QUICK, plannedMinutes = 0)
        updateAndSave(_dayState.value.copy(tasks = _dayState.value.tasks + task))
    }

    fun toggleQuickTask(taskId: String) {
        val updated = _dayState.value.tasks.map {
            if (it.id == taskId) it.copy(isCompleted = !it.isCompleted) else it
        }
        updateAndSave(_dayState.value.copy(tasks = updated))
    }

    fun deleteTask(taskId: String) {
        updateAndSave(_dayState.value.copy(tasks = _dayState.value.tasks.filterNot { it.id == taskId }))
    }

    fun startEmergencyTask(title: String, durationMinutes: Int) {
        if (durationMinutes <= 0) return
        val finalTitle = title.trim().ifEmpty { "جلسة تركيز" }
        val task = BudgetTask(
            title = finalTitle,
            type = TaskType.EMERGENCY,
            plannedMinutes = durationMinutes
        )
        updateAndSave(_dayState.value.copy(tasks = _dayState.value.tasks + task))
        startTimerService(task)
    }

    fun startTimerService(task: BudgetTask) {
        val ctx = getApplication<Application>()
        val intent = Intent(ctx, TimerForegroundService::class.java).apply {
            action = TimerForegroundService.ACTION_START
            putExtra(TimerForegroundService.EXTRA_TASK_ID, task.id)
            putExtra(TimerForegroundService.EXTRA_TASK_TITLE, task.title)
            putExtra(TimerForegroundService.EXTRA_DURATION_MILLIS, task.plannedMinutes * 60_000L)
        }
        ContextCompat.startForegroundService(ctx, intent)
    }

    fun sendTimerAction(action: String) {
        val ctx = getApplication<Application>()
        ctx.startService(Intent(ctx, TimerForegroundService::class.java).apply { this.action = action })
    }

    fun setFullScreenMode(enabled: Boolean) {
        TimerController.updateState { it.copy(isFullScreen = enabled) }
    }

    fun exportBackupJson(): String = storage.toJson(_dayState.value)

    fun importBackupJson(json: String): Boolean {
        return runCatching {
            val imported = storage.fromJson(json)
            updateAndSave(imported)
            true
        }.getOrDefault(false)
    }

    private fun updateAndSave(newState: DayState) {
        _dayState.value = newState
        storage.saveState(newState)
    }
}
