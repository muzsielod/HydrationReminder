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

    companion object {
        const val ACTION_DRINK_LOGGED = "com.hydrate.reminder.ACTION_DRINK_LOGGED"
        const val EXTRA_TOTAL = "total"
    }

    override fun onReceive(context: Context, intent: Intent) {
        val total = Store(context).addGlasses(1)
        Scheduler.scheduleNext(context)
        Notifier.dismiss(context)

        // Refresh the visible progress immediately when the app is already open.
        context.sendBroadcast(
            Intent(ACTION_DRINK_LOGGED)
                .setPackage(context.packageName)
                .putExtra(EXTRA_TOTAL, total)
        )
    }
}

/** Alarms are cleared by a restart, an app update or a clock change, so set the next one again. */
class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        Scheduler.scheduleNext(context)
    }
}
