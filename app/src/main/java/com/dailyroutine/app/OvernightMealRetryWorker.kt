package com.dailyroutine.app

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.delay

/** Processes only meals whose persisted retry timestamp is due. */
class OvernightMealRetryWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val manager = PlanManager(applicationContext)
        val repository = MealPlanRepository(manager)
        manager.initializeLegacyNutritionRetries()
        val now = System.currentTimeMillis()
        val dueMeals = manager.getPendingOvernightMeals()
            .filter { it.second.nextNutritionRetryAt <= now }
            .sortedWith(compareBy<Pair<String, Meal>> { it.second.nextNutritionRetryAt }.thenBy { it.second.addedTimestamp })
            .take(MAX_MEALS_PER_RUN)

        if (dueMeals.isEmpty()) {
            NutritionRetryScheduler.schedule(applicationContext)
            return Result.success()
        }

        AppLogger.i(TAG, "Processing ${dueMeals.size} due automatic meal estimate retries.")
        var persistenceFailed = false
        for ((date, meal) in dueMeals) {
            when (val loaded = repository.loadDay(date)) {
                is MealPlanResult.Loaded -> Unit
                is MealPlanResult.Failed -> {
                    AppLogger.w(TAG, "Could not read the local meal day $date: ${loaded.errorCode}")
                    persistenceFailed = true
                    break
                }
                MealPlanResult.Saved -> Unit
            }
            val currentMeal = manager.getMealsForDate(date).firstOrNull { it.id == meal.id } ?: continue
            if (!currentMeal.isPendingOvernightRetry || currentMeal.nextNutritionRetryAt > System.currentTimeMillis()) continue
            val result = CalorieSearchEngine.fetchMealNutritionDirect(
                context = applicationContext,
                title = currentMeal.name,
                description = currentMeal.description,
                automaticRetryCategory = currentMeal.mealType,
                mealDate = date
            )

            when (result) {
                is NutritionResult.Success -> {
                    val updated = currentMeal.copy(
                        calories = result.info.calories,
                        nutritionInfo = result.info,
                        isPendingOvernightRetry = false,
                        queuedTimestamp = 0L,
                        manualRetryAttempted = false,
                        nutritionErrorCode = null,
                        nutritionDayRetriesUsed = 0,
                        nutritionOvernightRetriesUsed = 0,
                        nutritionRetryStage = null,
                        nextNutritionRetryAt = 0L,
                        nutritionAutoRetriesExhausted = false,
                        nutritionOvernightWindowStartAt = 0L
                    )
                    if (repository.saveMeal(date, "retry", updated) is MealPlanResult.Failed) {
                        persistenceFailed = true
                        break
                    }
                    AppLogger.i(TAG, "Automatic retry succeeded for meal '${meal.name}' ($date).")
                }
                is NutritionResult.Error -> {
                    val updated: Meal
                    if (result.code in BUDGET_DEFERRED_CODES) {
                        updated = NutritionRetryPolicy.deferForBudget(
                            current = currentMeal,
                            errorCode = result.code,
                            retryAt = result.retryAtMillis ?: 0L,
                            now = now
                        )
                        AppLogger.w(TAG, "Automatic retry for '${meal.name}' deferred until budget reset; attempt counters unchanged.")
                    } else {
                        AppLogger.w(TAG, "Automatic retry failed for '${meal.name}' ($date): ${result.code}")
                        updated = recordFailure(currentMeal, result)
                    }
                    if (repository.saveMeal(date, "retry", updated) is MealPlanResult.Failed) {
                        persistenceFailed = true
                        break
                    }
                }
            }
            delay(1_500L)
        }

        NutritionRetryScheduler.schedule(applicationContext)
        return if (persistenceFailed) Result.retry() else Result.success()
    }

    private fun recordFailure(meal: Meal, result: NutritionResult.Error): Meal {
        val now = System.currentTimeMillis()
        val retryable = result.retryable || result.code in RETRYABLE_CODES
        return if (retryable) {
            NutritionRetryPolicy.afterRetryableFailure(meal, result.code, now)
        } else {
            NutritionRetryPolicy.afterPermanentFailure(meal, result.code)
        }
    }

    companion object {
        private const val TAG = "OvernightMealRetry"
        const val UNIQUE_WORK_NAME = "overnight_meal_nutrition_retry"
        private const val MAX_MEALS_PER_RUN = 4
        private val BUDGET_DEFERRED_CODES = setOf(
            "ai_retry_budget_exhausted", "ai_provider_daily_budget_reached", "ai_budget_unavailable"
        )
        private val RETRYABLE_CODES = setOf(
            "network_error", "ai_provider_busy", "ai_provider_rate_limited", "ai_provider_quota",
            "ai_empty_response", "ai_invalid_response", "ai_daily_limit_reached"
        )

        fun schedule(context: Context) = NutritionRetryScheduler.schedule(context)

        internal fun enqueueDueWork(context: Context) {
            val constraints = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
            val request = OneTimeWorkRequestBuilder<OvernightMealRetryWorker>()
                .setConstraints(constraints)
                .build()
            WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
                UNIQUE_WORK_NAME,
                ExistingWorkPolicy.KEEP,
                request
            )
        }
    }
}
