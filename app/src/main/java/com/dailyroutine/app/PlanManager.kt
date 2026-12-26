package com.dailyroutine.app

import android.content.Context
import android.content.SharedPreferences
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.util.*
import java.util.concurrent.atomic.AtomicInteger

data class TemplateApplyResult(
    val applied: Boolean,
    val conflictRange: AppliedTemplateRange? = null,
    val appliedEndDate: String? = null,
    val failureReason: String? = null
)

enum class MealTemplateConflictResolution { PROMPT, REPLACE_EXISTING, KEEP_EXISTING }

internal const val MAX_MEALS_PER_CATEGORY_PER_DAY = 2

class PlanManager(context: Context) {
    private val appContext = context.applicationContext
    private val database = RoutinelyDatabase.getInstance(appContext)
    private val planDao = database.planRecordDao()
    private val prefs: SharedPreferences = context.getSharedPreferences("plans_pref", Context.MODE_PRIVATE)
    private val gson = Gson()
    private val dateFormatter = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    private val mealTemplateManager by lazy {
        TemplateManager(
            lock = LOCK,
            readTemplates = ::getMealTemplates,
            writeTemplates = ::saveMealTemplates,
            readRanges = ::getAppliedMealTemplateRanges,
            writeRanges = ::saveAppliedMealTemplateRanges,
            copyWithName = { template, name -> template.copy(name = name) }
        )
    }
    private val workoutTemplateManager by lazy {
        TemplateManager(
            lock = LOCK,
            readTemplates = ::getWorkoutTemplates,
            writeTemplates = ::saveWorkoutTemplates,
            readRanges = ::getAppliedWorkoutTemplateRanges,
            writeRanges = ::saveAppliedWorkoutTemplateRanges,
            copyWithName = { template, name -> template.copy(name = name) }
        )
    }

    companion object {
        private const val KEY_DIET_CALENDAR = "diet_calendar_data"
        private const val KEY_WORKOUT_CALENDAR = "workout_calendar_data"
        private const val KEY_MEAL_TEMPLATES = "meal_templates"
        private const val KEY_WORKOUT_TEMPLATES = "workout_templates"
        private const val KEY_APPLIED_MEAL_TEMPLATE_RANGES = "applied_meal_template_ranges"
        private const val KEY_APPLIED_WORKOUT_TEMPLATE_RANGES = "applied_workout_template_ranges"
        private const val KEY_ROOM_PLAN_MIGRATED = "room_plan_records_migrated_v1"
        private const val TYPE_MEAL = "meal"
        private const val TYPE_WORKOUT = "workout"
        private const val TYPE_MEAL_TEMPLATE = "meal_template"
        private const val TYPE_WORKOUT_TEMPLATE = "workout_template"
        private const val TYPE_MEAL_TEMPLATE_RANGE = "meal_template_range"
        private const val TYPE_WORKOUT_TEMPLATE_RANGE = "workout_template_range"

        private val LOCK = Any()
        private val idSequence = AtomicInteger((System.currentTimeMillis() and 0x3FFFFFFFL).toInt().coerceAtLeast(1))

        internal fun resetPlanCacheForTests() {
            synchronized(LOCK) { PlanCache.diet = null; PlanCache.workout = null }
        }

        internal fun invalidateSharedPlanCacheAfterRestore() {
            synchronized(LOCK) { PlanCache.diet = null; PlanCache.workout = null }
        }
    }

    private object PlanCache {
        @Volatile var diet: DietPlan? = null
        @Volatile var workout: WorkoutPlan? = null
    }

    // --- Calendar-Based Diet Plan Management ---

    init {
        migrateLegacyPlansToRoom()
    }

    fun clearDietData() {
        synchronized(LOCK) {
            PlanCache.diet = null
            runRoom { planDao.replaceType(TYPE_MEAL, emptyList()) }
            runRoom { planDao.replaceType(TYPE_MEAL_TEMPLATE, emptyList()) }
            runRoom { planDao.replaceType(TYPE_MEAL_TEMPLATE_RANGE, emptyList()) }
            prefs.edit().remove(KEY_DIET_CALENDAR).remove(KEY_MEAL_TEMPLATES)
                .remove(KEY_APPLIED_MEAL_TEMPLATE_RANGES).remove("unsynced_meal_drafts").apply()
        }
    }

    /** Drop shared in-memory snapshots after a Room archive restore. */
    fun invalidatePlanCacheAfterRestore() {
        invalidateSharedPlanCacheAfterRestore()
    }

    fun clearWorkoutData() {
        synchronized(LOCK) {
            PlanCache.workout = null
            runRoom { planDao.replaceType(TYPE_WORKOUT, emptyList()) }
            runRoom { planDao.replaceType(TYPE_WORKOUT_TEMPLATE, emptyList()) }
            runRoom { planDao.replaceType(TYPE_WORKOUT_TEMPLATE_RANGE, emptyList()) }
            prefs.edit()
            .remove(KEY_WORKOUT_CALENDAR)
            .remove(KEY_WORKOUT_TEMPLATES)
            .remove(KEY_APPLIED_WORKOUT_TEMPLATE_RANGES)
            .apply()
        }
    }

    private fun getFullDietPlan(): DietPlan {
        synchronized(LOCK) {
            if (PlanCache.diet != null) {
                return PlanCache.diet!!
            }
            val plan = DietPlan()
            runRoom { planDao.getByType(TYPE_MEAL) }.forEach { row ->
                val meal = runCatching { gson.fromJson(row.payloadJson, Meal::class.java) }.getOrNull() ?: return@forEach
                plan.dailyMeals.getOrPut(row.recordDate ?: return@forEach) { mutableListOf() }.add(meal)
            }
            plan.dailyMeals.values.forEach { it.sortBy { meal -> meal.addedTimestamp } }
            PlanCache.diet = plan
            return plan
        }
    }

    fun getMealsForDate(date: String): MutableList<Meal> {
        synchronized(LOCK) {
            return getFullDietPlan().dailyMeals[date] ?: mutableListOf()
        }
    }

    fun isFutureTemplateMeal(meal: Meal, date: String, today: String = LocalDate.now().toString()): Boolean =
        meal.isTemplateMeal && date > today

    fun getAllDietMealsByDate(): Map<String, List<Meal>> {
        synchronized(LOCK) {
            return getFullDietPlan().dailyMeals.toMap()
        }
    }

    fun replaceMealDayLocally(date: String, meals: List<Meal>) {
        synchronized(LOCK) {
            val plan = getFullDietPlan()
            if (meals.isEmpty()) plan.dailyMeals.remove(date) else plan.dailyMeals[date] = meals.toMutableList()
            PlanCache.diet = plan
            persistDietPlan(plan)
        }
    }

    fun saveMealTemplateLocally(template: MealTemplate) {
        val current = getMealTemplates().toMutableList()
        val index = current.indexOfFirst { it.id == template.id }
        if (index >= 0) current[index] = template else current.add(template)
        saveMealTemplates(current)
    }

    private fun saveFullDietPlan(plan: DietPlan) {
        synchronized(LOCK) {
            PlanCache.diet = plan
            persistDietPlan(plan)
        }
    }

    private fun persistDietPlan(plan: DietPlan) {
        val rows = plan.dailyMeals.flatMap { (date, meals) ->
            meals.mapIndexed { index, meal ->
                PlanRecordEntity("$TYPE_MEAL|$date|${meal.id}", TYPE_MEAL, date, index, gson.toJson(meal))
            }
        }
        runRoom { planDao.replaceType(TYPE_MEAL, rows) }
    }

    fun saveMealForDate(date: String, meal: Meal) {
        synchronized(LOCK) {
            val plan = getFullDietPlan()
            val list = plan.dailyMeals.getOrPut(date) { mutableListOf() }
            val idx = list.indexOfFirst { it.id == meal.id }
            if (idx >= 0) list[idx] = meal else list.add(meal)

            saveFullDietPlan(plan)
        }
    }

    fun deleteMealForDate(date: String, meal: Meal) {
        synchronized(LOCK) {
            val plan = getFullDietPlan()
            val removed = plan.dailyMeals[date]?.removeIf { it.id == meal.id } == true
            if (!removed) return
            if (plan.dailyMeals[date].isNullOrEmpty()) {
                plan.dailyMeals.remove(date)
            }
            saveFullDietPlan(plan)
        }
    }

    private fun aiTokenKey(date: String, mealType: String) = "ai_token_v1|$date|${mealType.lowercase().trim()}"

    fun getAiTokenCount(date: String, mealType: String): Int {
        synchronized(LOCK) {
            return prefs.getInt(aiTokenKey(date, mealType), 0)
        }
    }

    fun incrementAiTokenCount(date: String, mealType: String) {
        synchronized(LOCK) {
            val key = aiTokenKey(date, mealType)
            prefs.edit().putInt(key, prefs.getInt(key, 0) + 1).apply()
        }
    }

    fun getAiOperationCount(date: String, mealType: String, operationKind: String): Int {
        val key = "ai_kind_v1|$date|${mealType.lowercase().trim()}|$operationKind"
        synchronized(LOCK) { return prefs.getInt(key, 0) }
    }

    fun tryReserveAiToken(date: String, mealType: String, baseTokenLimit: Int = 9, operationKind: String = "edit"): Boolean {
        if (mealType.isBlank()) return false
        synchronized(LOCK) {
            val tokenKey = aiTokenKey(date, mealType)
            val usedTokens = prefs.getInt(tokenKey, 0)
            if (usedTokens >= baseTokenLimit) return false
            val kindKey = "ai_kind_v1|$date|${mealType.lowercase().trim()}|$operationKind"
            val usedKind = prefs.getInt(kindKey, 0)
            val kindLimit = when (operationKind) {
                "add" -> 2
                "replacement" -> 1
                else -> 6
            }
            if (usedKind >= kindLimit) return false
            prefs.edit().putInt(tokenKey, usedTokens + 1).putInt(kindKey, usedKind + 1).apply()
            return true
        }
    }

    fun releaseAiTokenReservation(date: String, mealType: String, operationKind: String = "edit") {
        synchronized(LOCK) {
            val key = aiTokenKey(date, mealType)
            val current = prefs.getInt(key, 0)
            val kindKey = "ai_kind_v1|$date|${mealType.lowercase().trim()}|$operationKind"
            val kindCurrent = prefs.getInt(kindKey, 0)
            if (current > 0) prefs.edit().putInt(key, current - 1).apply()
            if (kindCurrent > 0) prefs.edit().putInt(kindKey, kindCurrent - 1).apply()
        }
    }

    fun createAiRequestBudget(date: String, mealType: String, operationKind: String = "edit", mealId: Int? = null): AiRequestBudget {
        return AiRequestBudget(
            usageDate = date,
            mealType = mealType,
            operationKind = operationKind,
            mealId = mealId,
            reserve = { tryReserveAiToken(date, mealType, operationKind = operationKind) },
            release = { releaseAiTokenReservation(date, mealType, operationKind) }
        )
    }

    fun isAiTokenLimitReached(date: String, mealType: String, baseTokenLimit: Int = 9): Boolean {
        synchronized(LOCK) {
            val usedTokens = prefs.getInt(aiTokenKey(date, mealType), 0)
            val maxAllowedTokens = baseTokenLimit
            return usedTokens >= maxAllowedTokens
        }
    }

    private fun addDaysToDate(dateStr: String, days: Int): String {
        return try {
            val cal = Calendar.getInstance().apply {
                time = dateFormatter.parse(dateStr) ?: Date()
                add(Calendar.DAY_OF_YEAR, days)
            }
            dateFormatter.format(cal.time)
        } catch (_: Exception) {
            dateStr
        }
    }

    fun hasMealsForDate(date: String): Boolean {
        return !getFullDietPlan().dailyMeals[date].isNullOrEmpty()
    }

    fun getMealCountForCategory(date: String, mealType: String, excludeMealId: Int? = null): Int {
        synchronized(LOCK) {
            val meals = getMealsForDate(date)
            return meals.count { meal ->
                !meal.isWaterIntakeSummary &&
                    meal.mealType.equals(mealType, ignoreCase = true) &&
                    (excludeMealId == null || meal.id != excludeMealId)
            }
        }
    }

    fun isCategoryLimitReached(
        date: String,
        mealType: String,
        excludeMealId: Int? = null,
        maxLimit: Int = MAX_MEALS_PER_CATEGORY_PER_DAY
    ): Boolean {
        return getMealCountForCategory(date, mealType, excludeMealId) >= maxLimit
    }

    fun getPendingOvernightMeals(): List<Pair<String, Meal>> {
        synchronized(LOCK) {
            val result = mutableListOf<Pair<String, Meal>>()
            val allMeals = getAllDietMealsByDate()
            for ((date, meals) in allMeals) {
                for (meal in meals) {
                    if (!meal.isWaterIntakeSummary && meal.isPendingOvernightRetry && !meal.name.isBlank()) {
                        result.add(Pair(date, meal))
                    }
                }
            }
            return result.sortedWith(compareBy<Pair<String, Meal>> { it.second.nextNutritionRetryAt }.thenBy { it.second.addedTimestamp })
        }
    }

    fun initializeLegacyNutritionRetries(now: Long = System.currentTimeMillis()) {
        synchronized(LOCK) {
            val plan = getFullDietPlan()
            var changed = false
            for ((_, list) in plan.dailyMeals) {
                for (index in list.indices) {
                    val meal = list[index]
                    if (meal.isPendingOvernightRetry && meal.nextNutritionRetryAt <= 0L && !meal.nutritionAutoRetriesExhausted) {
                        list[index] = meal.copy(
                            nutritionRetryStage = meal.nutritionRetryStage ?: "day",
                            nextNutritionRetryAt = now,
                            nutritionDayRetriesUsed = meal.nutritionDayRetriesUsed.coerceAtMost(2)
                        )
                        changed = true
                    }
                }
            }
            if (changed) saveFullDietPlan(plan)
        }
    }

    fun getMealsWithNutritionTextErrors(): List<Pair<String, Meal>> {
        synchronized(LOCK) {
            return getAllDietMealsByDate().flatMap { (date, meals) ->
                meals.filter { !it.isWaterIntakeSummary && it.nutritionErrorCode in setOf("ai_payload_too_large", "ai_content_blocked") }
                    .map { date to it }
            }.sortedWith(
                compareBy<Pair<String, Meal>> {
                    it.second.addedTimestamp.takeIf { timestamp -> timestamp > 0L }
                        ?: (parseDate(it.first).timeInMillis + (it.second.hour * 60L + it.second.minute) * 60_000L)
                }.thenBy { it.first }.thenBy { it.second.id }
            )
        }
    }

    fun updateMealRetryState(
        date: String,
        mealId: Int,
        expectedName: String,
        expectedDescription: String,
        transform: (Meal) -> Meal
    ): Meal? {
        synchronized(LOCK) {
            val plan = getFullDietPlan()
            val list = plan.dailyMeals[date] ?: return null
            val idx = list.indexOfFirst { it.id == mealId }
            if (idx < 0) return null
            val meal = list[idx]
            if (meal.name != expectedName || meal.description != expectedDescription || !meal.isPendingOvernightRetry) return null
            val updated = transform(meal)
            list[idx] = updated
            saveFullDietPlan(plan)
            return updated
        }
    }

    fun updateMealNutrition(
        date: String,
        mealId: Int,
        info: MealNutritionInfo,
        markPendingFalse: Boolean = true,
        expectedName: String? = null,
        expectedDescription: String? = null
    ): Boolean {
        if (!info.hasAnyNutrition()) return false
        synchronized(LOCK) {
            val plan = getFullDietPlan()
            val list = plan.dailyMeals[date] ?: return false
            val idx = list.indexOfFirst { it.id == mealId }
            if (idx < 0) return false

            val existingMeal = list[idx]
            if ((expectedName != null && existingMeal.name != expectedName) ||
                (expectedDescription != null && existingMeal.description != expectedDescription) ||
                (markPendingFalse && !existingMeal.isPendingOvernightRetry)
            ) return false
            val updatedMeal = existingMeal.copy(
                calories = info.calories ?: existingMeal.calories,
                nutritionInfo = info,
                nutritionErrorCode = null,
                isPendingOvernightRetry = if (markPendingFalse) false else existingMeal.isPendingOvernightRetry,
                nutritionDayRetriesUsed = 0,
                nutritionOvernightRetriesUsed = 0,
                nutritionRetryStage = null,
                nextNutritionRetryAt = 0L,
                nutritionAutoRetriesExhausted = false,
                nutritionOvernightWindowStartAt = 0L,
                queuedTimestamp = 0L,
                manualRetryAttempted = false
            )
            list[idx] = updatedMeal
            saveFullDietPlan(plan)
            return true
        }
    }

    fun saveEstimatedNutrition(date: String, mealId: Int, info: MealNutritionInfo): Boolean {
        if (!info.hasAnyNutrition()) return false
        synchronized(LOCK) {
            val plan = getFullDietPlan()
            val meals = plan.dailyMeals[date] ?: return false
            val index = meals.indexOfFirst { it.id == mealId }
            if (index < 0) return false
            meals[index] = meals[index].copy(calories = info.calories, nutritionInfo = info, nutritionErrorCode = null)
            saveFullDietPlan(plan)
            return true
        }
    }

    private fun getMealTemplates(): MutableList<MealTemplate> {
        return runRoom { planDao.getByType(TYPE_MEAL_TEMPLATE) }.mapNotNull { row ->
            runCatching { gson.fromJson(row.payloadJson, MealTemplate::class.java) }.getOrNull()
        }.toMutableList()
    }

    private fun saveMealTemplates(templates: List<MealTemplate>) {
        val rows = templates.mapIndexed { index, template ->
            PlanRecordEntity("$TYPE_MEAL_TEMPLATE|${template.id}", TYPE_MEAL_TEMPLATE, null, index, gson.toJson(template))
        }
        runRoom { planDao.replaceType(TYPE_MEAL_TEMPLATE, rows) }
    }

    fun listMealTemplates(): List<MealTemplate> = mealTemplateManager.list()

    fun cacheBackendMealTemplateCatalog(
        templates: List<MealTemplate>,
        ranges: List<AppliedTemplateRange>,
        rangesInitialized: Boolean = true
    ) {
        synchronized(LOCK) {
            saveMealTemplates(templates)
            val rangesToCache = if (rangesInitialized) ranges else {
                val templateIds = templates.map { it.id }.toSet()
                getAppliedMealTemplateRanges().filter { it.templateId in templateIds }
            }
            saveAppliedMealTemplateRanges(rangesToCache)
        }
    }

    fun createMealTemplateFromRange(name: String, startDate: String, endDate: String, allowEmpty: Boolean): Boolean {
        return mealTemplateManager.createFromRange(
            name, startDate, endDate, allowEmpty,
            itemsForDate = { date -> getMealsForDate(date).filterNot { it.isWaterIntakeSummary } },
            copyItem = { it.copy() },
            createTemplate = { cleanName, duration, payload ->
                MealTemplate(UUID.randomUUID().toString(), cleanName, duration, payload)
            }
        )
    }

    fun renameMealTemplate(templateId: String, newName: String): Boolean {
        return mealTemplateManager.rename(templateId, newName)
    }

    fun deleteMealTemplate(templateId: String) {
        mealTemplateManager.delete(templateId)
    }

    private fun getAppliedMealTemplateRanges(): MutableList<AppliedTemplateRange> {
        return runRoom { planDao.getByType(TYPE_MEAL_TEMPLATE_RANGE) }.mapNotNull { row ->
            runCatching { gson.fromJson(row.payloadJson, AppliedTemplateRange::class.java) }.getOrNull()
        }.toMutableList()
    }

    private fun saveAppliedMealTemplateRanges(ranges: List<AppliedTemplateRange>) {
        val rows = ranges.mapIndexed { index, range ->
            val key = "${range.templateId}|${range.startDate}|${range.endDate}"
            PlanRecordEntity("$TYPE_MEAL_TEMPLATE_RANGE|$key", TYPE_MEAL_TEMPLATE_RANGE, range.startDate, index, gson.toJson(range))
        }
        runRoom { planDao.replaceType(TYPE_MEAL_TEMPLATE_RANGE, rows) }
    }

    fun listAppliedMealTemplateRanges(): List<AppliedTemplateRange> {
        return getAppliedMealTemplateRanges().sortedBy { it.startDate }
    }

    fun removeAppliedMealTemplateRange(startDate: String, endDate: String): Boolean {
        synchronized(LOCK) {
            val ranges = getAppliedMealTemplateRanges().toMutableList()
            val removed = ranges.removeAll { it.startDate == startDate && it.endDate == endDate }
            if (removed) {
                saveAppliedMealTemplateRanges(ranges)
            }
            return removed
        }
    }

    fun isDateInAppliedMealTemplateRange(date: String): Boolean {
        val day = parseDate(date)
        return getAppliedMealTemplateRanges().any { range ->
            val start = parseDate(range.startDate)
            val end = parseDate(range.endDate)
            !day.before(start) && !day.after(end)
        }
    }

    fun getMealTemplateOverlaps(templateId: String, startDate: String, endDate: String): List<Pair<String, Meal>> {
        val template = listMealTemplates().firstOrNull { it.id == templateId } ?: return emptyList()
        val start = runCatching { LocalDate.parse(startDate) }.getOrNull() ?: return emptyList()
        val end = runCatching { LocalDate.parse(endDate) }.getOrNull() ?: return emptyList()
        return buildList {
            var date = start
            var offset = 0
            while (!date.isAfter(end)) {
                val incoming = template.mealsByDayOffset[offset % template.durationDays].orEmpty()
                if (incoming.isEmpty()) {
                    date = date.plusDays(1)
                    offset++
                    continue
                }
                getMealsForDate(date.toString()).filterNot { it.isWaterIntakeSummary }
                    .forEach { add(date.toString() to it) }
                date = date.plusDays(1)
                offset++
            }
        }
    }

    fun applyMealTemplateToRange(
        templateId: String,
        startDate: String,
        endDate: String,
        resolution: MealTemplateConflictResolution = MealTemplateConflictResolution.PROMPT
    ): TemplateApplyResult {
        return mealTemplateManager.applyToRange(
            templateId, startDate, endDate,
            copyItem = {
                it.copy(
                    id = generateItemId(),
                    addedTimestamp = System.currentTimeMillis(),
                    queuedTimestamp = if (it.isPendingOvernightRetry) System.currentTimeMillis() else 0L,
                    manualRetryAttempted = false,
                    nutritionDayRetriesUsed = 0,
                    nutritionOvernightRetriesUsed = 0,
                    nutritionRetryStage = if (it.isPendingOvernightRetry) "day" else null,
                    nextNutritionRetryAt = if (it.isPendingOvernightRetry) System.currentTimeMillis() else 0L,
                    nutritionAutoRetriesExhausted = false,
                    nutritionOvernightWindowStartAt = 0L,
                    isTemplateMeal = true,
                    calories = null,
                    nutritionInfo = null,
                    isPendingOvernightRetry = false,
                    nutritionErrorCode = null
                )
            },
            saveCopiedItemsByDate = { copiedByDate ->
                val plan = getFullDietPlan()
                if (resolution == MealTemplateConflictResolution.REPLACE_EXISTING) {
                    copiedByDate.keys.forEach { date ->
                        val localWaterSummaries = plan.dailyMeals[date].orEmpty().filter { it.isWaterIntakeSummary }
                        if (localWaterSummaries.isEmpty()) plan.dailyMeals.remove(date)
                        else plan.dailyMeals[date] = localWaterSummaries.toMutableList()
                    }
                }
                copiedByDate.forEach { (date, meals) ->
                    plan.dailyMeals.getOrPut(date) { mutableListOf() }.addAll(meals)
                }
                saveFullDietPlan(plan)
            },
            validateCopiedItems = { copiedByDate ->
                val plan = getFullDietPlan()
                var failureReason: String? = null
                for ((date, copiedMeals) in copiedByDate) {
                    val existingMeals = if (resolution == MealTemplateConflictResolution.REPLACE_EXISTING) emptyList()
                    else plan.dailyMeals[date].orEmpty().filterNot { it.isWaterIntakeSummary }
                    val categories = (existingMeals + copiedMeals.filterNot { it.isWaterIntakeSummary })
                        .groupingBy { it.mealType.lowercase(Locale.US).trim() }
                        .eachCount()
                    val exceededCategory = categories.entries.firstOrNull {
                        it.value > MAX_MEALS_PER_CATEGORY_PER_DAY
                    }?.key
                    if (exceededCategory != null) {
                        val categoryLabel = exceededCategory.replaceFirstChar { it.uppercase(Locale.US) }
                        failureReason = "Applying this template would exceed the limit of $MAX_MEALS_PER_CATEGORY_PER_DAY $categoryLabel meals on $date. Remove or reschedule meals first."
                        break
                    }
                }
                failureReason
            },
            transformCopiedItems = { copiedByDate ->
                if (resolution != MealTemplateConflictResolution.KEEP_EXISTING) copiedByDate
                else copiedByDate.mapValues { (date, incoming) ->
                    val existingCounts = getMealsForDate(date).filterNot { it.isWaterIntakeSummary }
                        .groupingBy { it.mealType.lowercase(Locale.US).trim() }.eachCount().toMutableMap()
                    incoming.filter { meal ->
                        val category = meal.mealType.lowercase(Locale.US).trim()
                        val used = existingCounts[category] ?: 0
                        if (used >= MAX_MEALS_PER_CATEGORY_PER_DAY) false
                        else { existingCounts[category] = used + 1; true }
                    }
                }
            },
            resolveRangeConflicts = resolution != MealTemplateConflictResolution.PROMPT,
            replaceConflictingRangeMarkers = resolution == MealTemplateConflictResolution.REPLACE_EXISTING
        )
    }

    // --- Calendar-Based Workout Plan Management ---

    private fun getFullWorkoutPlan(): WorkoutPlan {
        synchronized(LOCK) {
            PlanCache.workout?.let { return it }
            val plan = WorkoutPlan()
            runRoom { planDao.getByType(TYPE_WORKOUT) }.forEach { row ->
                val exercise = runCatching { gson.fromJson(row.payloadJson, Exercise::class.java) }.getOrNull() ?: return@forEach
                plan.dailyExercises.getOrPut(row.recordDate ?: return@forEach) { mutableListOf() }.add(exercise)
            }
            PlanCache.workout = plan
            return plan
        }
    }

    fun getExercisesForDate(date: String): MutableList<Exercise> {
        synchronized(LOCK) {
            return getFullWorkoutPlan().dailyExercises[date] ?: mutableListOf()
        }
    }

    private fun saveFullWorkoutPlan(plan: WorkoutPlan) {
        synchronized(LOCK) {
            PlanCache.workout = plan
            val rows = plan.dailyExercises.flatMap { (date, exercises) ->
                exercises.mapIndexed { index, exercise ->
                    PlanRecordEntity("$TYPE_WORKOUT|$date|${exercise.id}", TYPE_WORKOUT, date, index, gson.toJson(exercise))
                }
            }
            runRoom { planDao.replaceType(TYPE_WORKOUT, rows) }
        }
    }

    fun saveExerciseForDate(date: String, ex: Exercise) {
        synchronized(LOCK) {
            val plan = getFullWorkoutPlan()
            val list = plan.dailyExercises.getOrPut(date) { mutableListOf() }
            val idx = list.indexOfFirst { it.id == ex.id }
            if (idx >= 0) list[idx] = ex else list.add(ex)
            saveFullWorkoutPlan(plan)
        }
    }

    fun deleteExerciseForDate(date: String, ex: Exercise) {
        synchronized(LOCK) {
            val plan = getFullWorkoutPlan()
            plan.dailyExercises[date]?.removeIf { it.id == ex.id }
            if (plan.dailyExercises[date].isNullOrEmpty()) {
                plan.dailyExercises.remove(date)
            }
            saveFullWorkoutPlan(plan)
        }
    }

    fun hasExercisesForDate(date: String): Boolean {
        return !getFullWorkoutPlan().dailyExercises[date].isNullOrEmpty()
    }

    private fun getWorkoutTemplates(): MutableList<WorkoutTemplate> {
        return runRoom { planDao.getByType(TYPE_WORKOUT_TEMPLATE) }.mapNotNull { row ->
            runCatching { gson.fromJson(row.payloadJson, WorkoutTemplate::class.java) }.getOrNull()
        }.toMutableList()
    }

    private fun saveWorkoutTemplates(templates: List<WorkoutTemplate>) {
        val rows = templates.mapIndexed { index, template ->
            PlanRecordEntity("$TYPE_WORKOUT_TEMPLATE|${template.id}", TYPE_WORKOUT_TEMPLATE, null, index, gson.toJson(template))
        }
        runRoom { planDao.replaceType(TYPE_WORKOUT_TEMPLATE, rows) }
    }

    fun listWorkoutTemplates(): List<WorkoutTemplate> = workoutTemplateManager.list()

    fun createWorkoutTemplateFromRange(name: String, startDate: String, endDate: String, allowEmpty: Boolean): Boolean {
        return workoutTemplateManager.createFromRange(
            name, startDate, endDate, allowEmpty,
            itemsForDate = ::getExercisesForDate,
            copyItem = { it.copy() },
            createTemplate = { cleanName, duration, payload ->
                WorkoutTemplate(UUID.randomUUID().toString(), cleanName, duration, payload)
            }
        )
    }

    fun renameWorkoutTemplate(templateId: String, newName: String): Boolean {
        return workoutTemplateManager.rename(templateId, newName)
    }

    fun deleteWorkoutTemplate(templateId: String) {
        workoutTemplateManager.delete(templateId)
    }

    private fun getAppliedWorkoutTemplateRanges(): MutableList<AppliedTemplateRange> {
        return runRoom { planDao.getByType(TYPE_WORKOUT_TEMPLATE_RANGE) }.mapNotNull { row ->
            runCatching { gson.fromJson(row.payloadJson, AppliedTemplateRange::class.java) }.getOrNull()
        }.toMutableList()
    }

    private fun saveAppliedWorkoutTemplateRanges(ranges: List<AppliedTemplateRange>) {
        val rows = ranges.mapIndexed { index, range ->
            val key = "${range.templateId}|${range.startDate}|${range.endDate}"
            PlanRecordEntity("$TYPE_WORKOUT_TEMPLATE_RANGE|$key", TYPE_WORKOUT_TEMPLATE_RANGE, range.startDate, index, gson.toJson(range))
        }
        runRoom { planDao.replaceType(TYPE_WORKOUT_TEMPLATE_RANGE, rows) }
    }

    fun listAppliedWorkoutTemplateRanges(): List<AppliedTemplateRange> {
        return getAppliedWorkoutTemplateRanges().sortedBy { it.startDate }
    }

    fun removeAppliedWorkoutTemplateRange(startDate: String, endDate: String): Boolean {
        synchronized(LOCK) {
            val ranges = getAppliedWorkoutTemplateRanges().toMutableList()
            val removed = ranges.removeAll { it.startDate == startDate && it.endDate == endDate }
            if (removed) {
                saveAppliedWorkoutTemplateRanges(ranges)
            }
            return removed
        }
    }

    fun isDateInAppliedWorkoutTemplateRange(date: String): Boolean {
        val day = parseDate(date)
        return getAppliedWorkoutTemplateRanges().any { range ->
            val start = parseDate(range.startDate)
            val end = parseDate(range.endDate)
            !day.before(start) && !day.after(end)
        }
    }

    fun applyWorkoutTemplateToRange(templateId: String, startDate: String, endDate: String): TemplateApplyResult {
        return workoutTemplateManager.applyToRange(
            templateId, startDate, endDate,
            copyItem = { it.copy(id = generateItemId()) },
            saveCopiedItemsByDate = { copiedByDate ->
                val plan = getFullWorkoutPlan()
                copiedByDate.forEach { (date, exercises) ->
                    plan.dailyExercises.getOrPut(date) { mutableListOf() }.addAll(exercises)
                }
                saveFullWorkoutPlan(plan)
            }
        )
    }


    private fun toIsoDayOfWeek(calendarDayOfWeek: Int): Int =
        if (calendarDayOfWeek == Calendar.SUNDAY) 7 else calendarDayOfWeek - 1

    // Updated sync logic for date-based exercises
    fun syncExerciseReminder(context: Context, ex: Exercise, date: String) {
        val mgr = ReminderManager(context)
        if (!ex.isReminderEnabled) {
            mgr.deleteReminder(Reminder(id = ex.id))
            return
        }

        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val calDate = sdf.parse(date) ?: Date()
        val calendar = Calendar.getInstance().apply { time = calDate }
        val dayOfWeek = toIsoDayOfWeek(calendar.get(Calendar.DAY_OF_WEEK))

        mgr.saveReminder(Reminder(
            id = ex.id,
            title = "Exercise: ${ex.name}",
            type = ReminderType.EXERCISE,
            hour = ex.hour,
            minute = ex.minute,
            repeatDays = listOf(dayOfWeek),
            isHidden = true
        ))
    }

    fun syncMealReminder(context: Context, meal: Meal, date: String) {
        val mgr = ReminderManager(context)
        if (!meal.isReminderEnabled) {
            mgr.deleteReminder(Reminder(id = meal.id))
            return
        }

        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val calDate = sdf.parse(date) ?: Date()
        val calendar = Calendar.getInstance().apply { time = calDate }
        val dayOfWeek = toIsoDayOfWeek(calendar.get(Calendar.DAY_OF_WEEK))

        mgr.saveReminder(Reminder(
            id = meal.id,
            title = "Meal: ${meal.name}",
            type = ReminderType.MEAL,
            hour = meal.hour,
            minute = meal.minute,
            repeatDays = listOf(dayOfWeek),
            isHidden = true,
            dishType = meal.name,
            ingredients = meal.description
        ))
    }


    private fun migrateLegacyPlansToRoom() {
        if (prefs.getBoolean(KEY_ROOM_PLAN_MIGRATED, false)) return
        synchronized(LOCK) {
            if (prefs.getBoolean(KEY_ROOM_PLAN_MIGRATED, false)) return
            val storedTypes = runRoom { planDao.getAll() }.map { it.recordType }.toSet()
            val rows = mutableListOf<PlanRecordEntity>()
            if (TYPE_MEAL !in storedTypes) {
                val json = prefs.getString(KEY_DIET_CALENDAR, null)
                val legacy = runCatching {
                    if (json.isNullOrBlank()) DietPlan() else gson.fromJson(json, DietPlan::class.java) ?: DietPlan()
                }.getOrDefault(DietPlan())
                legacy.dailyMeals.forEach { (date, meals) -> meals.forEachIndexed { index, meal ->
                    rows += PlanRecordEntity("$TYPE_MEAL|$date|${meal.id}", TYPE_MEAL, date, index, gson.toJson(meal))
                } }
            }
            val draftJson = prefs.getString("unsynced_meal_drafts", null)
            if (!draftJson.isNullOrBlank()) {
                val draftType = object : TypeToken<Map<String, List<Meal>>>() {}.type
                val drafts = runCatching { gson.fromJson<Map<String, List<Meal>>>(draftJson, draftType).orEmpty() }.getOrDefault(emptyMap())
                drafts.forEach { (date, meals) -> meals.forEachIndexed { index, meal ->
                    val recordKey = "$TYPE_MEAL|$date|${meal.id}"
                    rows += PlanRecordEntity(recordKey, TYPE_MEAL, date, 10_000 + index, gson.toJson(meal))
                } }
            }
            if (TYPE_WORKOUT !in storedTypes) {
                val json = prefs.getString(KEY_WORKOUT_CALENDAR, null)
                val legacy = runCatching {
                    if (json.isNullOrBlank()) WorkoutPlan() else gson.fromJson(json, WorkoutPlan::class.java) ?: WorkoutPlan()
                }.getOrDefault(WorkoutPlan())
                legacy.dailyExercises.forEach { (date, exercises) -> exercises.forEachIndexed { index, exercise ->
                    rows += PlanRecordEntity("$TYPE_WORKOUT|$date|${exercise.id}", TYPE_WORKOUT, date, index, gson.toJson(exercise))
                } }
            }
            if (TYPE_MEAL_TEMPLATE !in storedTypes) {
                readLegacyList<MealTemplate>(KEY_MEAL_TEMPLATES).forEachIndexed { index, template ->
                    rows += PlanRecordEntity("$TYPE_MEAL_TEMPLATE|${template.id}", TYPE_MEAL_TEMPLATE, null, index, gson.toJson(template))
                }
            }
            if (TYPE_WORKOUT_TEMPLATE !in storedTypes) {
                readLegacyList<WorkoutTemplate>(KEY_WORKOUT_TEMPLATES).forEachIndexed { index, template ->
                    rows += PlanRecordEntity("$TYPE_WORKOUT_TEMPLATE|${template.id}", TYPE_WORKOUT_TEMPLATE, null, index, gson.toJson(template))
                }
            }
            if (TYPE_MEAL_TEMPLATE_RANGE !in storedTypes) {
                readLegacyList<AppliedTemplateRange>(KEY_APPLIED_MEAL_TEMPLATE_RANGES).forEachIndexed { index, range ->
                    val key = "$TYPE_MEAL_TEMPLATE_RANGE|${range.templateId}|${range.startDate}|${range.endDate}"
                    rows += PlanRecordEntity(key, TYPE_MEAL_TEMPLATE_RANGE, range.startDate, index, gson.toJson(range))
                }
            }
            if (TYPE_WORKOUT_TEMPLATE_RANGE !in storedTypes) {
                readLegacyList<AppliedTemplateRange>(KEY_APPLIED_WORKOUT_TEMPLATE_RANGES).forEachIndexed { index, range ->
                    val key = "$TYPE_WORKOUT_TEMPLATE_RANGE|${range.templateId}|${range.startDate}|${range.endDate}"
                    rows += PlanRecordEntity(key, TYPE_WORKOUT_TEMPLATE_RANGE, range.startDate, index, gson.toJson(range))
                }
            }
            if (rows.isNotEmpty()) runRoom { planDao.upsertAll(rows) }
            prefs.edit()
                .remove(KEY_DIET_CALENDAR)
                .remove(KEY_WORKOUT_CALENDAR)
                .remove(KEY_MEAL_TEMPLATES)
                .remove(KEY_WORKOUT_TEMPLATES)
                .remove(KEY_APPLIED_MEAL_TEMPLATE_RANGES)
                .remove(KEY_APPLIED_WORKOUT_TEMPLATE_RANGES)
                .remove("unsynced_meal_drafts")
                .putBoolean(KEY_ROOM_PLAN_MIGRATED, true)
                .commit()
            PlanCache.diet = null
            PlanCache.workout = null
        }
    }

    private inline fun <reified T> readLegacyList(key: String): List<T> {
        val json = prefs.getString(key, null) ?: return emptyList()
        val type = object : TypeToken<List<T>>() {}.type
        return runCatching { gson.fromJson<List<T>>(json, type) ?: emptyList() }.getOrDefault(emptyList())
    }

    private fun <T> runRoom(block: suspend () -> T): T = runBlocking(Dispatchers.IO) { block() }

    private fun parseDate(date: String): Calendar {
        val parsed = dateFormatter.parse(date) ?: Date()
        return Calendar.getInstance().apply {
            time = parsed
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
    }

    private fun generateItemId(): Int {
        return idSequence.updateAndGet { current ->
            if (current <= 0 || current >= Int.MAX_VALUE - 1) 1 else current + 1
        }
    }
}
