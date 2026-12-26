package com.dailyroutine.app

import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.widget.NestedScrollView
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.widget.ViewPager2
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import java.util.Locale
import kotlin.math.round

internal object MealNutritionDialogHelper {

    private val CATEGORIES = listOf(
        "All",
        "Macros",
        "Vitamins",
        "Minerals",
        "Amino Acids",
        "Antioxidants",
        "Other"
    )

    fun show(activity: AppCompatActivity, meal: Meal, info: MealNutritionInfo) {
        if (activity.isFinishing || activity.isDestroyed) return

        val density = activity.resources.displayMetrics.density
        fun dp(value: Int): Int = (value * density).toInt()

        val v = LayoutInflater.from(activity).inflate(R.layout.dialog_meal_nutrition_info, null)
        v.findViewById<MealIconView>(R.id.ivMealIcon).apply {
            val icons = FoodIconResolver.getIconsForMeal(meal.name, meal.description, meal.mealType)
            setIconResList(icons, RoutineIconMapper.badgeForMealType(meal.mealType))
        }
        v.findViewById<TextView>(R.id.tvMealTitle).text = meal.name
        v.findViewById<TextView>(R.id.tvMealCategory).text = "${meal.mealType} • ${meal.formatTime()}"
        v.findViewById<TextView>(R.id.tvMealCalories).text =
            info.calories?.let { "$it kcal" } ?: "Calories not provided"

        val tvNotes = v.findViewById<TextView>(R.id.tvMealNotes)
        if (meal.description.isNotBlank()) {
            tvNotes.visibility = View.VISIBLE
            tvNotes.text = meal.description
        } else {
            tvNotes.visibility = View.GONE
        }

        val personalRda = PersonalizedRdaCalculator.calculate(activity)

        // Only show macro percentages when all three macro estimates are present.
        val macroValues = listOf(info.carbsG, info.proteinG, info.fatG)
        val allMacrosKnown = macroValues.all { it != null }
        val totalMacroG = macroValues.filterNotNull().sum()
        fun formatMacroRatio(value: Double?): String {
            if (value == null) return "Not provided"
            val amount = "%.1fg".format(Locale.US, value)
            return if (allMacrosKnown && totalMacroG > 0.0) {
                "$amount (${round((value / totalMacroG) * 100).toInt()}%)"
            } else {
                amount
            }
        }

        v.findViewById<TextView>(R.id.tvCarbsRatio).text = formatMacroRatio(info.carbsG)
        v.findViewById<TextView>(R.id.tvProteinRatio).text = formatMacroRatio(info.proteinG)
        v.findViewById<TextView>(R.id.tvFatRatio).text = formatMacroRatio(info.fatG)

        val hsvTabs = v.findViewById<HorizontalScrollView>(R.id.hsvCategoryTabs)
        val llTabs = v.findViewById<LinearLayout>(R.id.llCategoryTabs)
        val vpNutrients = v.findViewById<ViewPager2>(R.id.vpNutrients)

        val isNightMode =
            (activity.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                Configuration.UI_MODE_NIGHT_YES
        val tabColors = listOf(
            if (isNightMode) 0xFF7C7FFF.toInt() else 0xFF5B5FEF.toInt(), // All: Neutral Indigo
            0xFF93C572.toInt(), // Macros: Pistachio
            0xFFED3293.toInt(), // Vitamins: Pink
            0xFF0096FF.toInt(), // Minerals: Bright Blue
            0xFFFFBF00.toInt(), // Amino Acids: Amber
            0xFF00F0A8.toInt(), // Antioxidants: Spring Green
            0xFF5F9EA0.toInt()  // Other: Cadet Blue
        )

        val tabButtons = mutableListOf<Button>()

        fun styleTabButton(btn: Button, idx: Int, isSelected: Boolean) {
            val catColor = tabColors.getOrElse(idx) { 0xFF5B5FEF.toInt() }
            btn.background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(14).toFloat()
                if (isSelected) {
                    setColor(catColor)
                } else {
                    setColor(if (isNightMode) 0xFF1C221D.toInt() else 0xFFF1F5F2.toInt())
                    setStroke(dp(1), catColor)
                }
            }
            val useBlackText = isSelected && (idx == 1 || idx == 4 || idx == 5)
            btn.setTextColor(
                if (isSelected) (if (useBlackText) Color.BLACK else Color.WHITE) else catColor
            )
            btn.setTypeface(null, if (isSelected) Typeface.BOLD else Typeface.NORMAL)
        }

        fun selectTab(idx: Int, scrollTabIntoView: Boolean = true) {
            tabButtons.forEachIndexed { index, button ->
                styleTabButton(button, index, index == idx)
            }
            if (scrollTabIntoView) {
                val targetBtn = tabButtons.getOrNull(idx) ?: return
                hsvTabs.post {
                    val scrollX = (targetBtn.left - (hsvTabs.width - targetBtn.width) / 2)
                        .coerceAtLeast(0)
                    hsvTabs.smoothScrollTo(scrollX, 0)
                }
            }
        }

        CATEGORIES.forEachIndexed { idx, catName ->
            val btn = Button(activity, null, android.R.attr.buttonStyleSmall).apply {
                text = catName
                setAllCaps(false)
                textSize = 12f
                setPadding(dp(12), dp(5), dp(12), dp(5))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { setMargins(dp(3), 0, dp(3), 0) }
                setOnClickListener {
                    vpNutrients.setCurrentItem(idx, true)
                }
            }
            styleTabButton(btn, idx, idx == 0)
            tabButtons.add(btn)
            llTabs.addView(btn)
        }

        vpNutrients.adapter = NutrientSlideAdapter(activity, info, personalRda, dp(16))
        vpNutrients.offscreenPageLimit = 1

        val pageCallback = object : ViewPager2.OnPageChangeCallback() {
            override fun onPageSelected(position: Int) {
                selectTab(position, scrollTabIntoView = true)
            }
        }
        vpNutrients.registerOnPageChangeCallback(pageCallback)

        val dialog = MaterialAlertDialogBuilder(activity)
            .setView(v)
            .setBackgroundInsetStart(0)
            .setBackgroundInsetEnd(0)
            .setBackgroundInsetTop(0)
            .setBackgroundInsetBottom(0)
            .create()

        v.findViewById<View>(R.id.btnCloseNutritionDialog).setOnClickListener {
            dialog.dismiss()
        }

        dialog.setOnShowListener {
            val dm = activity.resources.displayMetrics
            val width = (dm.widthPixels * 0.96f).toInt().coerceAtMost(dp(640))
            val height = (dm.heightPixels * 0.88f).toInt().coerceAtMost(dp(900))
            dialog.window?.setLayout(width, height)
        }
        dialog.setOnDismissListener {
            vpNutrients.unregisterOnPageChangeCallback(pageCallback)
        }
        dialog.show()
    }

    private class NutrientSlideAdapter(
        private val activity: AppCompatActivity,
        private val info: MealNutritionInfo,
        private val personalRda: PersonalizedRda,
        private val emptyPaddingPx: Int
    ) : RecyclerView.Adapter<NutrientSlideAdapter.SlideViewHolder>() {

        private val cMacros = ContextCompat.getColor(activity, R.color.nutritionMacros)
        private val cVitamins = ContextCompat.getColor(activity, R.color.nutritionVitamins)
        private val cMinerals = ContextCompat.getColor(activity, R.color.nutritionMinerals)
        private val cAmino = ContextCompat.getColor(activity, R.color.nutritionAminoAcids)
        private val cAntiox = ContextCompat.getColor(activity, R.color.nutritionAntioxidants)
        private val cOther = ContextCompat.getColor(activity, R.color.nutritionOthers)

        class SlideViewHolder(
            val scrollView: NestedScrollView,
            val container: LinearLayout
        ) : RecyclerView.ViewHolder(scrollView)

        override fun getItemCount(): Int = CATEGORIES.size

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): SlideViewHolder {
            val container = LinearLayout(parent.context).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
            }
            val scroll = NestedScrollView(parent.context).apply {
                isFillViewport = true
                overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
                addView(container)
            }
            return SlideViewHolder(scroll, container)
        }

        override fun onBindViewHolder(holder: SlideViewHolder, position: Int) {
            val container = holder.container
            container.removeAllViews()
            holder.scrollView.scrollTo(0, 0)

            fun addRow(
                name: String,
                valueStr: String,
                accentColor: Int,
                drawableRes: Int,
                isChild: Boolean = false,
                isWarning: Boolean = false
            ) {
                val (pct, label) = personalRda.calculateRdaPercentage(name, valueStr)
                val displayVal = if (label != null) "$valueStr • $label" else valueStr
                val row = LayoutInflater.from(activity)
                    .inflate(R.layout.item_nutrient_bar, container, false)

                val tvName = row.findViewById<TextView>(R.id.tvNutrientName)
                tvName.text = if (isChild) "  ├ $name" else name
                if (isWarning) {
                    tvName.setTextColor(ContextCompat.getColor(activity, R.color.nutritionWarning))
                }

                val tvVal = row.findViewById<TextView>(R.id.tvNutrientValue)
                tvVal.text = displayVal
                if (isWarning) {
                    tvVal.setTextColor(ContextCompat.getColor(activity, R.color.nutritionWarning))
                }

                row.findViewById<View>(R.id.vCategoryAccent).setBackgroundColor(accentColor)

                val bar = row.findViewById<ProgressBar>(R.id.pbNutrientBar)
                bar.progress = if (pct == 0) 0 else pct.coerceIn(8, 100)
                bar.progressDrawable = ContextCompat.getDrawable(activity, drawableRes)
                container.addView(row)
            }

            if (position == 0 || position == 1) {
                addRow(
                    "Carbohydrates",
                    info.carbsG?.let { "%.1f g".format(Locale.US, it) } ?: "Not provided",
                    cMacros,
                    R.drawable.bg_nutrient_progress_macros
                )
                info.carbBreakdown.forEach { (key, valStr) ->
                    val isAddedSugarWarning =
                        key.lowercase(Locale.US).contains("added sugar") && parseNum(valStr) > 25.0
                    addRow(
                        key,
                        valStr,
                        cMacros,
                        R.drawable.bg_nutrient_progress_macros,
                        isChild = true,
                        isWarning = isAddedSugarWarning
                    )
                }

                addRow(
                    "Protein",
                    info.proteinG?.let { "%.1f g".format(Locale.US, it) } ?: "Not provided",
                    cMacros,
                    R.drawable.bg_nutrient_progress_macros
                )

                addRow(
                    "Fat",
                    info.fatG?.let { "%.1f g".format(Locale.US, it) } ?: "Not provided",
                    cMacros,
                    R.drawable.bg_nutrient_progress_macros
                )
                info.fatBreakdown.forEach { (key, valStr) ->
                    val isTransFatWarning =
                        key.lowercase(Locale.US).contains("trans fat") && parseNum(valStr) > 0.0
                    addRow(
                        key,
                        valStr,
                        cMacros,
                        R.drawable.bg_nutrient_progress_macros,
                        isChild = true,
                        isWarning = isTransFatWarning
                    )
                }

                if (info.fiberG != null) {
                    addRow(
                        "Dietary Fiber",
                        "%.1f g".format(Locale.US, info.fiberG),
                        cMacros,
                        R.drawable.bg_nutrient_progress_macros
                    )
                }
            }

            if ((position == 0 || position == 2) && info.vitamins.isNotEmpty()) {
                info.vitamins.forEach { (key, valStr) ->
                    addRow(key, valStr, cVitamins, R.drawable.bg_nutrient_progress_vitamins)
                }
            }

            if ((position == 0 || position == 3) && info.minerals.isNotEmpty()) {
                info.minerals.forEach { (key, valStr) ->
                    addRow(key, valStr, cMinerals, R.drawable.bg_nutrient_progress_minerals)
                }
            }

            if ((position == 0 || position == 4) && info.aminoAcids.isNotEmpty()) {
                info.aminoAcids.forEach { (key, valStr) ->
                    addRow(key, valStr, cAmino, R.drawable.bg_nutrient_progress_amino)
                }
            }

            if ((position == 0 || position == 5) && info.antioxidants.isNotEmpty()) {
                info.antioxidants.forEach { (key, valStr) ->
                    addRow(key, valStr, cAntiox, R.drawable.bg_nutrient_progress_antioxidants)
                }
            }

            if ((position == 0 || position == 6) && info.otherNutrients.isNotEmpty()) {
                info.otherNutrients.forEach { (key, valStr) ->
                    addRow(key, valStr, cOther, R.drawable.bg_nutrient_progress_others)
                }
            }

            if (container.childCount == 0) {
                container.addView(TextView(activity).apply {
                    text = "No nutrient details provided"
                    textSize = 14f
                    setTextColor(ContextCompat.getColor(activity, R.color.textSecondary))
                    setPadding(emptyPaddingPx, emptyPaddingPx, emptyPaddingPx, emptyPaddingPx)
                })
            }
        }

        private fun parseNum(str: String): Double =
            Regex("""(\d+(?:\.\d+)?)""").find(str)?.groupValues?.getOrNull(1)?.toDoubleOrNull() ?: 0.0
    }
}
