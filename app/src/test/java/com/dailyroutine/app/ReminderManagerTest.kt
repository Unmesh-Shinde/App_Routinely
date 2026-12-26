package com.dailyroutine.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class ReminderManagerTest {
    private lateinit var context: Context
    private lateinit var manager: ReminderManager

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("reminders_pref", Context.MODE_PRIVATE).edit().clear().commit()
        manager = ReminderManager(context)
    }

    @Test
    fun nextFixedTriggerMs_monthlyDay31_clampsToFebruaryEnd() {
        val zone = ZoneId.of("UTC")
        val now = ZonedDateTime.of(2026, 2, 1, 8, 0, 0, 0, zone).toInstant().toEpochMilli()
        val monthly = Reminder(
            id = 42,
            title = "Monthly review",
            type = ReminderType.MONTHLY_TASKS,
            hour = 9,
            minute = 0,
            repeatDays = emptyList(),
            isMonthly = true,
            dayOfMonth = 31
        )

        val triggerMs = manager.nextFixedTriggerMs(monthly, nowMillis = now, zoneId = zone)

        assertNotNull(triggerMs)
        val triggerDate = Instant.ofEpochMilli(triggerMs!!).atZone(zone).toLocalDate()
        assertEquals(LocalDate.of(2026, 2, 28), triggerDate)
    }

    @Test
    fun nextFixedTriggerMs_weeklyIsoDay_targetsMatchingWeekday() {
        val zone = ZoneId.of("UTC")
        // 2026-12-26 is a Saturday (ISO day 6).
        val now = ZonedDateTime.of(2026, 12, 26, 10, 0, 0, 0, zone).toInstant().toEpochMilli()
        val mondayReminder = Reminder(
            id = 77,
            title = "Monday plan",
            type = ReminderType.DAILY_TODOS,
            hour = 8,
            minute = 0,
            repeatDays = listOf(1), // Monday
            isMonthly = false
        )

        val triggerMs = manager.nextFixedTriggerMs(mondayReminder, nowMillis = now, zoneId = zone)

        assertNotNull(triggerMs)
        val triggerDate = Instant.ofEpochMilli(triggerMs!!).atZone(zone).toLocalDate()
        assertEquals(LocalDate.of(2026, 12, 28), triggerDate)
    }

    @Test
    fun getAllReminders_corruptJson_preservesRawValueOnSave() {
        val prefs = context.getSharedPreferences("reminders_pref", Context.MODE_PRIVATE)
        prefs.edit().putString("reminder_list", "{not-valid-json").commit()

        assertEquals(0, manager.getAllReminders().size)
        manager.saveReminder(Reminder(id = 99, title = "Should not overwrite"))

        assertEquals("{not-valid-json", prefs.getString("reminder_list", null))
    }
}
