package com.daybudget.app.model

import java.util.UUID

enum class TaskType {
    MAJOR,      // مهام التركيز الكبرى (عددها قابل للتعديل من 1 إلى 7)
    QUICK,      // مهام قصيرة جداً بدون وقت (قائمة شطب وعلامة X)
    EMERGENCY   // مهام طارئة عبر زر "ابدأ الآن"
}

data class CategoryPreset(
    val id: String,
    val label: String,
    val defaultUseTimer: Boolean,
    val colorHex: Long
)

object DefaultCategories {
    val all = listOf(
        CategoryPreset("general", "عام", false, 0xFF38BDF8),
        CategoryPreset("sport", "رياضة", true, 0xFF10B981),
        CategoryPreset("study", "مراجعة", true, 0xFF8B5CF6),
        CategoryPreset("work", "عمل", false, 0xFFF59E0B)
    )

    fun colorFor(categoryLabel: String): Long {
        return all.firstOrNull { it.label == categoryLabel }?.colorHex ?: 0xFF06B6D4
    }
}

data class BgColorOption(
    val name: String,
    val hex: Long,
    val isDark: Boolean
)

object BackgroundPalettes {
    val darkOptions = listOf(
        BgColorOption("أوبسيديان", 0xFF0D1117, true),
        BgColorOption("كحلي ليلي", 0xFF0F172A, true),
        BgColorOption("أخضر غابي", 0xFF0B1C19, true),
        BgColorOption("فحمي دافئ", 0xFF181615, true),
        BgColorOption("بنفسجي داكن", 0xFF171024, true),
        BgColorOption("أسود نقي", 0xFF000000, true)
    )

    val lightOptions = listOf(
        BgColorOption("سحابي ناعم", 0xFFF4F7FB, false),
        BgColorOption("كريمي دافئ", 0xFFFAF6F0, false),
        BgColorOption("نعناعي هادئ", 0xFFF0FAF4, false),
        BgColorOption("لافندر فاتح", 0xFFF5F3FF, false),
        BgColorOption("سماوي باهت", 0xFFF0F9FF, false),
        BgColorOption("أبيض نقي", 0xFFFFFFFF, false)
    )
}

data class BudgetTask(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val type: TaskType,
    val category: String = "عام",
    val useTimer: Boolean = false,
    val plannedMinutes: Int = 0,
    val actualMinutes: Int? = null,
    val isCompleted: Boolean = false
) {
    /** المدة المحتسبة فعلياً داخل شريط الميزانية */
    val effectiveBudgetMinutes: Int
        get() = when {
            type == TaskType.QUICK || !useTimer -> 0
            isCompleted && actualMinutes != null -> actualMinutes
            else -> plannedMinutes
        }
}

data class DayData(
    val dateKey: String,
    val dailyBudgetMinutes: Int = 360,
    val tasks: List<BudgetTask> = emptyList()
)

data class AppSettings(
    val maxMajorTasks: Int = 3,
    val defaultDailyBudgetMinutes: Int = 360,
    val isDarkMode: Boolean = true,
    val darkBgHex: Long = 0xFF0F172A,
    val lightBgHex: Long = 0xFFF4F7FB
) {
    val activeBgHex: Long
        get() = if (isDarkMode) darkBgHex else lightBgHex
}

data class AppData(
    val settings: AppSettings = AppSettings(),
    val lastCheckedDate: String = "",
    val days: Map<String, DayData> = emptyMap()
)

data class ActiveTimerState(
    val taskId: String = "",
    val dateKey: String = "",
    val taskTitle: String = "",
    val totalPlannedMillis: Long = 0L,
    val remainingMillis: Long = 0L,
    val elapsedMillis: Long = 0L,
    val endTimeEpochMillis: Long = 0L,
    val isRunning: Boolean = false,
    val isPaused: Boolean = false,
    val isFullScreen: Boolean = false
)
