package com.dailyroutine.app

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.os.Build
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZonedDateTime

class ReminderManager(context: Context) {

    private val context: Context = context.applicationContext
    private val prefs: SharedPreferences =
        this.context.getSharedPreferences("reminders_pref", Context.MODE_PRIVATE)
    private val gson = Gson()
    private val alarmManager =
        this.context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    fun getAllReminders(): MutableList<Reminder> {
        synchronized(LOCK) {
            return getAllRemindersLocked().first
        }
    }

    /** Returns parsed reminders and whether storage could be read cleanly. */
    private fun getAllRemindersLocked(): Pair<MutableList<Reminder>, Boolean> {
        val json = prefs.getString(KEY_LIST, null) ?: return mutableListOf<Reminder>() to true
        return try {
            val type = object : TypeToken<MutableList<Reminder>>() {}.type
            val rawList: MutableList<Reminder>? = gson.fromJson(json, type)

            val cleanedList = rawList?.filterNotNull() ?: mutableListOf()

            cleanedList.sortedWith(
                compareBy<Reminder> { !it.isEnabled }
                    .thenBy { if (it.isIntervalBased) 1 else 0 }
                    .thenBy { it.type.ordinal }
                    .thenBy { if (it.isIntervalBased) it.intervalMinutes else it.hour * 60 + it.minute }
                    .thenBy { it.title.orEmpty().lowercase() }
            ).toMutableList() to true
        } catch (e: Exception) {
            AppLogger.e("ReminderManager", "Failed to parse stored reminders; preserving raw data", e)
            mutableListOf<Reminder>() to false
        }
    }

    fun getReminderById(id: Int): Reminder? = getAllReminders().find { it.id == id }

    fun saveReminder(reminder: Reminder) {
        synchronized(LOCK) {
            val (list, readSucceeded) = getAllRemindersLocked()
            if (!readSucceeded) {
                AppLogger.w("ReminderManager", "Skipping saveReminder to avoid overwriting unreadable reminder JSON")
                return
            }
            val idx = list.indexOfFirst { it.id == reminder.id }
            if (idx >= 0) list[idx] = reminder else list.add(reminder)
            persistListLocked(list)
        }
        cancelReminder(reminder)
        if (reminder.isEnabled) scheduleReminder(reminder, forceResetInterval = true)
    }

    fun deleteReminder(reminder: Reminder) {
        cancelReminder(reminder)
        synchronized(LOCK) {
            val (list, readSucceeded) = getAllRemindersLocked()
            if (!readSucceeded) {
                AppLogger.w("ReminderManager", "Skipping deleteReminder to avoid overwriting unreadable reminder JSON")
                return
            }
            list.removeAll { it.id == reminder.id }
            persistListLocked(list)
        }
    }

    fun toggleReminder(reminder: Reminder) {
        saveReminder(reminder.copy(isEnabled = !reminder.isEnabled))
    }

    fun getNextTriggerTime(reminder: Reminder): Long? =
        if (reminder.isIntervalBased) {
            val persisted = prefs.getLong(intervalTriggerKey(reminder.id), 0L)
            if (persisted > System.currentTimeMillis()) persisted
            else System.currentTimeMillis() + reminder.intervalMinutes.coerceAtLeast(1) * 60_000L
        } else {
            nextFixedTriggerMs(reminder)
        }

    private fun persistListLocked(list: List<Reminder>) {
        prefs.edit().putString(KEY_LIST, gson.toJson(list)).apply()
    }

    fun scheduleAllEnabled() {
        getAllReminders().filter { it.isEnabled }.forEach { scheduleReminder(it, forceResetInterval = false) }
    }

    fun scheduleReminder(reminder: Reminder, forceResetInterval: Boolean = false) {
        if (!reminder.isEnabled) return
        if (reminder.isIntervalBased) scheduleInterval(reminder, forceResetInterval)
        else scheduleFixedTime(reminder)
    }

    fun scheduleSnooze(reminder: Reminder, minutes: Int = 10) {
        val triggerMs = System.currentTimeMillis() + minutes * 60_000L
        val pi = buildPendingIntent(
            reminder = reminder,
            requestCode = SNOOZE_REQUEST_CODE + reminder.id,
            triggerKind = TRIGGER_KIND_SNOOZE
        )
        setAlarmBestEffort(triggerMs, pi)
    }

    private fun scheduleFixedTime(reminder: Reminder) {
        if (!reminder.isMonthly && reminder.repeatDays.isEmpty()) return

        val triggerMs = nextFixedTriggerMs(reminder) ?: return
        val pi = buildPendingIntent(reminder, FIXED_REQUEST_CODE + reminder.id, TRIGGER_KIND_ORIGINAL)
        setAlarmBestEffort(triggerMs, pi)
    }

    private fun scheduleInterval(reminder: Reminder, forceResetInterval: Boolean) {
        val nowMs = System.currentTimeMillis()
        val key = intervalTriggerKey(reminder.id)
        val existingTriggerMs = prefs.getLong(key, 0L)
        val triggerMs = if (!forceResetInterval && existingTriggerMs > nowMs) {
            existingTriggerMs
        } else {
            val nextMs = nowMs + reminder.intervalMinutes.coerceAtLeast(1) * 60_000L
            prefs.edit().putLong(key, nextMs).apply()
            nextMs
        }
        val pi = buildPendingIntent(reminder, INTERVAL_REQUEST_CODE + reminder.id, TRIGGER_KIND_ORIGINAL)
        setAlarmBestEffort(triggerMs, pi)
    }

    private fun setAlarmBestEffort(triggerMs: Long, pi: PendingIntent) {
        val canUseExact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()
        try {
            if (canUseExact) {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMs, pi)
            } else {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMs, pi)
            }
        } catch (_: SecurityException) {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMs, pi)
        }
    }

    fun cancelReminder(reminder: Reminder) {
        prefs.edit().remove(intervalTriggerKey(reminder.id)).apply()
        listOf(
            buildPendingIntent(reminder, FIXED_REQUEST_CODE + reminder.id, TRIGGER_KIND_ORIGINAL),
            buildPendingIntent(reminder, INTERVAL_REQUEST_CODE + reminder.id, TRIGGER_KIND_ORIGINAL),
            buildPendingIntent(reminder, SNOOZE_REQUEST_CODE + reminder.id, TRIGGER_KIND_SNOOZE)
        ).forEach { alarmManager.cancel(it) }
    }

    internal fun nextFixedTriggerMs(
        reminder: Reminder,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Long? {
        val now = ZonedDateTime.ofInstant(java.time.Instant.ofEpochMilli(nowMillis), zoneId)

        if (reminder.isMonthly) {
            val targetTime = LocalTime.of(reminder.hour.coerceIn(0, 23), reminder.minute.coerceIn(0, 59))
            val desiredDay = reminder.dayOfMonth.coerceIn(1, 31)
            for (monthOffset in 0..1) {
                val yearMonth = YearMonth.from(now.toLocalDate()).plusMonths(monthOffset.toLong())
                val clampedDay = desiredDay.coerceAtMost(yearMonth.lengthOfMonth())
                val candidate = LocalDate.of(yearMonth.year, yearMonth.month, clampedDay).atTime(targetTime).atZone(zoneId)
                if (candidate.toInstant().toEpochMilli() > nowMillis) {
                    return candidate.toInstant().toEpochMilli()
                }
            }
            return null
        }

        val targetTime = LocalTime.of(reminder.hour.coerceIn(0, 23), reminder.minute.coerceIn(0, 59))
        for (daysAhead in 0..7) {
            val candidateDate = now.toLocalDate().plusDays(daysAhead.toLong())
            val candidate = candidateDate.atTime(targetTime).atZone(zoneId)
            if (candidate.toInstant().toEpochMilli() <= nowMillis) continue
            val isoDay = candidateDate.dayOfWeek.value // Monday=1..Sunday=7
            if (isoDay in reminder.repeatDays) return candidate.toInstant().toEpochMilli()
        }
        return null
    }

    private fun intervalTriggerKey(reminderId: Int): String = "$KEY_INTERVAL_TRIGGER_PREFIX$reminderId"

    private fun buildPendingIntent(
        reminder: Reminder,
        requestCode: Int,
        triggerKind: String
    ): PendingIntent {
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            putExtra(EXTRA_ID, reminder.id)
            putExtra(EXTRA_TITLE, reminder.title)
            putExtra(EXTRA_TYPE, reminder.type.name)
            putExtra(EXTRA_IS_INTERVAL, reminder.isIntervalBased)
            putExtra(EXTRA_INTERVAL_MIN, reminder.intervalMinutes)
            putExtra(EXTRA_TRIGGER_KIND, triggerKind)
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    companion object {
        private val LOCK = Any()

        private const val KEY_LIST = "reminder_list"
        private const val KEY_INTERVAL_TRIGGER_PREFIX = "interval_next_trigger_"
        private const val FIXED_REQUEST_CODE = 1000
        private const val INTERVAL_REQUEST_CODE = 5000
        private const val SNOOZE_REQUEST_CODE = 9000

        const val EXTRA_ID = "reminder_id"
        const val EXTRA_TITLE = "reminder_title"
        const val EXTRA_TYPE = "reminder_type"
        const val EXTRA_IS_INTERVAL = "is_interval"
        const val EXTRA_INTERVAL_MIN = "interval_min"
        const val EXTRA_TRIGGER_KIND = "trigger_kind"
        const val EXTRA_REMINDER_DATE = "reminder_date"

        const val TRIGGER_KIND_ORIGINAL = "original"
        const val TRIGGER_KIND_SNOOZE = "snooze"
    }
}
