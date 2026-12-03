package com.dailyroutine.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class WellnessScoreManagerTest {
    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("health_data_pref", Context.MODE_PRIVATE).edit().clear().commit()
        context.getSharedPreferences("user_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        context.getSharedPreferences("wellness_score_history_pref", Context.MODE_PRIVATE).edit().clear().commit()
        HealthDataManager(context).setDailyStepGoal(10_000)
    }

    @Test
    fun calculateDailyHabitScore_hasNoScoreWhenNoInputsAreLogged() {
        val result = WellnessScoreManager.calculateDailyHabitScore(
            context = context,
            steps = 0,
            stepsAvailable = false,
            sleepHours = 0.0,
            sleepAvailable = false,
            workoutDone = 0,
            workoutTotal = 0,
            nutritionDone = 0,
            nutritionTotal = 0
        )

        assertNull(result.score)
        assertEquals(0, result.trackedFactors)
    }

    @Test
    fun calculateDailyHabitScore_returnsTenForCompleteTrackedFactors() {
        val result = WellnessScoreManager.calculateDailyHabitScore(
            context = context,
            steps = 12_000,
            stepsAvailable = true,
            sleepHours = 8.5,
            sleepAvailable = true,
            workoutDone = 3,
            workoutTotal = 3,
            nutritionDone = 4,
            nutritionTotal = 4
        )

        assertEquals(10, result.score)
        assertEquals(4, result.trackedFactors)
    }

    @Test
    fun calculateDailyHabitScore_usesValidZeroAndMissingStepsDifferently() {
        val halfSteps = WellnessScoreManager.calculateDailyHabitScore(
            context = context,
            steps = 0,
            stepsAvailable = true,
            sleepHours = 0.0,
            sleepAvailable = false,
            workoutDone = 0,
            workoutTotal = 0,
            nutritionDone = 0,
            nutritionTotal = 0
        )

        assertEquals(0, halfSteps.score)
        val unavailableSteps = WellnessScoreManager.calculateDailyHabitScore(
            context = context,
            steps = 5_000,
            stepsAvailable = false,
            sleepHours = 0.0,
            sleepAvailable = false,
            workoutDone = 0,
            workoutTotal = 0,
            nutritionDone = 0,
            nutritionTotal = 0
        )
        assertNull(unavailableSteps.score)
    }

    @Test
    fun calculateDailyHabitScore_appliesDefaultWeightsForPartialDay() {
        val result = WellnessScoreManager.calculateDailyHabitScore(
            context = context,
            steps = 5_000,
            stepsAvailable = true,
            sleepHours = 4.0,
            sleepAvailable = true,
            workoutDone = 1,
            workoutTotal = 2,
            nutritionDone = 1,
            nutritionTotal = 4
        )

        assertEquals(4, result.score)
        assertEquals(4, result.trackedFactors)
    }

    @Test
    fun calculateDailyHabitScore_excludesUnsyncedHealthInputsButCountsPlannedHabits() {
        val result = WellnessScoreManager.calculateDailyHabitScore(
            context, steps = 10_000, stepsAvailable = false,
            sleepHours = 8.0, sleepAvailable = false,
            workoutDone = 1, workoutTotal = 2,
            nutritionDone = 1, nutritionTotal = 2
        )

        assertEquals(5, result.score)
        assertEquals(2, result.trackedFactors)
    }

    @Test
    fun calculateDailyHabitScore_clampsNegativeAndExcessCompletionAndNonFiniteSleep() {
        UserPreferencesStore.setStepsWeight(context, 30)
        UserPreferencesStore.setSleepWeight(context, 30)
        UserPreferencesStore.setWorkoutWeight(context, 25)
        UserPreferencesStore.setNutritionWeight(context, 15)
        val result = WellnessScoreManager.calculateDailyHabitScore(
            context, steps = -100, stepsAvailable = true,
            sleepHours = Double.NaN, sleepAvailable = true,
            workoutDone = 9, workoutTotal = 2,
            nutritionDone = -1, nutritionTotal = 2
        )

        assertEquals(4, result.score)
        assertEquals(3, result.trackedFactors)
    }

    @Test
    fun calculateDailyHabitScore_usesSafeFallbackForInvalidStepGoal() {
        HealthDataManager(context).setDailyStepGoal(0)
        val result = WellnessScoreManager.calculateDailyHabitScore(
            context, steps = 5_000, stepsAvailable = true,
            sleepHours = 0.0, sleepAvailable = false,
            workoutDone = 0, workoutTotal = 0,
            nutritionDone = 0, nutritionTotal = 0
        )

        assertEquals(5, result.score)
    }

    @Test
    fun calculateDailyHabitScore_returnsNoScoreWhenAllTrackedWeightsAreZero() {
        UserPreferencesStore.setStepsWeight(context, 0)
        UserPreferencesStore.setSleepWeight(context, 0)
        UserPreferencesStore.setWorkoutWeight(context, 0)
        UserPreferencesStore.setNutritionWeight(context, 0)

        val result = WellnessScoreManager.calculateDailyHabitScore(
            context, steps = 1, stepsAvailable = true,
            sleepHours = 8.0, sleepAvailable = true,
            workoutDone = 1, workoutTotal = 1,
            nutritionDone = 1, nutritionTotal = 1
        )

        assertNull(result.score)
        assertEquals(4, result.trackedFactors)
    }

    @Test
    fun wellnessSyncMarkers_arePerDateAndClearedWhenDisconnected() {
        val manager = HealthDataManager(context)
        manager.markWellnessMetricSynced("2026-07-09", isSteps = true)
        manager.markWellnessMetricSynced("2026-07-09", isSteps = false)

        assertTrue(manager.isWellnessMetricSynced("2026-07-09", isSteps = true))
        assertTrue(manager.isWellnessMetricSynced("2026-07-09", isSteps = false))
        assertTrue(!manager.isWellnessMetricSynced("2026-07-10", isSteps = true))

        manager.setConnected(false)
        assertTrue(!manager.isWellnessMetricSynced("2026-07-09", isSteps = true))
        assertTrue(!manager.isWellnessMetricSynced("2026-07-09", isSteps = false))
    }

    @Test
    fun saveDailyScore_clampsAndReadsScore() {
        assertNull(WellnessScoreManager.getSavedDailyScore(context, "2026-07-09"))

        WellnessScoreManager.saveDailyScore(context, "2026-07-09", 150)
        WellnessScoreManager.saveDailyScore(context, "2026-07-10", -10)

        assertEquals(10, WellnessScoreManager.getSavedDailyScore(context, "2026-07-09"))
        assertEquals(0, WellnessScoreManager.getSavedDailyScore(context, "2026-07-10"))

        WellnessScoreManager.clearDailyScore(context, "2026-07-09")
        assertNull(WellnessScoreManager.getSavedDailyScore(context, "2026-07-09"))
    }
}

