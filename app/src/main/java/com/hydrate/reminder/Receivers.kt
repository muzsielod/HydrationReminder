package com.hydrate.reminder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val store = Store(context)
        val plan = store.plan()
        if (plan != null && store.remindersOn && store.drankToday() < plan.glasses) {
            val index = intent.getIntExtra(EXTRA_INDEX, 0)
            val total = intent.getIntExtra(EXTRA_TOTAL, plan.times.size)
            val eventId = store.recordReminder()
            Notifier.showReminder(context, index, total, plan.glassMl, eventId)
        }
        Scheduler.scheduleNext(context)
    }
    companion object {
        const val EXTRA_INDEX = "index"
        const val EXTRA_TOTAL = "total"
    }
}

class ReminderDismissReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (!intent.getBooleanExtra(DrinkReceiver.EXTRA_IS_TEST, false)) {
            Store(context).ignoreReminder(intent.getStringExtra(DrinkReceiver.EXTRA_EVENT_ID))
            context.sendBroadcast(Intent(DrinkReceiver.ACTION_REMINDER_STATUS_CHANGED).setPackage(context.packageName))
        }
    }
}

class DrinkReceiver : BroadcastReceiver() {
    companion object {
        const val ACTION_DRINK_LOGGED = "com.hydrate.reminder.ACTION_DRINK_LOGGED"
        const val ACTION_REMINDER_STATUS_CHANGED = "com.hydrate.reminder.ACTION_REMINDER_STATUS_CHANGED"
        const val EXTRA_TOTAL = "total"
        const val EXTRA_EVENT_ID = "event_id"
        const val EXTRA_GLASS_ML = "glass_ml"
        const val EXTRA_IS_TEST = "is_test"
    }
    override fun onReceive(context: Context, intent: Intent) {
        val store = Store(context)
        if (!intent.getBooleanExtra(EXTRA_IS_TEST, false)) {
            store.respondToReminder(intent.getStringExtra(EXTRA_EVENT_ID), intent.getIntExtra(EXTRA_GLASS_ML, store.glassMl))
        }
        Scheduler.scheduleNext(context)
        Notifier.dismiss(context)
        context.sendBroadcast(Intent(ACTION_DRINK_LOGGED).setPackage(context.packageName)
            .putExtra(EXTRA_TOTAL, store.drankToday()))
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Scheduler.scheduleNext(context)
    }
}
