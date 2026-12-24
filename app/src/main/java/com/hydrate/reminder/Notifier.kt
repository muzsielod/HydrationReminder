package com.hydrate.reminder

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Build

object Notifier {
    private const val CHANNEL_ID = "hydration_reminders"
    private const val NOTIFICATION_ID = 1001

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (nm.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(CHANNEL_ID, "Drink reminders", NotificationManager.IMPORTANCE_HIGH)
        channel.description = "Reminders to drink a glass of water"
        channel.enableVibration(true)
        channel.vibrationPattern = longArrayOf(0, 250, 150, 250)
        nm.createNotificationChannel(channel)
    }

    @Suppress("DEPRECATION")
    fun showReminder(context: Context, index: Int, total: Int, glassMl: Int, eventId: String? = null, isTest: Boolean = false) {
        ensureChannel(context)
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        var flags = PendingIntent.FLAG_UPDATE_CURRENT
        if (Build.VERSION.SDK_INT >= 23) flags = flags or PendingIntent.FLAG_IMMUTABLE
        val open = PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java), flags)
        val actionIntent = Intent(context, DrinkReceiver::class.java)
            .putExtra(DrinkReceiver.EXTRA_EVENT_ID, eventId)
            .putExtra(DrinkReceiver.EXTRA_GLASS_ML, glassMl)
            .putExtra(DrinkReceiver.EXTRA_IS_TEST, isTest)
        val requestCode = (eventId?.hashCode() ?: 1)
        val drank = PendingIntent.getBroadcast(context, requestCode, actionIntent, flags)
        val dismissIntent = Intent(context, ReminderDismissReceiver::class.java)
            .putExtra(DrinkReceiver.EXTRA_EVENT_ID, eventId)
            .putExtra(DrinkReceiver.EXTRA_IS_TEST, isTest)
        val dismissed = PendingIntent.getBroadcast(context, requestCode xor 0x40000000, dismissIntent, flags)
        val builder = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(context, CHANNEL_ID) else Notification.Builder(context)
        builder.setSmallIcon(R.drawable.ic_stat_drop)
        builder.setContentTitle("Time for a glass of water 💧")
        builder.setContentText("Glass ${index + 1} of $total · ${formatVolume(glassMl)}")
        builder.setColor(Color.parseColor("#1678C2"))
        builder.setCategory(Notification.CATEGORY_REMINDER)
        builder.setContentIntent(open)
        builder.setAutoCancel(true)
        builder.setDeleteIntent(dismissed)
        builder.addAction(0, "I drank it", drank)
        if (Build.VERSION.SDK_INT < 26) { builder.setPriority(Notification.PRIORITY_HIGH); builder.setDefaults(Notification.DEFAULT_ALL) }
        nm.notify(NOTIFICATION_ID, builder.build())
    }

    fun dismiss(context: Context) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.cancel(NOTIFICATION_ID)
    }
}
