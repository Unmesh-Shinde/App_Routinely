package com.dailyroutine.app

sealed class MealPlanResult {
    data object Saved : MealPlanResult()
    data class Loaded(val meals: List<Meal>) : MealPlanResult()
    data class Failed(val errorCode: String, val message: String) : MealPlanResult()
}

/** Local meal plan repository. Room is the source of truth; only estimate requests use the backend. */
class MealPlanRepository(private val planManager: PlanManager) {

    suspend fun saveTemplate(template: MealTemplate): MealPlanResult {
        planManager.saveMealTemplateLocally(template)
        return MealPlanResult.Saved
    }

    suspend fun deleteTemplate(templateId: String): MealPlanResult {
        planManager.deleteMealTemplate(templateId)
        return MealPlanResult.Saved
    }

    suspend fun removeTemplateRange(range: AppliedTemplateRange): MealPlanResult {
        planManager.removeAppliedMealTemplateRange(range.startDate, range.endDate)
        return MealPlanResult.Saved
    }

    suspend fun applyTemplate(
        template: MealTemplate,
        dates: List<String>,
        resolution: MealTemplateConflictResolution,
        expectedRevisions: Map<String, Long>
    ): MealPlanResult {
        if (dates.isEmpty()) return failed("invalid_template_range", "Select at least one date for this template.")
        planManager.saveMealTemplateLocally(template)
        val result = planManager.applyMealTemplateToRange(template.id, dates.first(), dates.last(), resolution)
        return if (result.applied) MealPlanResult.Saved else {
            failed("template_apply_rejected", result.failureReason ?: "The meal template could not be applied.")
        }
    }

    suspend fun loadDay(date: String): MealPlanResult = MealPlanResult.Loaded(
        meals = planManager.getMealsForDate(date).toList()
    )

    suspend fun saveMeal(date: String, action: String, meal: Meal): MealPlanResult {
        if (action !in setOf("add", "edit", "estimate", "retry")) {
            return failed("invalid_operation_kind", "This meal change is not supported.")
        }
        if (planManager.isFutureTemplateMeal(meal, date)) {
            return failed("template_meal_not_available", "Future template meals can be changed starting on their scheduled date.")
        }
        val meals = planManager.getMealsForDate(date).toMutableList()
        val index = meals.indexOfFirst { it.id == meal.id }
        if (action == "add") {
            if (index >= 0) return failed("meal_already_exists", "This meal is already in your plan.")
            val sameCategory = meals.count { !it.isWaterIntakeSummary && it.mealType.equals(meal.mealType, ignoreCase = true) }
            if (sameCategory >= MAX_MEALS_PER_CATEGORY_PER_DAY) {
                return failed("meal_category_limit_reached", "You can keep up to $MAX_MEALS_PER_CATEGORY_PER_DAY ${meal.mealType} meals on this date.")
            }
            meals.add(meal)
        } else {
            if (index < 0) return failed("meal_not_found", "This meal is no longer in your plan.")
            meals[index] = meal
        }
        planManager.replaceMealDayLocally(date, meals)
        return MealPlanResult.Saved
    }

    suspend fun deleteMeal(date: String, meal: Meal): MealPlanResult {
        if (planManager.isFutureTemplateMeal(meal, date)) {
            return failed("template_meal_not_available", "Future template meals can be deleted starting on their scheduled date.")
        }
        val meals = planManager.getMealsForDate(date).toMutableList()
        if (meals.none { it.id == meal.id }) return failed("meal_not_found", "This meal is no longer in your plan.")
        meals.removeAll { it.id == meal.id }
        planManager.replaceMealDayLocally(date, meals)
        return MealPlanResult.Saved
    }

    private fun failed(code: String, message: String) = MealPlanResult.Failed(code, message)
}
