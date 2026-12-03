package com.hydrate.reminder

import android.content.Context
import android.content.SharedPreferences
import java.util.Calendar
import java.util.Locale

/** Everything the app remembers: your details, reminder window and daily intake history. */
class Store(context: Context) {
    private val p: SharedPreferences =
        context.applicationContext.getSharedPreferences("hydration", Context.MODE_PRIVATE)

    var age: Int
        get() = p.getInt("age", 0)
        set(v) { p.edit().putInt("age", v).apply() }

    var heightCm: Float
        get() = p.getFloat("height", 0f)
        set(v) { p.edit().putFloat("height", v).apply() }

    var weightKg: Float
        get() = p.getFloat("weight", 0f)
        set(v) { p.edit().putFloat("weight", v).apply() }

    var glassMl: Int
        get() = p.getInt("glass", Hydration.DEFAULT_GLASS_ML)
        set(v) { p.edit().putInt("glass", v).apply() }

    var startMin: Int
        get() = p.getInt("start", Hydration.DEFAULT_START)
        set(v) { p.edit().putInt("start", v).apply() }

    var endMin: Int
        get() = p.getInt("end", Hydration.DEFAULT_END)
        set(v) { p.edit().putInt("end", v).apply() }

    var remindersOn: Boolean
        get() = p.getBoolean("on", true)
        set(v) { p.edit().putBoolean("on", v).apply() }

    val hasProfile: Boolean
        get() = age > 0 && heightCm > 0f && weightKg > 0f

    fun plan(): Plan? {
        if (!hasProfile) return null
        val goal = Hydration.dailyGoalMl(age, heightCm.toDouble(), weightKg.toDouble())
        return Hydration.plan(goal, glassMl, startMin, endMin)
    }

    private fun dayKey(): String {
        val c = Calendar.getInstance()
        return c.get(Calendar.YEAR).toString() + "-" + c.get(Calendar.DAY_OF_YEAR)
    }

    private fun dateKey(c: Calendar): String = String.format(
        Locale.US, "%04d-%02d-%02d",
        c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH)
    )

    private fun historyKey(date: String): String = "intake_$date"

    fun drankToday(): Int =
        if (p.getString("day", "") == dayKey()) p.getInt("drank", 0) else 0

    /** Falls back to the previous app version's glass counter when upgrading. */
    fun drankMlToday(): Int {
        if (p.getString("day", "") != dayKey()) return 0
        val saved = p.getInt(historyKey(dateKey(Calendar.getInstance())), -1)
        return if (saved >= 0) saved else drankToday() * glassMl
    }

    fun addGlasses(delta: Int): Int {
        val n = (drankToday() + delta).coerceAtLeast(0)
        val ml = (drankMlToday() + delta * glassMl).coerceAtLeast(0)
        p.edit()
            .putString("day", dayKey())
            .putInt("drank", n)
            .putInt(historyKey(dateKey(Calendar.getInstance())), ml)
            .apply()
        return n
    }

    /** Most recent days with recorded intake, newest first. */
    fun recentIntake(days: Int = 14): List<DailyIntake> {
        val result = mutableListOf<DailyIntake>()
        val c = Calendar.getInstance()
        repeat(days.coerceAtLeast(1)) { index ->
            val key = dateKey(c)
            val stored = p.getInt(historyKey(key), -1)
            val ml = when {
                stored >= 0 -> stored
                index == 0 && p.getString("day", "") == dayKey() -> drankToday() * glassMl
                else -> 0
            }
            if (ml > 0) result.add(DailyIntake(key, ml))
            c.add(Calendar.DAY_OF_YEAR, -1)
        }
        return result
    }
}

data class DailyIntake(val date: String, val ml: Int)
