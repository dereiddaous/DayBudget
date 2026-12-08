package com.daybudget.app.data

import android.content.Context
import com.daybudget.app.model.AppData
import com.daybudget.app.model.AppSettings
import com.daybudget.app.model.BudgetTask
import com.daybudget.app.model.DayData
import com.daybudget.app.model.TaskType
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class BudgetStorage(context: Context) {
    private val prefs = context.getSharedPreferences("day_budget_prefs_v2", Context.MODE_PRIVATE)

    fun formatDateKey(calendar: Calendar): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(calendar.time)

    fun todayKey(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    fun offsetDateKey(daysOffset: Int): String {
        val cal = Calendar.getInstance()
        cal.add(Calendar.DAY_OF_YEAR, daysOffset)
        return formatDateKey(cal)
    }

    fun loadAppData(): AppData {
        val raw = prefs.getString("app_data_json", null)
            ?: return AppData(lastCheckedDate = todayKey())
        return runCatching { fromJson(raw) }.getOrElse { AppData(lastCheckedDate = todayKey()) }
    }

    fun saveAppData(data: AppData) {
        prefs.edit().putString("app_data_json", toJson(data)).apply()
    }

    fun toJson(data: AppData): String {
        val root = JSONObject().apply {
            put("version", 2)
            put("lastCheckedDate", data.lastCheckedDate)
            put("settings", JSONObject().apply {
                put("maxMajorTasks", data.settings.maxMajorTasks)
                put("defaultDailyBudgetMinutes", data.settings.defaultDailyBudgetMinutes)
                put("isDarkMode", data.settings.isDarkMode)
                put("darkBgHex", data.settings.darkBgHex)
                put("lightBgHex", data.settings.lightBgHex)
            })
            val daysObj = JSONObject()
            data.days.forEach { (dateKey, dayData) ->
                val tasksArr = JSONArray()
                dayData.tasks.forEach { t ->
                    tasksArr.put(JSONObject().apply {
                        put("id", t.id)
                        put("title", t.title)
                        put("type", t.type.name)
                        put("category", t.category)
                        put("useTimer", t.useTimer)
                        put("plannedMinutes", t.plannedMinutes)
                        if (t.actualMinutes != null) put("actualMinutes", t.actualMinutes)
                        put("isCompleted", t.isCompleted)
                    })
                }
                daysObj.put(dateKey, JSONObject().apply {
                    put("dateKey", dayData.dateKey)
                    put("dailyBudgetMinutes", dayData.dailyBudgetMinutes)
                    put("tasks", tasksArr)
                })
            }
            put("days", daysObj)
        }
        return root.toString(2)
    }

    fun fromJson(jsonStr: String): AppData {
        val root = JSONObject(jsonStr)

        // دعم استيراد النسخة القديمة v1 تلقائياً
        if (!root.has("days") && root.has("tasks")) {
            val dateKey = root.optString("dateKey", todayKey())
            val budget = root.optInt("dailyBudgetMinutes", 360)
            val tasks = parseTasks(root.optJSONArray("tasks") ?: JSONArray())
            return AppData(
                settings = AppSettings(defaultDailyBudgetMinutes = budget),
                lastCheckedDate = todayKey(),
                days = mapOf(dateKey to DayData(dateKey, budget, tasks))
            )
        }

        val settingsObj = root.optJSONObject("settings") ?: JSONObject()
        val settings = AppSettings(
            maxMajorTasks = settingsObj.optInt("maxMajorTasks", 3).coerceIn(1, 7),
            defaultDailyBudgetMinutes = settingsObj.optInt("defaultDailyBudgetMinutes", 360),
            isDarkMode = settingsObj.optBoolean("isDarkMode", true),
            darkBgHex = settingsObj.optLong("darkBgHex", 0xFF0F172A),
            lightBgHex = settingsObj.optLong("lightBgHex", 0xFFF4F7FB)
        )

        val lastChecked = root.optString("lastCheckedDate", todayKey())
        val daysObj = root.optJSONObject("days") ?: JSONObject()
        val daysMap = mutableMapOf<String, DayData>()
        val keys = daysObj.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            val dObj = daysObj.getJSONObject(key)
            val dBudget = dObj.optInt("dailyBudgetMinutes", settings.defaultDailyBudgetMinutes)
            val tasks = parseTasks(dObj.optJSONArray("tasks") ?: JSONArray())
            daysMap[key] = DayData(key, dBudget, tasks)
        }

        return AppData(settings = settings, lastCheckedDate = lastChecked, days = daysMap)
    }

    private fun parseTasks(arr: JSONArray): List<BudgetTask> {
        val list = mutableListOf<BudgetTask>()
        for (i in 0 until arr.length()) {
            val obj = arr.getJSONObject(i)
            val type = runCatching { TaskType.valueOf(obj.getString("type")) }.getOrDefault(TaskType.MAJOR)
            val planned = obj.optInt("plannedMinutes", 0)
            list.add(
                BudgetTask(
                    id = obj.getString("id"),
                    title = obj.getString("title"),
                    type = type,
                    category = obj.optString("category", "عام"),
                    useTimer = obj.optBoolean("useTimer", planned > 0 && type != TaskType.QUICK),
                    plannedMinutes = planned,
                    actualMinutes = if (obj.has("actualMinutes")) obj.getInt("actualMinutes") else null,
                    isCompleted = obj.optBoolean("isCompleted", false)
                )
            )
        }
        return list
    }
}
