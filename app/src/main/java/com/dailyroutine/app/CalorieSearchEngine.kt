package com.dailyroutine.app

import android.content.Context
import com.google.gson.Gson
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

sealed class NutritionResult {
    data class Success(val info: MealNutritionInfo, val fromCache: Boolean = false) : NutritionResult()
    data class Error(
        val code: String,
        val message: String,
        val scope: String = "unknown",
        val httpStatus: Int? = null,
        val upstreamStatus: Int? = null,
        val retryable: Boolean = false,
        val retryAtMillis: Long? = null
    ) : NutritionResult()
}

data class AiRequestBudget(
    val usageDate: String,
    val mealType: String,
    val operationKind: String = "edit",
    val mealId: Int? = null,
    val reserve: () -> Boolean,
    val release: () -> Unit
) {
    val inFlightKey: String
        get() = "${usageDate}|${mealType.lowercase().trim()}"
}

object CalorieSearchEngine {
    
    // New namespace invalidates prior entries containing inferred values or zero-as-missing data.
    private const val PREFS_CACHE = "calorie_cache_pref_v7"
    private val NON_USER_RELEASE_CODES = setOf(
        "ai_provider_auth_error",
        "unauthorized",
        "ai_provider_not_configured",
        "ai_provider_daily_budget_reached",
        "ai_provider_unavailable",
        "ai_budget_unavailable"
    )
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val inFlightRequests = InFlightRequestRegistry<String, NutritionResult>()

    fun clearCache(context: Context) {
        context.getSharedPreferences(PREFS_CACHE, Context.MODE_PRIVATE).edit().clear().apply()
        CalorieEstimator.clearSmartCache(context)
    }

    fun getCalories(context: Context, text: String, onResult: (Int) -> Unit) {
        getMealNutrition(context, text, "") { info ->
            onResult(info.calories ?: 0)
        }
    }

    fun getCalories(context: Context, title: String, description: String, onResult: (Int) -> Unit) {
        getMealNutrition(context, title, description) { info ->
            onResult(info.calories ?: 0)
        }
    }

    fun getMealNutrition(context: Context, title: String, description: String, onResult: (MealNutritionInfo) -> Unit) {
        getMealNutritionResult(context, title, description) { result ->
            when (result) {
                is NutritionResult.Success -> onResult(result.info)
                is NutritionResult.Error -> onResult(MealNutritionInfo())
            }
        }
    }

    fun getMealNutritionResult(
        context: Context,
        title: String,
        description: String,
        budget: AiRequestBudget? = null,
        forceFresh: Boolean = false,
        onResult: (NutritionResult) -> Unit
    ) {
        val normalizedTitle = title.lowercase().trim()
        val normalizedDescription = description.lowercase().trim()
        if (normalizedTitle.isEmpty() && normalizedDescription.isEmpty()) {
            onResult(NutritionResult.Success(MealNutritionInfo(), fromCache = true))
            return
        }

        val cacheKey = "v7_nutrition|title=$normalizedTitle|desc=$normalizedDescription"
        val cachedNutrition = findCachedNutrition(context, title, description, cacheKey, forceFresh)
        if (cachedNutrition != null) {
            onResult(NutritionResult.Success(cachedNutrition, fromCache = true))
            return
        }

        val requestKey = buildString {
            append(cacheKey)
            if (forceFresh) append("|forceFresh")
            if (budget != null) append("|budget=${budget.inFlightKey}")
        }
        if (!inFlightRequests.addOrJoin(requestKey, onResult)) return

        if (budget != null) {
            val reserved = try {
                budget.reserve()
            } catch (_: Exception) {
                false
            }
            if (!reserved) {
                inFlightRequests.complete(
                    requestKey,
                    NutritionResult.Error(
                        "ai_daily_limit_reached",
                        "The fresh-estimate allowance for ${budget.mealType} on ${budget.usageDate} is used. This allowance stays with that date and does not reset or transfer.",
                        scope = "user_budget"
                    )
                )
                return
            }
        }

        val cache = context.getSharedPreferences(PREFS_CACHE, Context.MODE_PRIVATE)
        scope.launch {
            val result = try {
                when (val geminiResult = GeminiClient.getNutritionResultForMeal(
                    title = normalizedTitle,
                    description = normalizedDescription,
                    context = context.applicationContext,
                    requestMealDate = budget?.usageDate,
                    requestMealCategory = budget?.mealType,
                    requestOperationKind = budget?.operationKind,
                    requestMealId = budget?.mealId
                )) {
                    is GeminiResult.Success -> {
                        val info = CalorieEstimator.enrichMealNutrition(geminiResult.data)
                        if (!info.hasAnyNutrition()) {
                            NutritionResult.Error(
                                "ai_empty_response",
                                "AI returned no usable nutrition values. The meal can be retried.",
                                scope = "provider",
                                retryable = true
                            )
                        } else {
                            val jsonStr = Gson().toJson(info)
                            cache.edit().putString(cacheKey, jsonStr).apply()
                            CalorieEstimator.saveLearnedMeal(context, title, description, info)
                            NutritionResult.Success(info, fromCache = false)
                        }
                    }
                    is GeminiResult.Error -> NutritionResult.Error(
                        code = geminiResult.code,
                        message = geminiResult.message,
                        scope = geminiResult.scope,
                        httpStatus = geminiResult.httpStatus,
                        upstreamStatus = geminiResult.upstreamStatus,
                        retryable = geminiResult.retryable,
                        retryAtMillis = geminiResult.retryAtMillis
                    )
                }
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: Exception) {
                NutritionResult.Error(
                    "nutrition_lookup_failed",
                    exception.message ?: "Nutrition lookup failed. Please try again.",
                    scope = "network",
                    retryable = true
                )
            }
            if (budget != null && result is NutritionResult.Error && result.code in NON_USER_RELEASE_CODES) {
                runCatching { budget.release() }
            }
            inFlightRequests.complete(requestKey, result)
        }
    }

    internal fun findCachedNutrition(
        context: Context,
        title: String,
        description: String,
        cacheKey: String,
        forceFresh: Boolean
    ): MealNutritionInfo? {
        if (forceFresh) return null

        val learnedLocally = CalorieEstimator.getLearnedMealNutrition(context, title, description)
        if (learnedLocally != null && learnedLocally.hasAnyNutrition()) return learnedLocally

        val cache = context.getSharedPreferences(PREFS_CACHE, Context.MODE_PRIVATE)
        val cachedJson = cache.getString(cacheKey, null) ?: return null
        return try {
            val cachedNutrition = Gson().fromJson(cachedJson, MealNutritionInfo::class.java)
            if (cachedNutrition != null && cachedNutrition.hasAnyNutrition()) {
                cache.edit().putString(cacheKey, Gson().toJson(cachedNutrition)).apply()
                CalorieEstimator.saveLearnedMeal(context, title, description, cachedNutrition)
                cachedNutrition
            } else {
                cache.edit().remove(cacheKey).apply()
                null
            }
        } catch (_: Exception) {
            null
        }
    }

    fun getMealNutritionWithRetries(
        context: Context,
        title: String,
        description: String,
        maxImmediateRetries: Int = 1,
        budget: AiRequestBudget? = null,
        forceFresh: Boolean = false,
        onResult: (NutritionResult) -> Unit
    ) {
        var attemptsMade = 0
        var lastAttemptFailure: NutritionResult.Error? = null
        var budgetReserved = false
        // Reserve at most once per logical retry group and defer release until final failure.
        val groupBudget = budget?.copy(
            reserve = {
                if (budgetReserved) {
                    true
                } else {
                    budget.reserve().also { allowed -> if (allowed) budgetReserved = true }
                }
            },
            release = {}
        )
        fun releaseIfUnused(error: NutritionResult.Error) {
            if (budget != null && budgetReserved && error.code in NON_USER_RELEASE_CODES) {
                budgetReserved = false
                runCatching { budget.release() }
            }
        }
        fun attemptFetch() {
            attemptsMade++
            getMealNutritionResult(context, title, description, groupBudget, forceFresh) { result ->
                when (result) {
                    is NutritionResult.Success -> onResult(result)
                    is NutritionResult.Error -> {
                        if (result.code == "ai_daily_limit_reached" && attemptsMade > 1) {
                            // Earlier network attempts already used today's allowance. Preserve
                            // the real failure so callers can save the meal in the retry queue.
                            val finalError = lastAttemptFailure ?: result
                            releaseIfUnused(finalError)
                            onResult(finalError)
                            return@getMealNutritionResult
                        }
                        if (!result.retryable || attemptsMade >= maxImmediateRetries) {
                            releaseIfUnused(result)
                            onResult(result)
                        } else {
                            lastAttemptFailure = result
                            scope.launch {
                                kotlinx.coroutines.delay(800L * attemptsMade)
                                attemptFetch()
                            }
                        }
                    }
                }
            }
        }
        attemptFetch()
    }

    suspend fun fetchMealNutritionDirect(
        context: Context,
        title: String,
        description: String,
        budget: AiRequestBudget? = null,
        automaticRetryCategory: String? = null,
        mealDate: String? = null
    ): NutritionResult {
        val normalizedTitle = title.lowercase().trim()
        val normalizedDescription = description.lowercase().trim()
        if (normalizedTitle.isEmpty() && normalizedDescription.isEmpty()) {
            return NutritionResult.Success(MealNutritionInfo(), fromCache = true)
        }

        val learnedLocally = CalorieEstimator.getLearnedMealNutrition(context, title, description)
        if (learnedLocally != null && learnedLocally.hasAnyNutrition()) {
            return NutritionResult.Success(learnedLocally, fromCache = true)
        }

        if (budget != null) {
            val reserved = try {
                budget.reserve()
            } catch (_: Exception) {
                false
            }
            if (!reserved) {
                return NutritionResult.Error(
                    "ai_daily_limit_reached",
                    "The fresh-estimate allowance for ${budget.mealType} on ${budget.usageDate} is used. The meal remains queued for an automatic retry using its separate date-keyed retry allowance."
                )
            }
        }

        val result = when (val geminiResult = GeminiClient.getNutritionResultForMeal(
            title = normalizedTitle,
            description = normalizedDescription,
            context = context.applicationContext,
            automaticRetryCategory = automaticRetryCategory,
            requestMealDate = mealDate,
            requestMealCategory = budget?.mealType ?: automaticRetryCategory,
            requestOperationKind = budget?.operationKind,
            requestMealId = budget?.mealId
        )) {
            is GeminiResult.Success -> {
                val info = CalorieEstimator.enrichMealNutrition(geminiResult.data)
                if (!info.hasAnyNutrition()) {
                    NutritionResult.Error(
                        "ai_empty_response",
                        "AI returned no usable nutrition values. The meal can be retried.",
                        scope = "provider",
                        retryable = true
                    )
                } else {
                    val cacheKey = "v7_nutrition|title=$normalizedTitle|desc=$normalizedDescription"
                    val cache = context.getSharedPreferences(PREFS_CACHE, Context.MODE_PRIVATE)
                    cache.edit().putString(cacheKey, Gson().toJson(info)).apply()
                    CalorieEstimator.saveLearnedMeal(context, title, description, info)
                    NutritionResult.Success(info, fromCache = false)
                }
            }
            is GeminiResult.Error -> NutritionResult.Error(
                code = geminiResult.code,
                message = geminiResult.message,
                scope = geminiResult.scope,
                httpStatus = geminiResult.httpStatus,
                upstreamStatus = geminiResult.upstreamStatus,
                retryable = geminiResult.retryable,
                retryAtMillis = geminiResult.retryAtMillis
            )
        }
        if (budget != null && result is NutritionResult.Error && result.code in NON_USER_RELEASE_CODES) {
            runCatching { budget.release() }
        }
        return result
    }

    fun calculateActiveBurn(context: Context, steps: Int, weight: Double): Double {
        return WellnessEngine.calculateActiveBurn(context, steps, weight)
    }
}
