package com.dailyroutine.app

import android.content.res.ColorStateList
import android.graphics.Typeface
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.RelativeSizeSpan
import android.text.style.StyleSpan
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.widget.ImageViewCompat
import com.google.android.material.button.MaterialButton
import com.google.android.material.progressindicator.CircularProgressIndicator
import com.google.android.material.progressindicator.LinearProgressIndicator
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger

internal object HomeSyncStatusFormatter {
    fun formatStatusText(isConnected: Boolean, lastSyncTime: String, latestLog: SyncEntry?): String {
        if (!isConnected) return "Not connected · Tap Sync Now"
        val timeLabel = latestLog?.formatTime()
            ?: lastSyncTime.takeIf { it.isNotBlank() && !it.equals("Never", ignoreCase = true) }
        return when {
            latestLog != null && !latestLog.isSuccess -> "Sync issue at ${latestLog.formatTime()}"
            timeLabel != null -> "Connected · Synced $timeLabel"
            else -> "Connected · Ready to sync"
        }
    }
}

/** Refreshes the home dashboard from the current plan, reminder, and health data. */
internal class HomeDashboardUpdater(
    private val activity: MainActivity,
    private val reminderManager: ReminderManager,
    private val planManager: PlanManager,
    private val healthDataManager: HealthDataManager
) {
    companion object {
        const val DEFAULT_WATER_GOAL_LITERS = 2.5
        const val DEFAULT_SLEEP_GOAL_HOURS = 8.0
        private val refreshGeneration = AtomicInteger(0)
    }

    fun update() {
        val refreshToken = refreshGeneration.incrementAndGet()
        val allReminders = reminderManager.getAllReminders().filter { it.isEnabled }

        val calendar = Calendar.getInstance()
        val todayStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(calendar.time)

        val mealsList = planManager.getMealsForDate(todayStr)
        val workoutList = planManager.getExercisesForDate(todayStr)

        val stepsStr = healthDataManager.getSteps().replace(",", "")
        val stepsCount = stepsStr.toIntOrNull() ?: 0
        val stepGoal = healthDataManager.getDailyStepGoal().takeIf { it > 0 } ?: 10_000

        val sleepValue = healthDataManager.getSleep()
        val sleepHours = try {
            val parts = sleepValue.split(" ")
            var h = 0.0
            var m = 0.0
            parts.forEach {
                if (it.contains("h")) h = it.replace("h", "").toDoubleOrNull() ?: 0.0
                if (it.contains("m")) m = it.replace("m", "").toDoubleOrNull() ?: 0.0
            }
            h + (m / 60.0)
        } catch (e: Exception) {
            0.0
        }

        val isConnected = healthDataManager.isConnected()
        activity.findViewById<TextView>(R.id.tvValSteps).text =
            if (isConnected && stepsCount > 0) healthDataManager.getSteps() else "0"
        activity.findViewById<TextView>(R.id.tvValSleep).text =
            if (isConnected && sleepHours > 0) healthDataManager.getSleep() else "0h"

        activity.findViewById<CircularProgressIndicator>(R.id.progressSteps)?.apply {
            max = stepGoal
            progress = if (isConnected && stepsCount > 0) stepsCount.coerceIn(0, stepGoal) else 0
        }
        val sleepGoalMinutes = (DEFAULT_SLEEP_GOAL_HOURS * 60.0).toInt()
        activity.findViewById<CircularProgressIndicator>(R.id.progressSleep)?.apply {
            max = sleepGoalMinutes
            progress = if (isConnected && sleepHours > 0) {
                (sleepHours * 60.0).toInt().coerceIn(0, sleepGoalMinutes)
            } else {
                0
            }
        }

        // ASYNC INTAKE CALCULATION (Using Master Wellness Engine)
        WellnessEngine.calculateIntakeForDate(activity, todayStr) { intakeTotal ->
            activity.runOnUiThread {
                if (activity.isFinishing || activity.isDestroyed || refreshToken != refreshGeneration.get()) {
                    return@runOnUiThread
                }
                val weightValForBurn = healthDataManager.getWeight(todayStr).takeIf { it > 0.0 }
                    ?: UserPreferencesStore.getUserWeight(activity).takeIf { it > 0.0 }
                    ?: 70.0
                val bmr = WellnessEngine.calculateBMRForDate(activity, todayStr).toInt()
                val activeBurn = WellnessEngine.calculateActiveBurn(activity, stepsCount, weightValForBurn).toInt()
                val tef = WellnessEngine.calculateTEF(intakeTotal).toInt()
                val totalBurned = bmr + activeBurn + tef
                val netBalance = intakeTotal - totalBurned

                AppLogger.d("BurnEngine", "Intake: $intakeTotal | BMR: $bmr | Active: $activeBurn | TEF: $tef | Total Burned: $totalBurned | Net: $netBalance")

                activity.findViewById<TextView>(R.id.tvValSteps).text = if (healthDataManager.isConnected() && stepsCount > 0) healthDataManager.getSteps() else "0"
                activity.findViewById<TextView>(R.id.tvValSleep).text = if (healthDataManager.isConnected() && sleepHours > 0) healthDataManager.getSleep() else "0h"

                val goal = healthDataManager.getDailyCalorieGoal().let { if (it > 0) it else 2000 }
                val margin = 50
                val minGreen = goal - margin
                val maxGreen = goal + margin

                val (calorieColorRes, calorieText) = when {
                    intakeTotal < minGreen -> {
                        R.color.calorieStatusOrange to netBalance.toString()
                    }
                    intakeTotal in minGreen..maxGreen -> {
                        R.color.calorieStatusGreen to netBalance.toString()
                    }
                    else -> { // intakeTotal > maxGreen
                        val text = if (netBalance > 0) "+$netBalance" else netBalance.toString()
                        R.color.calorieStatusRed to text
                    }
                }

                val tvValCalories = activity.findViewById<TextView>(R.id.tvValCalories)
                tvValCalories.text = calorieText
                tvValCalories.setTextColor(ContextCompat.getColor(activity, calorieColorRes))

                activity.findViewById<TextView>(R.id.tvCalorieIn).text = intakeTotal.toString()
                activity.findViewById<TextView>(R.id.tvCalorieOut).text = totalBurned.toString()

                val progress = activity.findViewById<LinearProgressIndicator>(R.id.progressCalories)
                progress.max = goal
                progress.progress = intakeTotal.coerceAtMost(goal)
            }
        }

        val weightVal = healthDataManager.getWeight(todayStr)
        val profileWeight = UserPreferencesStore.getUserWeight(activity)
        activity.findViewById<TextView>(R.id.tvValWeight).text = when {
            weightVal > 0 -> "$weightVal kg"
            UserPreferencesStore.hasUserWeight(activity) && profileWeight > 0 -> "$profileWeight kg"
            else -> "Log Today's Weight"
        }

        val waterValManual = healthDataManager.getWaterIntake(todayStr)
        val doneIds = RoutineProgressStore.getDoneIds(activity)
        val waterFromReminders = allReminders
            .filter { it.type == ReminderType.HYDRATION && it.id.toString() in doneIds }
            .size * 0.25

        val waterTotal = waterValManual + waterFromReminders
        val waterGoalMl = (DEFAULT_WATER_GOAL_LITERS * 1000.0).toInt()
        activity.findViewById<TextView>(R.id.tvValWater).text = "${formatWaterLiters(waterTotal)} L"
        activity.findViewById<CircularProgressIndicator>(R.id.progressWater)?.apply {
            max = waterGoalMl
            progress = (waterTotal * 1000.0).toInt().coerceIn(0, waterGoalMl)
        }
        activity.findViewById<View>(R.id.ivWaterDrop).contentDescription =
            "${activity.getString(R.string.hydration_label)}: ${formatWaterLiters(waterTotal)} of ${formatWaterLiters(DEFAULT_WATER_GOAL_LITERS)} Liters"

        val latestSyncLog = SyncLogManager.getLogs(activity).firstOrNull()
        val syncLogsButton = activity.findViewById<MaterialButton>(R.id.btnSyncLogs)
        syncLogsButton.text = "Sync Logs"
        syncLogsButton.contentDescription = "Sync Logs. Last sync: ${latestSyncLog?.formatTime() ?: "Never"}"

        activity.findViewById<TextView>(R.id.tvHealthSyncStatus)?.text =
            HomeSyncStatusFormatter.formatStatusText(isConnected, healthDataManager.getLastSyncTime(), latestSyncLog)
        activity.findViewById<ImageView>(R.id.ivHealthSyncDot)?.let { dotView ->
            val dotColorRes = when {
                !isConnected -> R.color.textSecondary
                latestSyncLog != null && !latestSyncLog.isSuccess -> R.color.nutritionWarning
                else -> R.color.healthWellness
            }
            ImageViewCompat.setImageTintList(
                dotView,
                ColorStateList.valueOf(ContextCompat.getColor(activity, dotColorRes))
            )
        }

        val doneIdsForScore = RoutineProgressStore.getDoneIds(activity, todayStr)

        val nutritionDone = mealsList.count { it.id.toString() in doneIdsForScore }
        val nutritionTotal = mealsList.size
        val workoutDone = workoutList.count { it.id.toString() in doneIdsForScore }
        val workoutTotal = workoutList.size

        val stepsSyncedToday = healthDataManager.isWellnessMetricSynced(todayStr, isSteps = true)
        val sleepSyncedToday = healthDataManager.isWellnessMetricSynced(todayStr, isSteps = false)
        val result = WellnessScoreManager.calculateDailyHabitScore(
            activity, stepsCount, stepsSyncedToday,
            sleepHours, sleepSyncedToday,
            workoutDone, workoutTotal,
            nutritionDone, nutritionTotal
        )
        val score = result.score
        if (score == null) WellnessScoreManager.clearDailyScore(activity, todayStr)
        else WellnessScoreManager.saveDailyScore(activity, todayStr, score)
        activity.findViewById<CircularProgressIndicator>(R.id.progressWellness).max = 10
        activity.findViewById<CircularProgressIndicator>(R.id.progressWellness).progress = score ?: 0
        activity.findViewById<TextView>(R.id.tvWellnessScore).text = score?.toString() ?: "—"
        activity.findViewById<TextView>(R.id.tvWellnessMsg).text = when {
            score == null -> "Log or sync a habit to see your score."
            score >= 9 -> "Excellent habit consistency today! 🏆"
            score >= 7 -> "Great habit consistency. Keep it up! ✨"
            score >= 4 -> "Good start. Every habit counts. 👍"
            else -> "Keep working toward your tracked habits."
        }
        activity.findViewById<TextView>(R.id.tvWellnessCoverage).text = "Based on ${result.trackedFactors} of ${result.totalFactors} habits"
        val factors = listOf(
            "Sleep" to when {
                sleepSyncedToday -> "${"%.1f".format(Locale.US, sleepHours)} / 8 hours"
                else -> "No sleep data available · not scored"
            },
            "Workout" to if (workoutTotal > 0) "$workoutDone / $workoutTotal planned" else "No workouts planned · not scored",
            "Nutrition" to if (nutritionTotal > 0) "$nutritionDone / $nutritionTotal planned meals" else "No meals planned · not scored",
            "Steps" to when {
                stepsSyncedToday -> "${stepsCount.coerceAtLeast(0)} / $stepGoal steps"
                healthDataManager.isConnected() -> "Waiting for a successful sync · not scored yet"
                else -> "Health Connect not connected · not scored"
            }
        )
        val breakdown = SpannableStringBuilder()
        factors.forEach { (label, detail) ->
            val lineStart = breakdown.length
            breakdown.append(label).append(": ").append(detail).append('\n')
            breakdown.setSpan(StyleSpan(Typeface.BOLD), lineStart, lineStart + label.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        breakdown.append("\nThis score reflects completion of the habits you track. It is not a measure of overall health.")
        val explanationStart = breakdown.indexOf("This score")
        breakdown.setSpan(RelativeSizeSpan(0.9f), explanationStart, breakdown.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        activity.findViewById<View>(R.id.cardWellnessScore).setOnClickListener {
            val dialog = com.google.android.material.dialog.MaterialAlertDialogBuilder(activity)
                .setTitle("Today's habit breakdown")
                .setMessage(breakdown)
                .setNeutralButton("Configure") { _, _ ->
                    activity.startActivity(android.content.Intent(activity, WellnessScoreActivity::class.java))
                }
                .setPositiveButton("Close", null)
                .create()
            dialog.setOnShowListener {
                val width = (activity.resources.displayMetrics.widthPixels - dpToPx(activity, 40)).coerceAtMost(dpToPx(activity, 560))
                dialog.window?.setLayout(width, android.view.WindowManager.LayoutParams.WRAP_CONTENT)
                dialog.findViewById<TextView>(android.R.id.message)?.apply {
                    textSize = 16f
                    setLineSpacing(dpToPx(activity, 5).toFloat(), 1f)
                }
            }
            dialog.show()
        }

        WellnessWidget.refresh(activity)
    }

    private fun formatWaterLiters(amount: Double): String =
        String.format(Locale.US, "%.2f", amount).trimEnd('0').trimEnd('.')

    private fun dpToPx(activity: MainActivity, dp: Int): Int =
        (dp * activity.resources.displayMetrics.density).toInt()
}
