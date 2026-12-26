package com.dailyroutine.app

import android.content.Context
import kotlin.math.roundToInt

data class PersonalizedRda(
    val idealCalories: Int,
    val carbsG: Double,
    val proteinG: Double,
    val fatG: Double,
    val fiberG: Double,
    val vitamins: Map<String, Double>,
    val minerals: Map<String, Double>,
    val aminoAcids: Map<String, Double>,
    val otherNutrients: Map<String, Double>
) {
    fun getTargetForNutrient(nutrientName: String): Double? {
        val key = nutrientName.lowercase().trim()
        val directMacro = when (key) {
            "carbohydrates", "carbs" -> carbsG
            "protein" -> proteinG
            "fat" -> fatG
            "dietary fiber", "fiber" -> fiberG
            else -> null
        }
        if (directMacro != null) return directMacro

        return vitamins[key] ?: minerals[key] ?: aminoAcids[key] ?: otherNutrients[key]
    }

    fun calculateRdaPercentage(nutrientName: String, valueStr: String): Pair<Int, String?> {
        val key = nutrientName.lowercase().trim()
        val target = getTargetForNutrient(key) ?: return Pair(0, null)
        val targetUnit = getCanonicalUnit(key) ?: return Pair(0, null)
        if (target <= 0.0) return Pair(0, null)

        val match = Regex("""^\s*(\d+(?:\.\d+)?)\s*([a-zA-Zµμ]+)?""").find(valueStr)
        val rawNum = match?.groupValues?.getOrNull(1)?.toDoubleOrNull() ?: return Pair(0, null)
        val rawUnit = match.groupValues.getOrNull(2)?.lowercase().orEmpty()
        val normalizedUnit = when (rawUnit) {
            "" -> targetUnit
            "g", "gram", "grams" -> "g"
            "mg", "milligram", "milligrams" -> "mg"
            "mcg", "µg", "μg", "ug", "microgram", "micrograms" -> "mcg"
            else -> return Pair(0, null)
        }
        val num = convertUnit(rawNum, normalizedUnit, targetUnit)

        val suffix = if (key in UPPER_LIMIT_NUTRIENTS) "Limit" else "Goal"
        if (num <= 0.0) {
            return Pair(0, "0% $suffix")
        }

        val rawPct = ((num / target) * 100.0).roundToInt().coerceAtLeast(1)
        val barPct = rawPct.coerceIn(1, 100)
        return Pair(barPct, "$rawPct% $suffix")
    }

    private fun getCanonicalUnit(key: String): String? = when (key) {
        "carbohydrates", "carbs", "protein", "fat", "dietary fiber", "fiber",
        "leucine", "isoleucine", "valine", "lysine", "methionine", "phenylalanine",
        "threonine", "tryptophan", "histidine",
        "saturated fat", "monounsaturated fat", "polyunsaturated fat",
        "net carbs", "total sugars", "added sugars", "omega-3", "omega-6" -> "g"
        "vitamin c", "vitamin b6", "choline",
        "calcium", "iron", "potassium", "sodium", "zinc", "magnesium", "phosphorus",
        "cholesterol", "polyphenols", "sulforaphane" -> "mg"
        "vitamin a", "vitamin d", "vitamin b12", "folate", "folic acid", "vitamin k2",
        "selenium", "lycopene", "lutein", "lutein & zeaxanthin", "beta-carotene" -> "mcg"
        else -> null
    }

    companion object {
        private val UPPER_LIMIT_NUTRIENTS = setOf(
            "sodium",
            "saturated fat",
            "total sugars",
            "added sugars",
            "cholesterol"
        )
    }

    private fun convertUnit(value: Double, fromUnit: String, toUnit: String): Double {
        if (fromUnit == toUnit) return value
        val grams = when (fromUnit) {
            "g" -> value
            "mg" -> value / 1_000.0
            "mcg" -> value / 1_000_000.0
            else -> return value
        }
        return when (toUnit) {
            "g" -> grams
            "mg" -> grams * 1_000.0
            "mcg" -> grams * 1_000_000.0
            else -> value
        }
    }
}

object PersonalizedRdaCalculator {

    fun calculate(context: Context): PersonalizedRda {
        val metrics = ProfileHealthMetricsCalculator.calculate(context)
        val age = UserPreferencesStore.getUserAge(context)
        val weight = UserPreferencesStore.getUserWeight(context).let { if (it > 0) it else 70.0 }
        val gender = UserPreferencesStore.getUserGender(context).lowercase()

        val tdee = metrics?.idealCalories ?: 2000
        val isFemaleUnder50 = gender == "female" && (age in 1..49)
        val isAge50Plus = age >= 50

        val carbsG = Math.round((tdee * 0.50 / 4.0) * 10.0) / 10.0
        val proteinG = Math.round((weight * 1.2).coerceIn(45.0, 180.0) * 10.0) / 10.0
        val fatG = Math.round((tdee * 0.28 / 9.0) * 10.0) / 10.0
        val fiberG = Math.round(((tdee / 1000.0) * 14.0) * 10.0) / 10.0

        val vitamins = mapOf(
            "vitamin a" to 900.0,
            "vitamin c" to 90.0,
            "vitamin d" to (if (isAge50Plus) 20.0 else 15.0),
            "vitamin b12" to 2.4,
            "vitamin b6" to (if (isAge50Plus) 1.7 else 1.3),
            "folate" to 400.0,
            "folic acid" to 400.0,
            "choline" to (if (gender == "female") 425.0 else 550.0),
            "vitamin k2" to 120.0
        )

        val minerals = mapOf(
            "calcium" to (if (isAge50Plus) 1200.0 else 1000.0),
            "iron" to (if (isFemaleUnder50) 29.0 else 19.0),
            "potassium" to (tdee * 1.6),
            "sodium" to 2000.0,
            "zinc" to (if (gender == "male") 12.0 else 9.0),
            "magnesium" to (if (gender == "male") 340.0 else 310.0),
            "selenium" to 55.0,
            "phosphorus" to 700.0
        )

        // WHO/FAO/UNU adult indispensable amino acid requirements (mg/kg/day), stored in grams.
        fun aminoGrams(mgPerKgDay: Double): Double =
            Math.round((weight * mgPerKgDay / 1000.0) * 100.0) / 100.0

        val aminoAcids = mapOf(
            "leucine" to aminoGrams(39.0),
            "isoleucine" to aminoGrams(20.0),
            "valine" to aminoGrams(26.0),
            "lysine" to aminoGrams(30.0),
            "methionine" to aminoGrams(10.4),
            "phenylalanine" to aminoGrams(25.0),
            "threonine" to aminoGrams(15.0),
            "tryptophan" to aminoGrams(4.0),
            "histidine" to aminoGrams(10.0)
        )

        val otherNutrients = mapOf(
            "saturated fat" to Math.round((fatG * 0.3) * 10.0) / 10.0,
            "monounsaturated fat" to Math.round((fatG * 0.4) * 10.0) / 10.0,
            "polyunsaturated fat" to Math.round((fatG * 0.3) * 10.0) / 10.0,
            "net carbs" to Math.round((carbsG - fiberG).coerceAtLeast(0.0) * 10.0) / 10.0,
            "total sugars" to 30.0,
            "added sugars" to 25.0,
            "cholesterol" to 300.0,
            "omega-3" to 1.6,
            "omega-6" to 14.0,
            "polyphenols" to 500.0,
            "lycopene" to 10000.0,
            "lutein" to 10000.0,
            "lutein & zeaxanthin" to 10000.0,
            "beta-carotene" to 3000.0,
            "sulforaphane" to 15.0
        )

        return PersonalizedRda(
            idealCalories = tdee,
            carbsG = carbsG,
            proteinG = proteinG,
            fatG = fatG,
            fiberG = fiberG,
            vitamins = vitamins,
            minerals = minerals,
            aminoAcids = aminoAcids,
            otherNutrients = otherNutrients
        )
    }
}
