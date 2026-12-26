package com.dailyroutine.app

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import java.time.LocalDate

class ReminderActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val reminderId = intent.getIntExtra(ReminderManager.EXTRA_ID, -1)
        if (reminderId == -1) return

        val manager = ReminderManager(context)
        val reminder = manager.getReminderById(reminderId) ?: Reminder(
            id = reminderId,
            title = intent.getStringExtra(ReminderManager.EXTRA_TITLE) ?: "Reminder",
            type = runCatching { ReminderType.valueOf(intent.getStringExtra(ReminderManager.EXTRA_TYPE) ?: ReminderType.CUSTOM.name) }
                .getOrDefault(ReminderType.CUSTOM)
        )
        val nm = context.getSystemService(NotificationManager::class.java)

        when (intent.action) {
            ACTION_DONE -> {
                val reminderDate = intent.getStringExtra(ReminderManager.EXTRA_REMINDER_DATE)
                    ?.takeIf { runCatching { LocalDate.parse(it) }.isSuccess }
                    ?: LocalDate.now().toString()
                RoutineProgressStore.setDoneStatus(context, reminderDate, reminderId, true)
                nm?.cancel(reminderId)
                WellnessWidget.refresh(context)
                context.sendBroadcast(Intent(WellnessWidget.ACTION_DATA_UPDATED).setPackage(context.packageName))
            }
            ACTION_SNOOZE -> {
                manager.scheduleSnooze(reminder, minutes = 10)
                nm?.cancel(reminderId)
            }
        }
    }

    companion object {
        const val ACTION_DONE = "com.dailyroutine.app.ACTION_DONE"
        const val ACTION_SNOOZE = "com.dailyroutine.app.ACTION_SNOOZE"
    }
}
