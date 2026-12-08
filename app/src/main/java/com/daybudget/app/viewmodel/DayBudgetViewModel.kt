package com.daybudget.app.viewmodel

import android.app.Application
import android.content.Intent
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.daybudget.app.data.BudgetStorage
import com.daybudget.app.model.AppData
import com.daybudget.app.model.AppSettings
import com.daybudget.app.model.BudgetTask
import com.daybudget.app.model.DayData
import com.daybudget.app.model.TaskType
import com.daybudget.app.service.TimerController
import com.daybudget.app.service.TimerForegroundService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlin.math.ceil

class DayBudgetViewModel(application: Application) : AndroidViewModel(application) {
    private val storage = BudgetStorage(application)

    private val _appData = MutableStateFlow(storage.loadAppData())
    val appData = _appData.asStateFlow()

    private val _selectedDateKey = MutableStateFlow(storage.todayKey())
    val selectedDateKey = _selectedDateKey.asStateFlow()

    val timerState = TimerController.state

    private val _unfinishedFromYesterday = MutableStateFlow<List<BudgetTask>>(emptyList())
    val unfinishedFromYesterday = _unfinishedFromYesterday.asStateFlow()

    init {
        checkMorningReset()
        observeTimerCompletions()
    }

    fun todayKey(): String = storage.todayKey()
    fun tomorrowKey(): String = storage.offsetDateKey(1)

    fun selectDate(dateKey: String) {
        _selectedDateKey.value = dateKey
    }

    fun getDayData(dateKey: String): DayData {
        val data = _appData.value
        return data.days[dateKey] ?: DayData(
            dateKey = dateKey,
            dailyBudgetMinutes = data.settings.defaultDailyBudgetMinutes
        )
    }

    private fun checkMorningReset() {
        val current = _appData.value
        val today = storage.todayKey()
        if (current.lastCheckedDate != today) {
            val yesterdayKey = storage.offsetDateKey(-1)
            val yesterdayData = current.days[yesterdayKey]
            val leftovers = yesterdayData?.tasks?.filter {
                !it.isCompleted && it.type != TaskType.EMERGENCY
            }.orEmpty()

            if (leftovers.isNotEmpty()) {
                _unfinishedFromYesterday.value = leftovers
            } else {
                updateAndSave(current.copy(lastCheckedDate = today))
            }
        }
    }

    fun resolveMorningReset(keepUnfinished: Boolean) {
        val today = storage.todayKey()
        val leftovers = _unfinishedFromYesterday.value
        _unfinishedFromYesterday.value = emptyList()

        val current = _appData.value
        if (keepUnfinished && leftovers.isNotEmpty()) {
            val todayData = getDayData(today)
            val merged = todayData.tasks + leftovers.map { it.copy() }
            val updatedDays = current.days.toMutableMap()
            updatedDays[today] = todayData.copy(tasks = merged)
            updateAndSave(current.copy(lastCheckedDate = today, days = updatedDays))
        } else {
            updateAndSave(current.copy(lastCheckedDate = today))
        }
    }

    private fun observeTimerCompletions() {
        viewModelScope.launch {
            TimerController.completionEvents.collect { event ->
                val targetDate = event.dateKey.ifEmpty { _selectedDateKey.value }
                val actualMinutes = ceil(event.elapsedMillis / 60_000.0).toInt().coerceAtLeast(1)
                updateDay(targetDate) { day ->
                    day.copy(
                        tasks = day.tasks.map { task ->
                            if (task.id == event.taskId) {
                                task.copy(isCompleted = true, actualMinutes = actualMinutes)
                            } else task
                        }
                    )
                }
            }
        }
    }

    // --- الإعدادات والتخصيص ---

    fun updateSettings(transform: (AppSettings) -> AppSettings) {
        val current = _appData.value
        val updatedSettings = transform(current.settings)
        updateAndSave(current.copy(settings = updatedSettings))
    }

    fun setDailyBudgetHoursForSelectedDay(hours: Int) {
        val mins = hours.coerceIn(1, 24) * 60
        val dateKey = _selectedDateKey.value
        val current = _appData.value
        val day = getDayData(dateKey).copy(dailyBudgetMinutes = mins)
        val updatedDays = current.days.toMutableMap()
        updatedDays[dateKey] = day
        updateAndSave(
            current.copy(
                settings = current.settings.copy(defaultDailyBudgetMinutes = mins),
                days = updatedDays
            )
        )
    }

    // --- إدارة المهام ---

    fun addMajorTask(title: String, category: String, useTimer: Boolean, durationMinutes: Int): Boolean {
        val dateKey = _selectedDateKey.value
        val day = getDayData(dateKey)
        val limit = _appData.value.settings.maxMajorTasks
        val activeMajorCount = day.tasks.count { it.type == TaskType.MAJOR && !it.isCompleted }
        if (activeMajorCount >= limit) return false
        if (useTimer && durationMinutes <= 0) return false

        val task = BudgetTask(
            title = title.trim().ifEmpty { "مهمة تركيز" },
            type = TaskType.MAJOR,
            category = category.trim().ifEmpty { "عام" },
            useTimer = useTimer,
            plannedMinutes = if (useTimer) durationMinutes else 0
        )
        updateDay(dateKey) { it.copy(tasks = it.tasks + task) }
        return true
    }

    fun toggleTaskCompletion(taskId: String) {
        val dateKey = _selectedDateKey.value
        updateDay(dateKey) { day ->
            day.copy(
                tasks = day.tasks.map {
                    if (it.id == taskId) it.copy(isCompleted = !it.isCompleted) else it
                }
            )
        }
    }

    fun addQuickTask(title: String) {
        if (title.isBlank()) return
        val dateKey = _selectedDateKey.value
        val task = BudgetTask(
            title = title.trim(),
            type = TaskType.QUICK,
            useTimer = false,
            plannedMinutes = 0
        )
        updateDay(dateKey) { it.copy(tasks = it.tasks + task) }
    }

    fun clearCompletedQuickTasks() {
        val dateKey = _selectedDateKey.value
        updateDay(dateKey) { day ->
            day.copy(tasks = day.tasks.filterNot { it.type == TaskType.QUICK && it.isCompleted })
        }
    }

    fun deleteTask(taskId: String) {
        val dateKey = _selectedDateKey.value
        updateDay(dateKey) { day ->
            day.copy(tasks = day.tasks.filterNot { it.id == taskId })
        }
    }

    fun startEmergencyTask(title: String, category: String, durationMinutes: Int) {
        if (durationMinutes <= 0) return
        val dateKey = todayKey()
        _selectedDateKey.value = dateKey
        val finalTitle = title.trim().ifEmpty { "جلسة تركيز" }
        val task = BudgetTask(
            title = finalTitle,
            type = TaskType.EMERGENCY,
            category = category.trim().ifEmpty { "طارئ" },
            useTimer = true,
            plannedMinutes = durationMinutes
        )
        updateDay(dateKey) { it.copy(tasks = it.tasks + task) }
        startTimerService(task, dateKey)
    }

    fun startTimerService(task: BudgetTask, dateKey: String = _selectedDateKey.value) {
        val ctx = getApplication<Application>()
        val duration = if (task.plannedMinutes > 0) task.plannedMinutes * 60_000L else 15 * 60_000L
        val intent = Intent(ctx, TimerForegroundService::class.java).apply {
            action = TimerForegroundService.ACTION_START
            putExtra(TimerForegroundService.EXTRA_TASK_ID, task.id)
            putExtra(TimerForegroundService.EXTRA_DATE_KEY, dateKey)
            putExtra(TimerForegroundService.EXTRA_TASK_TITLE, task.title)
            putExtra(TimerForegroundService.EXTRA_DURATION_MILLIS, duration)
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

    fun exportBackupJson(): String = storage.toJson(_appData.value)

    fun importBackupJson(json: String): Boolean {
        return runCatching {
            val imported = storage.fromJson(json)
            updateAndSave(imported)
            true
        }.getOrDefault(false)
    }

    private fun updateDay(dateKey: String, transform: (DayData) -> DayData) {
        val current = _appData.value
        val existing = getDayData(dateKey)
        val updatedDays = current.days.toMutableMap()
        updatedDays[dateKey] = transform(existing)
        updateAndSave(current.copy(days = updatedDays))
    }

    private fun updateAndSave(newData: AppData) {
        _appData.value = newData
        storage.saveAppData(newData)
    }
}
