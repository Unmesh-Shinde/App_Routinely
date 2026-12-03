package com.dailyroutine.app

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.ContextThemeWrapper
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import androidx.appcompat.widget.Toolbar
import androidx.core.content.ContextCompat
import androidx.core.widget.ImageViewCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.test.core.app.ApplicationProvider
import androidx.work.testing.WorkManagerTestInitHelper
import com.google.android.material.progressindicator.CircularProgressIndicator
import com.google.android.material.slider.Slider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class DashboardAndFeaturePolishTest {

    private val appContext = ApplicationProvider.getApplicationContext<Context>()

    @Before
    fun setUpPrefs() {
        appContext.getSharedPreferences("app_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        appContext.getSharedPreferences("user_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        appContext.getSharedPreferences("user_settings", Context.MODE_PRIVATE).edit().clear().commit()
        appContext.getSharedPreferences("health_data_pref", Context.MODE_PRIVATE).edit().clear().commit()
        appContext.getSharedPreferences("sync_logs_pref", Context.MODE_PRIVATE).edit().clear().commit()
        appContext.getSharedPreferences("reminders_pref", Context.MODE_PRIVATE).edit().clear().commit()
        WorkManagerTestInitHelper.initializeTestWorkManager(appContext)
    }

    @Test
    fun weightMixSegments_computeProportionalArcsAndSkipZeroFactors() {
        val segments = WeightMixSegmentMath.computeSegments(
            sleep = 4f,
            nutrition = 2f,
            workout = 2f,
            steps = 2f
        )

        assertEquals(listOf("Sleep", "Nutrition", "Workout", "Steps"), segments.map { it.label })
        assertEquals(139f, segments[0].sweepAngle, 0.01f)
        assertEquals(67f, segments[1].sweepAngle, 0.01f)
        assertEquals(67f, segments[2].sweepAngle, 0.01f)
        assertEquals(67f, segments[3].sweepAngle, 0.01f)

        val partial = WeightMixSegmentMath.computeSegments(
            sleep = 5f,
            nutrition = 0f,
            workout = 0f,
            steps = 0f
        )
        assertEquals(1, partial.size)
        assertEquals(180f, partial.first().sweepAngle, 0.01f)

        assertTrue(WeightMixSegmentMath.computeSegments(0f, 0f, 0f, 0f).isEmpty())
    }

    @Test
    fun weightMixRingView_rendersFullPartialAndZeroStatesWithoutError() {
        val themedContext = ContextThemeWrapper(appContext, R.style.Theme_DailyRoutine)
        val ringView = WeightMixRingView(themedContext)
        val spec = View.MeasureSpec.makeMeasureSpec(240, View.MeasureSpec.EXACTLY)
        ringView.measure(spec, spec)
        ringView.layout(0, 0, 240, 240)

        val bitmap = Bitmap.createBitmap(240, 240, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        ringView.setWeights(4f, 2f, 2f, 2f)
        ringView.draw(canvas)

        ringView.setWeights(3f, 2f, 0f, 0f)
        ringView.draw(canvas)

        ringView.setWeights(0f, 0f, 0f, 0f)
        ringView.draw(canvas)
        assertTrue(ringView.contentDescription.toString().contains("Sleep 0"))
    }

    @Test
    fun reminderGrouping_ordersTimeOfDaySectionsAndChronologicalNightSlots() {
        val reminders = listOf(
            Reminder(id = 1, title = "Hydrate", type = ReminderType.HYDRATION, isIntervalBased = true, intervalMinutes = 90),
            Reminder(id = 2, title = "Hydrate Fast", type = ReminderType.HYDRATION, isIntervalBased = true, intervalMinutes = 45),
            Reminder(id = 3, title = "Late Stretch", hour = 1, minute = 15),
            Reminder(id = 4, title = "Bedtime", hour = 22, minute = 30),
            Reminder(id = 5, title = "Lunch", type = ReminderType.MEAL, hour = 13, minute = 0),
            Reminder(id = 6, title = "Evening Walk", type = ReminderType.EXERCISE, hour = 18, minute = 30),
            Reminder(id = 7, title = "Morning Pills", hour = 7, minute = 45)
        )

        val rows = ReminderGrouping.buildRows(reminders)
        val headers = rows.filterIsInstance<ReminderRow.Header>().map { it.section to it.count }
        assertEquals(
            listOf(
                ReminderSection.MORNING to 1,
                ReminderSection.AFTERNOON to 1,
                ReminderSection.EVENING to 1,
                ReminderSection.NIGHT to 2,
                ReminderSection.INTERVAL to 2
            ),
            headers
        )

        val nightItems = rows.dropWhile { it !is ReminderRow.Header || it.section != ReminderSection.NIGHT }
            .drop(1)
            .take(2)
            .filterIsInstance<ReminderRow.Item>()
            .map { it.reminder.title }
        assertEquals(listOf("Bedtime", "Late Stretch"), nightItems)

        val intervalItems = rows.takeLast(2).filterIsInstance<ReminderRow.Item>().map { it.reminder.title }
        assertEquals(listOf("Hydrate Fast", "Hydrate"), intervalItems)
    }

    @Test
    fun reminderAdapter_bindsSectionHeadersAndItemsWithoutCrashing() {
        val listener = object : ReminderAdapter.OnReminderListener {
            override fun onToggle(reminder: Reminder) {}
            override fun onEdit(reminder: Reminder) {}
            override fun onDelete(reminder: Reminder) {}
            override fun onSelectionChanged(count: Int) {}
        }
        val adapter = ReminderAdapter(listener)
        adapter.setReminders(
            listOf(
                Reminder(id = 10, title = "Breakfast", type = ReminderType.MEAL, hour = 8, minute = 0),
                Reminder(id = 11, title = "Water", type = ReminderType.HYDRATION, isIntervalBased = true, intervalMinutes = 60)
            )
        )

        assertEquals(4, adapter.itemCount)
        assertEquals(0, adapter.getItemViewType(0))
        assertEquals(1, adapter.getItemViewType(1))

        val themedContext = ContextThemeWrapper(appContext, R.style.Theme_DailyRoutine)
        val parent = RecyclerView(themedContext).apply {
            layoutManager = LinearLayoutManager(themedContext)
        }
        val headerHolder = adapter.onCreateViewHolder(parent, 0)
        adapter.onBindViewHolder(headerHolder, 0)
        assertEquals("Morning", headerHolder.itemView.findViewById<TextView>(R.id.tvSectionTitle).text.toString())
        assertEquals("1", headerHolder.itemView.findViewById<TextView>(R.id.tvSectionCount).text.toString())

        val itemHolder = adapter.onCreateViewHolder(parent, 1)
        adapter.onBindViewHolder(itemHolder, 1)
        assertEquals("Breakfast", itemHolder.itemView.findViewById<TextView>(R.id.tvTitle).text.toString())
    }

    @Test
    fun remindersActivity_displaysIllustratedEmptyStateThenGroupedReminders() {
        val emptyController = Robolectric.buildActivity(RemindersActivity::class.java).setup()
        val emptyActivity = emptyController.get()

        assertEquals(View.VISIBLE, emptyActivity.findViewById<View>(R.id.emptyGroup).visibility)
        assertEquals(View.VISIBLE, emptyActivity.findViewById<View>(R.id.emptyIllustrationCard).visibility)
        assertEquals("Reminders", emptyActivity.findViewById<Toolbar>(R.id.toolbar).title.toString())
        emptyController.pause().stop().destroy()

        val mgr = ReminderManager(appContext)
        mgr.saveReminder(Reminder(id = 201, title = "Morning Mobility", type = ReminderType.EXERCISE, hour = 7, minute = 30))
        mgr.saveReminder(Reminder(id = 202, title = "Drink Water", type = ReminderType.HYDRATION, isIntervalBased = true, intervalMinutes = 60))

        val populatedController = Robolectric.buildActivity(RemindersActivity::class.java).setup()
        val populatedActivity = populatedController.get()
        val rv = populatedActivity.findViewById<RecyclerView>(R.id.recyclerView)
        assertEquals(View.GONE, populatedActivity.findViewById<View>(R.id.emptyGroup).visibility)
        assertEquals(4, rv.adapter?.itemCount)
        populatedController.pause().stop().destroy()
    }

    @Test
    fun homeSyncStatusFormatter_formatsConnectedDisconnectedAndIssueStates() {
        assertEquals(
            "Not connected · Tap Sync Now",
            HomeSyncStatusFormatter.formatStatusText(isConnected = false, lastSyncTime = "Never", latestLog = null)
        )
        assertEquals(
            "Connected · Ready to sync",
            HomeSyncStatusFormatter.formatStatusText(isConnected = true, lastSyncTime = "Never", latestLog = null)
        )
        assertEquals(
            "Connected · Synced 09:15 AM",
            HomeSyncStatusFormatter.formatStatusText(isConnected = true, lastSyncTime = "09:15 AM", latestLog = null)
        )

        val successEntry = SyncEntry(timestamp = 1_700_000_000_000L, source = "Health Connect", message = "Synced", isSuccess = true)
        assertEquals(
            "Connected · Synced ${successEntry.formatTime()}",
            HomeSyncStatusFormatter.formatStatusText(isConnected = true, lastSyncTime = "Never", latestLog = successEntry)
        )

        val failedEntry = SyncEntry(timestamp = 1_700_000_000_000L, source = "Health Connect", message = "Timeout", isSuccess = false)
        assertEquals(
            "Sync issue at ${failedEntry.formatTime()}",
            HomeSyncStatusFormatter.formatStatusText(isConnected = true, lastSyncTime = "Never", latestLog = failedEntry)
        )
    }

    @Test
    @Config(sdk = [33])
    fun homeDashboardUpdater_updatesGoalRingsAndHealthSyncStatusOnMainActivity() {
        UserPreferencesStore.setSignedUp(appContext, true)
        FeatureTourPreferences.markSeen(appContext)
        appContext.getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
            .edit().putBoolean("is_first_run", false).commit()

        val todayStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        val healthDataManager = HealthDataManager(appContext)
        healthDataManager.setConnected(true)
        healthDataManager.setDailyStepGoal(10_000)
        healthDataManager.addWaterIntake(todayStr, 1.25)
        appContext.getSharedPreferences("health_data_pref", Context.MODE_PRIVATE)
            .edit()
            .putString("steps_count", "5,500")
            .putString("sleep_hours", "6h 30m")
            .putBoolean("needs_initial_permission_request", false)
            .commit()
        SyncLogManager.addLog(appContext, "Health Connect", "Synced today's metrics", isSuccess = true)

        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val activity = controller.get()
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()

        val progressSteps = activity.findViewById<CircularProgressIndicator>(R.id.progressSteps)
        val progressSleep = activity.findViewById<CircularProgressIndicator>(R.id.progressSleep)
        val progressWater = activity.findViewById<CircularProgressIndicator>(R.id.progressWater)
        val tvHealthSyncStatus = activity.findViewById<TextView>(R.id.tvHealthSyncStatus)
        val ivHealthSyncDot = activity.findViewById<ImageView>(R.id.ivHealthSyncDot)

        assertEquals(10_000, progressSteps.max)
        assertEquals(5_500, progressSteps.progress)
        assertEquals(480, progressSleep.max)
        assertEquals(390, progressSleep.progress)
        assertEquals(2_500, progressWater.max)
        assertEquals(1_250, progressWater.progress)
        assertTrue(tvHealthSyncStatus.text.toString().startsWith("Connected · Synced "))
        assertEquals(
            ContextCompat.getColor(activity, R.color.healthWellness),
            ImageViewCompat.getImageTintList(ivHealthSyncDot)?.defaultColor
        )

        healthDataManager.setConnected(false)
        HomeDashboardUpdater(activity, ReminderManager(activity), PlanManager(activity), healthDataManager).update()
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()

        assertEquals(0, progressSteps.progress)
        assertEquals(0, progressSleep.progress)
        assertEquals("Not connected · Tap Sync Now", tvHealthSyncStatus.text.toString())
        assertEquals(
            ContextCompat.getColor(activity, R.color.textSecondary),
            ImageViewCompat.getImageTintList(ivHealthSyncDot)?.defaultColor
        )

        controller.pause().stop().destroy()
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
    }

    @Test
    fun wellnessScoreActivity_updatesLiveWeightRingWhenSlidersChange() {
        UserPreferencesStore.setSleepWeight(appContext, 40)
        UserPreferencesStore.setNutritionWeight(appContext, 20)
        UserPreferencesStore.setWorkoutWeight(appContext, 20)
        UserPreferencesStore.setStepsWeight(appContext, 20)

        val controller = Robolectric.buildActivity(WellnessScoreActivity::class.java).setup()
        val activity = controller.get()

        val ring = activity.findViewById<WeightMixRingView>(R.id.weightMixRingView)
        val sliderSleep = activity.findViewById<Slider>(R.id.sliderSleep)
        val sliderNutrition = activity.findViewById<Slider>(R.id.sliderNutrition)
        assertNotNull(ring)
        assertEquals("40%", activity.findViewById<TextView>(R.id.tvRingLegendSleep).text.toString())

        sliderNutrition.value = 1f
        sliderSleep.value = 5f

        assertEquals("50%", activity.findViewById<TextView>(R.id.tvRingLegendSleep).text.toString())
        assertEquals("10%", activity.findViewById<TextView>(R.id.tvRingLegendNutrition).text.toString())
        assertEquals("Total: 10", activity.findViewById<TextView>(R.id.tvTotalWeight).text.toString())
        assertTrue(ring.contentDescription.toString().contains("Sleep 5, Nutrition 1"))

        controller.pause().stop().destroy()
    }

    @Test
    fun layoutContracts_includeIconBackdropsGoalRingsSyncCardAndIllustratedEmptyState() {
        val mainLayout = readResourceText("layout/activity_main.xml")
        assertTrue(mainLayout.contains("@drawable/bg_dash_badge_nutrition"))
        assertTrue(mainLayout.contains("@drawable/bg_dash_badge_workout"))
        assertTrue(mainLayout.contains("@drawable/bg_dash_badge_weight"))
        assertTrue(mainLayout.contains("@drawable/bg_circle_walking"))
        assertTrue(mainLayout.contains("@drawable/bg_circle_sleep"))
        assertTrue(mainLayout.contains("@drawable/bg_circle_water"))
        assertTrue(mainLayout.contains("@+id/progressSteps"))
        assertTrue(mainLayout.contains("@+id/progressSleep"))
        assertTrue(mainLayout.contains("@+id/progressWater"))
        assertTrue(mainLayout.contains("@+id/cardHealthSyncStatus"))
        assertTrue(mainLayout.contains("@+id/tvHealthSyncStatus"))
        assertTrue(mainLayout.contains("@+id/ivHealthSyncDot"))
        val healthConnectLabelIdx = mainLayout.indexOf("android:text=\"Health Connect\"")
        val syncDotIdx = mainLayout.indexOf("@+id/ivHealthSyncDot")
        val syncStatusIdx = mainLayout.indexOf("@+id/tvHealthSyncStatus")
        assertTrue(healthConnectLabelIdx in 0 until syncDotIdx)
        assertTrue(syncDotIdx in 0 until syncStatusIdx)

        val remindersLayout = readResourceText("layout/activity_reminders.xml")
        assertTrue(remindersLayout.contains("@+id/emptyIllustrationCard"))
        assertTrue(remindersLayout.contains("@drawable/ic_alarm"))
        assertFalse(remindersLayout.contains("android:text=\"⏰\""))

        val wellnessLayout = readResourceText("layout/activity_wellness_score.xml")
        assertTrue(wellnessLayout.contains("@+id/cardWeightMixSummary"))
        assertTrue(wellnessLayout.contains("@+id/weightMixRingView"))

        val profileLayout = readResourceText("layout/activity_profile.xml")
        assertTrue(profileLayout.contains("App Guide &amp; Fair Use Policy"))
        assertTrue(profileLayout.contains("@+id/btnViewAppGuide"))
        assertTrue(profileLayout.contains("@+id/btnViewNutritionPolicy"))
        assertTrue(profileLayout.contains("android:text=\"Fair Use Policy\""))
        assertTrue(profileLayout.contains("android:text=\"Download Policy\""))
        assertTrue(profileLayout.contains("@drawable/ic_pdf"))
        assertTrue(
            profileLayout.indexOf("@+id/btnViewNutritionPolicy") <
                profileLayout.indexOf("@+id/btnViewAppGuide")
        )
        val profileGuideButton = profileLayout.substringAfter("@+id/btnViewAppGuide").substringBefore("/>")
        assertTrue(profileGuideButton.contains("app:strokeColor=\"@color/healthWalking\""))
        assertFalse(profileGuideButton.contains("app:strokeColor=\"@color/cardStroke\""))

        val settingsLayout = readResourceText("layout/activity_settings.xml")
        assertTrue(settingsLayout.contains("@+id/cardGuideAndPolicy"))
        assertTrue(settingsLayout.contains("@+id/tvSettingsPolicyAckChip"))
        assertTrue(settingsLayout.contains("@+id/btnSettingsViewAppGuide"))
        assertTrue(settingsLayout.contains("@+id/btnSettingsViewNutritionPolicy"))
        assertTrue(settingsLayout.contains("@+id/btnSettingsDownloadNutritionPdf"))
        assertTrue(settingsLayout.contains("android:text=\"Download Policy\""))
        assertTrue(settingsLayout.contains("@drawable/ic_pdf"))
        assertTrue(
            settingsLayout.indexOf("@+id/btnSettingsViewNutritionPolicy") <
                settingsLayout.indexOf("@+id/btnSettingsViewAppGuide")
        )
        val settingsGuideButton = settingsLayout.substringAfter("@+id/btnSettingsViewAppGuide").substringBefore("/>")
        assertTrue(settingsGuideButton.contains("app:strokeColor=\"@color/healthWalking\""))
        assertFalse(settingsGuideButton.contains("app:strokeColor=\"@color/cardStroke\""))

        val policyLayout = readResourceText("layout/activity_nutrition_policy.xml")
        assertTrue(policyLayout.contains("android:background=\"@color/bgPage\""))
        assertTrue(policyLayout.contains("app:cardBackgroundColor=\"@color/cardBg\""))
        assertTrue(policyLayout.contains("app:backgroundTint=\"@color/nutritionHeaderBg\""))
        assertFalse(policyLayout.contains("@color/m3_surface_container"))
        assertFalse(policyLayout.contains("3 immediate retries"))
        assertFalse(policyLayout.contains("12 AM–6 AM"))
        assertTrue(policyLayout.contains("30 minutes, 45 minutes, and 1 hour"))
        assertTrue(policyLayout.contains("12 AM, 2 AM, 6 AM, and 8 AM"))
        assertTrue(policyLayout.contains("up to 8 retries per category and meal date"))

        val nightColors = readResourceText("values-night/colors.xml")
        assertTrue(nightColors.contains("name=\"m3_surface_container\""))
        assertTrue(nightColors.contains("name=\"m3_surface_container_high\""))

        val exporterSource = readSourceText("NutritionPdfExporter.kt")
        assertTrue(exporterSource.contains("6. Automatic Estimate Retries"))
        assertTrue(exporterSource.contains("12 AM, 2 AM, 6 AM, and 8 AM"))
        assertFalse(exporterSource.contains("3 immediate retries"))
        assertFalse(exporterSource.contains("between 12 AM and 6 AM"))
        assertFalse(exporterSource.contains("without grammatical errors"))
    }

    @Test
    fun settingsActivity_exposesAppGuideAndFairUsePolicyWithLiveAcknowledgmentChip() {
        val controller = Robolectric.buildActivity(SettingsActivity::class.java).setup()
        val activity = controller.get()

        val chip = activity.findViewById<TextView>(R.id.tvSettingsPolicyAckChip)
        assertTrue(chip.text.toString().contains("Unacknowledged"))

        activity.findViewById<View>(R.id.btnSettingsViewAppGuide).performClick()
        val guideIntent: Intent = Shadows.shadowOf(activity).nextStartedActivity
        assertEquals(FeatureTourActivity::class.java.name, guideIntent.component?.className)

        activity.findViewById<View>(R.id.btnSettingsViewNutritionPolicy).performClick()
        val policyIntent: Intent = Shadows.shadowOf(activity).nextStartedActivity
        assertEquals(NutritionPolicyActivity::class.java.name, policyIntent.component?.className)

        UserSettingsStore.setNutritionPolicyAcknowledged(appContext, "2026-11-30")
        controller.pause().resume()
        assertEquals("✓ Acknowledged", chip.text.toString())

        controller.pause().stop().destroy()
    }

    @Test
    fun profileActivity_exposesAppGuideAndFairUsePolicyWithLiveAcknowledgmentChip() {
        UserPreferencesStore.setUserName(appContext, "Alex")
        val controller = Robolectric.buildActivity(ProfileActivity::class.java).setup()
        val activity = controller.get()

        val chip = activity.findViewById<TextView>(R.id.tvPolicyAckChip)
        assertTrue(chip.text.toString().contains("Unacknowledged"))

        activity.findViewById<View>(R.id.btnViewAppGuide).performClick()
        val guideIntent: Intent = Shadows.shadowOf(activity).nextStartedActivity
        assertEquals(FeatureTourActivity::class.java.name, guideIntent.component?.className)

        activity.findViewById<View>(R.id.btnViewNutritionPolicy).performClick()
        val policyIntent: Intent = Shadows.shadowOf(activity).nextStartedActivity
        assertEquals(NutritionPolicyActivity::class.java.name, policyIntent.component?.className)

        UserSettingsStore.setNutritionPolicyAcknowledged(appContext, "2026-11-30")
        controller.pause().resume()
        assertEquals("✓ Acknowledged", chip.text.toString())

        controller.pause().stop().destroy()
    }

    @Test
    @Config(qualifiers = "night")
    fun nutritionPolicyActivity_rendersReadableNightThemeAndHandlesAcknowledgment() {
        val controller = Robolectric.buildActivity(NutritionPolicyActivity::class.java).setup()
        val activity = controller.get()

        val cb = activity.findViewById<android.widget.CheckBox>(R.id.cbAcknowledgePolicy)
        val btn = activity.findViewById<android.widget.Button>(R.id.btnAcknowledgePolicy)
        val status = activity.findViewById<TextView>(R.id.tvAckDateStatus)

        assertFalse(btn.isEnabled)
        cb.isChecked = true
        assertTrue(btn.isEnabled)

        btn.performClick()
        assertTrue(UserSettingsStore.hasAcknowledgedNutritionPolicy(appContext))
        assertEquals(View.GONE, btn.visibility)
        assertEquals(View.VISIBLE, status.visibility)
        assertTrue(status.text.toString().startsWith("✓ Acknowledged on "))

        controller.pause().stop().destroy()
    }

    private fun readResourceText(relativeResPath: String): String {
        val file = sequenceOf(
            File("src/main/res/$relativeResPath"),
            File("app/src/main/res/$relativeResPath")
        ).firstOrNull { it.exists() } ?: error("Could not find resource $relativeResPath")
        return file.readText()
    }

    private fun readSourceText(fileName: String): String {
        val file = sequenceOf(
            File("src/main/java/com/dailyroutine/app/$fileName"),
            File("app/src/main/java/com/dailyroutine/app/$fileName")
        ).firstOrNull { it.exists() } ?: error("Could not find source $fileName")
        return file.readText()
    }
}
