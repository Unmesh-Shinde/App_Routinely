package com.dailyroutine.app

import android.content.Context
import kotlin.math.roundToInt

object WellnessScoreManager {

    internal const val PREFS_NAME = "wellness_score_history_pref"
    private const val KEY_SCORE_PREFIX = "score_"

    data class DailyHabitScore(val score: Int?, val trackedFactors: Int, val totalFactors: Int = 4)

    fun calculateDailyHabitScore(
        context: Context,
        steps: Int,
        stepsAvailable: Boolean,
        sleepHours: Double,
        sleepAvailable: Boolean,
        workoutDone: Int,
        workoutTotal: Int,
        nutritionDone: Int,
        nutritionTotal: Int
    ): DailyHabitScore {
        val hdm = HealthDataManager(context)
        val stepGoal = hdm.getDailyStepGoal().takeIf { it > 0 } ?: 10_000
        val weights = listOf(
            UserPreferencesStore.getSleepWeight(context).coerceAtLeast(0).toDouble(),
            UserPreferencesStore.getWorkoutWeight(context).coerceAtLeast(0).toDouble(),
            UserPreferencesStore.getNutritionWeight(context).coerceAtLeast(0).toDouble(),
            UserPreferencesStore.getStepsWeight(context).coerceAtLeast(0).toDouble()
        )
        val progress = listOf(
            if (sleepAvailable && sleepHours.isFinite() && sleepHours >= 0.0) (sleepHours / 8.0).coerceIn(0.0, 1.0) else null,
            workoutTotal.takeIf { it > 0 }?.let { (workoutDone.coerceIn(0, it).toDouble() / it) },
            nutritionTotal.takeIf { it > 0 }?.let { (nutritionDone.coerceIn(0, it).toDouble() / it) },
            if (stepsAvailable) (steps.coerceAtLeast(0).toDouble() / stepGoal).coerceIn(0.0, 1.0) else null
        )
        val trackedCount = progress.count { it != null }
        val active = progress.mapIndexedNotNull { index, value ->
            if (value != null && weights[index] > 0.0) value to weights[index] else null
        }
        if (active.isEmpty()) return DailyHabitScore(null, trackedCount)
        val weightedProgress = active.sumOf { it.first * it.second } / active.sumOf { it.second }
        return DailyHabitScore((weightedProgress * 10.0).roundToInt().coerceIn(0, 10), trackedCount)
    }

    fun saveDailyScore(context: Context, date: String, score: Int) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_SCORE_PREFIX + date, score.coerceIn(0, 10))
            .apply()
    }

    fun clearDailyScore(context: Context, date: String) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().remove(KEY_SCORE_PREFIX + date).apply()
    }

    fun getSavedDailyScore(context: Context, date: String): Int? {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val key = KEY_SCORE_PREFIX + date
        return if (prefs.contains(key)) prefs.getInt(key, 0).coerceIn(0, 10) else null
    }
}
