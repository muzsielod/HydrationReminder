package com.hydrate.reminder

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import java.util.Calendar

/**
 * Keeps exactly one alarm pending: the next reminder. When it fires, ReminderReceiver
 * shows the notification and calls scheduleNext() again for the one after it.
 */
object Scheduler {

    private const val REQUEST_CODE = 4001

    data class Trigger(val at: Long, val index: Int, val total: Int)

    private fun flags(): Int {
        var f = PendingIntent.FLAG_UPDATE_CURRENT
        if (Build.VERSION.SDK_INT >= 23) f = f or PendingIntent.FLAG_IMMUTABLE
        return f
    }

    private fun pending(context: Context, index: Int, total: Int): PendingIntent {
        val intent = Intent(context, ReminderReceiver::class.java)
        intent.putExtra(ReminderReceiver.EXTRA_INDEX, index)
        intent.putExtra(ReminderReceiver.EXTRA_TOTAL, total)
        return PendingIntent.getBroadcast(context, REQUEST_CODE, intent, flags())
    }

    private fun timeMillis(minuteOfDay: Int, dayOffset: Int): Long {
        val c = Calendar.getInstance()
        c.add(Calendar.DAY_OF_YEAR, dayOffset)
        c.set(Calendar.HOUR_OF_DAY, minuteOfDay / 60)
        c.set(Calendar.MINUTE, minuteOfDay % 60)
        c.set(Calendar.SECOND, 0)
        c.set(Calendar.MILLISECOND, 0)
        return c.timeInMillis
    }

    /** The next reminder after now (today or tomorrow), or null when reminders are off. */
    fun nextTrigger(context: Context): Trigger? {
        val store = Store(context)
        val plan = store.plan() ?: return null
        if (!store.remindersOn) return null
        val goalReachedToday = store.drankToday() >= plan.glasses
        val now = System.currentTimeMillis()
        for (dayOffset in 0..1) {
            if (dayOffset == 0 && goalReachedToday) continue
            for (i in plan.times.indices) {
                val at = timeMillis(plan.times[i], dayOffset)
                if (at > now + 1000) return Trigger(at, i, plan.times.size)
            }
        }
        return null
    }

    fun scheduleNext(context: Context) {
        val app = context.applicationContext
        val alarms = app.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val next = nextTrigger(app)
        if (next == null) {
            alarms.cancel(pending(app, 0, 0))
            return
        }
        val pi = pending(app, next.index, next.total)
        if (Build.VERSION.SDK_INT >= 23) {
            // Works in Doze mode and needs no special permission; can be a few minutes late.
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.at, pi)
        } else {
            alarms.set(AlarmManager.RTC_WAKEUP, next.at, pi)
        }
    }
}
