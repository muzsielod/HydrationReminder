package com.hydrate.reminder

import android.content.Context
import android.text.format.DateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** One day's plan: the goal, the glass size, how many glasses, and when to remind. */
data class Plan(
    val goalMl: Int,
    val glassMl: Int,
    val glasses: Int,
    val times: List<Int> // minutes after midnight
)

object Hydration {

    const val DEFAULT_GLASS_ML = 300
    const val DEFAULT_START = 9 * 60 // 9:00 AM
    const val DEFAULT_END = 21 * 60  // 9:00 PM

    /**
     * Daily amount of drinks in ml, estimated from age, height and weight.
     * Height and weight give the body surface area (Mosteller). About 1200 ml of drinks
     * per m2 matches common guidance (roughly 1.9-2.5 L for most adults, food moisture excluded).
     * Age nudges the result: children and young adults a little more, older adults a little less.
     */
    fun dailyGoalMl(age: Int, heightCm: Double, weightKg: Double): Int {
        val bsa = sqrt(heightCm * weightKg / 3600.0)
        val ageFactor = when {
            age < 14 -> 1.10
            age < 30 -> 1.05
            age < 65 -> 1.00
            else -> 0.95
        }
        val ml = bsa * 1200.0 * ageFactor
        val rounded = (ml / 50.0).roundToInt() * 50
        return rounded.coerceIn(1000, 4000)
    }

    /** Splits the goal into glasses and spreads the reminders evenly from start to end. */
    fun plan(goalMl: Int, glassMl: Int, startMin: Int, endMin: Int): Plan {
        val glasses = ceil(goalMl.toDouble() / glassMl).toInt().coerceAtLeast(1)
        val times = ArrayList<Int>()
        if (glasses == 1) {
            times.add(startMin)
        } else {
            val step = (endMin - startMin).toDouble() / (glasses - 1)
            for (i in 0 until glasses) {
                val raw = startMin + step * i
                times.add(((raw / 5.0).roundToInt() * 5).coerceIn(startMin, endMin))
            }
        }
        return Plan(goalMl, glassMl, glasses, times)
    }

    /** "9:00 AM" or "09:00", following the phone's 12/24 hour setting. */
    fun timeLabel(context: Context, minuteOfDay: Int): String {
        val c = Calendar.getInstance()
        c.set(Calendar.HOUR_OF_DAY, minuteOfDay / 60)
        c.set(Calendar.MINUTE, minuteOfDay % 60)
        return DateFormat.getTimeFormat(context).format(c.time)
    }
}


/** Formats water quantities consistently, switching to litres at 1,000 ml. */
fun formatVolume(ml:Int):String {
    if(ml<1000)return "$ml ml"
    val formatted=String.format(Locale.getDefault(),"%.2f",ml/1000.0).trimEnd('0').trimEnd(',', '.')
    return "$formatted L"
}
