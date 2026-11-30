package com.hydrate.reminder

import android.content.Context
import android.content.SharedPreferences
import java.util.Calendar

/** Everything the app remembers: your details, the reminder window and today's glasses. */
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

    /** The saved plan, or null until age, height and weight have been saved. */
    fun plan(): Plan? {
        if (!hasProfile) return null
        val goal = Hydration.dailyGoalMl(age, heightCm.toDouble(), weightKg.toDouble())
        return Hydration.plan(goal, glassMl, startMin, endMin)
    }

    private fun dayKey(): String {
        val c = Calendar.getInstance()
        return c.get(Calendar.YEAR).toString() + "-" + c.get(Calendar.DAY_OF_YEAR)
    }

    /** Glasses logged today (starts from 0 again every day). */
    fun drankToday(): Int =
        if (p.getString("day", "") == dayKey()) p.getInt("drank", 0) else 0

    fun addGlasses(delta: Int): Int {
        val n = (drankToday() + delta).coerceAtLeast(0)
        p.edit().putString("day", dayKey()).putInt("drank", n).apply()
        return n
    }
}
