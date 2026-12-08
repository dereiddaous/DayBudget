package com.daybudget.app.model

import java.util.UUID

enum class TaskType {
    MAJOR,      // مهام التركيز الكبرى (بحد أقصى 3)
    QUICK,      // مهام سريعة (أقل من 5 دقائق - خارج شريط الوقت)
    EMERGENCY   // مهام طارئة عبر زر "ابدأ الآن" (بلون برتقالي مع استرداد الوقت)
}

data class BudgetTask(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val type: TaskType,
    val plannedMinutes: Int = 0,
    val actualMinutes: Int? = null,
    val isCompleted: Boolean = false
) {
    val effectiveBudgetMinutes: Int
        get() = when {
            type == TaskType.QUICK -> 0
            isCompleted && actualMinutes != null -> actualMinutes
            else -> plannedMinutes
        }
}

data class DayState(
    val dateKey: String,
    val dailyBudgetMinutes: Int = 360,
    val tasks: List<BudgetTask> = emptyList()
)

data class ActiveTimerState(
    val taskId: String = "",
    val taskTitle: String = "",
    val totalPlannedMillis: Long = 0L,
    val remainingMillis: Long = 0L,
    val elapsedMillis: Long = 0L,
    val endTimeEpochMillis: Long = 0L,
    val isRunning: Boolean = false,
    val isPaused: Boolean = false,
    val isFullScreen: Boolean = false
)
