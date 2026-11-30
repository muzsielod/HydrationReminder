package com.hydrate.reminder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Fires at each reminder time: shows the notification (unless today's goal is done) and sets the next alarm. */
class ReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val store = Store(context)
        val plan = store.plan()
        if (plan != null && store.remindersOn && store.drankToday() < plan.glasses) {
            val index = intent.getIntExtra(EXTRA_INDEX, 0)
            val total = intent.getIntExtra(EXTRA_TOTAL, plan.times.size)
            Notifier.showReminder(context, index, total, plan.glassMl)
        }
        Scheduler.scheduleNext(context)
    }

    companion object {
        const val EXTRA_INDEX = "index"
        const val EXTRA_TOTAL = "total"
    }
}

/** The "I drank it" button on the notification. */
class DrinkReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        Store(context).addGlasses(1)
        Scheduler.scheduleNext(context)
        Notifier.dismiss(context)
    }
}

/** Alarms are cleared by a restart, an app update or a clock change, so set the next one again. */
class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        Scheduler.scheduleNext(context)
    }
}
