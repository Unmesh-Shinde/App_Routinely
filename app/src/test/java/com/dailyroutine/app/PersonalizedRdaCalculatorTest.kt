package com.dailyroutine.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class PersonalizedRdaCalculatorTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("user_prefs", Context.MODE_PRIVATE).edit().clear().commit()
    }

    @Test
    fun calculate_generatesPersonalizedMacroAndMicroRdaTargets() {
        UserPreferencesStore.setUserAge(context, 28)
        UserPreferencesStore.setUserHeight(context, 175.0)
        UserPreferencesStore.setUserWeight(context, 75.0)
        UserPreferencesStore.setUserGender(context, "Male")

        val rda = PersonalizedRdaCalculator.calculate(context)

        assertNotNull(rda)
        assertTrue(rda.idealCalories > 1500)
        assertEquals(90.0, rda.proteinG, 0.1) // 75kg * 1.2 = 90g
        assertTrue(rda.carbsG > 150.0)
        assertTrue(rda.fatG > 40.0)

        // Test % Daily Goal calculations
        val (pct, label) = rda.calculateRdaPercentage("Protein", "45 g")
        assertEquals(50, pct) // 45g / 90g = 50%
        assertEquals("50% Goal", label)
    }

    @Test
    fun calculate_adjustsIronTargetForFemalesUnder50() {
        UserPreferencesStore.setUserAge(context, 26)
        UserPreferencesStore.setUserHeight(context, 160.0)
        UserPreferencesStore.setUserWeight(context, 55.0)
        UserPreferencesStore.setUserGender(context, "Female")

        val rda = PersonalizedRdaCalculator.calculate(context)

        assertEquals(29.0, rda.minerals["iron"])

        val (pct, label) = rda.calculateRdaPercentage("Iron", "14.5 mg")
        assertEquals(50, pct)
        assertEquals("50% Goal", label)
    }

    @Test
    fun calculateRdaPercentage_returnsZeroPercentForZeroValue() {
        val rda = PersonalizedRdaCalculator.calculate(context)

        val (pct, label) = rda.calculateRdaPercentage("Protein", "0 g")
        assertEquals(0, pct)
        assertEquals("0% Goal", label)
    }

    @Test
    fun calculateRdaPercentage_convertsMassUnitsRejectsIuAndPreservesUncappedLabel() {
        UserPreferencesStore.setUserAge(context, 28)
        UserPreferencesStore.setUserHeight(context, 175.0)
        UserPreferencesStore.setUserWeight(context, 75.0)
        UserPreferencesStore.setUserGender(context, "Male")

        val rda = PersonalizedRdaCalculator.calculate(context)

        // 45000 mg == 45 g protein -> 50% of 90 g target
        assertEquals(Pair(50, "50% Goal"), rda.calculateRdaPercentage("Protein", "45000 mg"))
        // 135 g / 90 g == 150% -> bar clamped to 100, label uncapped at 150%
        assertEquals(Pair(100, "150% Goal"), rda.calculateRdaPercentage("Protein", "135 g"))
        // 15000 mcg == 15 mg Vitamin C -> 17% of 90 mg target
        assertEquals(Pair(17, "17% Goal"), rda.calculateRdaPercentage("Vitamin C", "15000 mcg"))
        // Incompatible unit IU must not be treated as mcg
        assertEquals(Pair(0, null), rda.calculateRdaPercentage("Vitamin D", "400 IU"))
    }

    @Test
    fun calculate_usesWhoBodyWeightAminoAcidsLuteinAliasAndLimitLabels() {
        UserPreferencesStore.setUserAge(context, 30)
        UserPreferencesStore.setUserHeight(context, 175.0)
        UserPreferencesStore.setUserWeight(context, 70.0)
        UserPreferencesStore.setUserGender(context, "Male")

        val rda = PersonalizedRdaCalculator.calculate(context)

        // WHO/FAO/UNU: Leucine 39 mg/kg/day = 2.73 g, Tryptophan 4 mg/kg/day = 0.28 g, Methionine 10.4 mg/kg/day = 0.73 g
        assertEquals(2.73, rda.aminoAcids["leucine"] ?: 0.0, 0.001)
        assertEquals(0.28, rda.aminoAcids["tryptophan"] ?: 0.0, 0.001)
        assertEquals(0.73, rda.aminoAcids["methionine"] ?: 0.0, 0.001)
        // 500 mg leucine / 2.73 g = 18%
        assertEquals(Pair(18, "18% Goal"), rda.calculateRdaPercentage("Leucine", "500 mg"))

        // Lutein alias matches Lutein & Zeaxanthin target (10000 mcg)
        assertEquals(Pair(2, "2% Goal"), rda.calculateRdaPercentage("Lutein", "150 mcg"))

        // Upper-limit nutrients use "% Limit" instead of "% Goal"
        assertEquals(Pair(50, "50% Limit"), rda.calculateRdaPercentage("Sodium", "1000 mg"))
        assertEquals(Pair(0, "0% Limit"), rda.calculateRdaPercentage("Cholesterol", "0 mg"))
        assertEquals(Pair(50, "50% Limit"), rda.calculateRdaPercentage("Total Sugars", "15 g"))
        assertEquals(Pair(100, "120% Limit"), rda.calculateRdaPercentage("Added Sugars", "30 g"))
        assertTrue(rda.calculateRdaPercentage("Saturated Fat", "5 g").second?.endsWith("% Limit") == true)
    }
}
