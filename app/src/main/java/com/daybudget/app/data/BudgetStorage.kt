package com.daybudget.app.data

import android.content.Context
import com.daybudget.app.model.BudgetTask
import com.daybudget.app.model.DayState
import com.daybudget.app.model.TaskType
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class BudgetStorage(context: Context) {
    private val prefs = context.getSharedPreferences("day_budget_prefs", Context.MODE_PRIVATE)

    fun todayKey(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    fun loadState(): DayState {
        val raw = prefs.getString("day_state_json", null)
            ?: return DayState(dateKey = todayKey())
        return runCatching { fromJson(raw) }.getOrElse { DayState(dateKey = todayKey()) }
    }

    fun saveState(state: DayState) {
        prefs.edit().putString("day_state_json", toJson(state)).apply()
    }

    fun toJson(state: DayState): String {
        val root = JSONObject().apply {
            put("dateKey", state.dateKey)
            put("dailyBudgetMinutes", state.dailyBudgetMinutes)
            val arr = JSONArray()
            state.tasks.forEach { t ->
                arr.put(JSONObject().apply {
                    put("id", t.id)
                    put("title", t.title)
                    put("type", t.type.name)
                    put("plannedMinutes", t.plannedMinutes)
                    if (t.actualMinutes != null) put("actualMinutes", t.actualMinutes)
                    put("isCompleted", t.isCompleted)
                })
            }
            put("tasks", arr)
        }
        return root.toString(2)
    }

    fun fromJson(jsonStr: String): DayState {
        val root = JSONObject(jsonStr)
        val dateKey = root.optString("dateKey", todayKey())
        val budget = root.optInt("dailyBudgetMinutes", 360)
        val tasksArr = root.optJSONArray("tasks") ?: JSONArray()
        val tasks = mutableListOf<BudgetTask>()

        for (i in 0 until tasksArr.length()) {
            val obj = tasksArr.getJSONObject(i)
            tasks.add(
                BudgetTask(
                    id = obj.getString("id"),
                    title = obj.getString("title"),
                    type = TaskType.valueOf(obj.getString("type")),
                    plannedMinutes = obj.optInt("plannedMinutes", 0),
                    actualMinutes = if (obj.has("actualMinutes")) obj.getInt("actualMinutes") else null,
                    isCompleted = obj.optBoolean("isCompleted", false)
                )
            )
        }
        return DayState(dateKey, budget, tasks)
    }
}
