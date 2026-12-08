package com.daybudget.app.service

import com.daybudget.app.model.ActiveTimerState
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

data class TaskCompletionEvent(
    val taskId: String,
    val dateKey: String,
    val elapsedMillis: Long
)

object TimerController {
    private val _state = MutableStateFlow(ActiveTimerState())
    val state = _state.asStateFlow()

    private val _completionEvents = MutableSharedFlow<TaskCompletionEvent>(extraBufferCapacity = 5)
    val completionEvents = _completionEvents.asSharedFlow()

    fun updateState(transform: (ActiveTimerState) -> ActiveTimerState) {
        _state.value = transform(_state.value)
    }

    fun emitCompletion(taskId: String, dateKey: String, elapsedMillis: Long) {
        _completionEvents.tryEmit(TaskCompletionEvent(taskId, dateKey, elapsedMillis))
    }

    fun reset() {
        _state.value = ActiveTimerState()
    }
}
