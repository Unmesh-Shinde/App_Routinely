package com.dailyroutine.app

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.widget.Toast
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

object WellnessReportManager {

    enum class Parameter(val label: String, val columnLabel: String? = null) {
        STEPS("Steps", "Steps"),
        INTAKE("Calorie intake", "Intake"),
        BURNED("Total calories burned", "Burned"),
        NET("Net calories", "Net"),
        SLEEP("Sleep", "Sleep"),
        WEIGHT("Weight", "Weight"),
        BMI("BMI", "BMI"),
        NOTE("Daily note", "Note"),
        PROFILE_METRICS("Profile metrics"),
        TOTAL_STEPS("Total steps"),
        TOTAL_INTAKE("Total calorie intake"),
        TOTAL_BURNED("Total calories burned"),
        AVERAGE_SLEEP("Average sleep"),
        AVERAGE_WEIGHT("Average logged weight")
    }

    private const val PAGE_WIDTH = 595
    private const val PAGE_HEIGHT = 842

    suspend fun generateAndShareReport(
        context: Context,
        reportDays: Int,
        selectedParameters: Set<Parameter>
    ) {
        require(reportDays in 1..180)
        require(selectedParameters.isNotEmpty())

        val hdm = HealthDataManager(context)
        val planManager = PlanManager(context)
        val today = Calendar.getInstance()
        val startRange = (today.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -(reportDays - 1)) }
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val startDate = sdf.format(startRange.time)
        val endDate = sdf.format(today.time)
        val metricsMap = hdm.getMetricsMap(startDate, endDate)
        val allMealsMap = planManager.getAllDietMealsByDate()
        val profileMetrics = ProfileHealthMetricsCalculator.calculate(context)
        val userAge = UserPreferencesStore.getUserAge(context)
        val userHeight = UserPreferencesStore.getUserHeight(context)
        val userGender = UserPreferencesStore.getUserGender(context)
        val fallbackWeight = UserPreferencesStore.getUserWeight(context).takeIf { it > 0.0 } ?: 70.0
        val reportSelection = ReportParameterSelection(selectedParameters)
        val dailyParameters = reportSelection.dailyParameters.toList()
        val summaryParameters = reportSelection.summaryParameters.toList()

        withContext(Dispatchers.Default) {
            val pdfDocument = PdfDocument()
            val linePaint = Paint().apply { color = Color.LTGRAY }
            val titlePaint = Paint().apply {
                textSize = 21f
                isFakeBoldText = true
                color = Color.rgb(26, 26, 46)
            }
            val headerPaint = Paint().apply {
                textSize = 9.5f
                isFakeBoldText = true
                color = Color.rgb(26, 26, 46)
            }
            val textPaint = Paint().apply {
                textSize = 9f
                color = Color.rgb(45, 45, 60)
            }
            val smallPaint = Paint().apply {
                textSize = 8f
                color = Color.rgb(95, 95, 110)
            }

            val margin = 36f
            val tableRight = PAGE_WIDTH - margin
            val pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, 1).create()
            var page = pdfDocument.startPage(pageInfo)
            var canvas: Canvas = page.canvas
            var pageNumber = 1
            var y = 50f
            val rowHeight = 17f
            val displaySdf = SimpleDateFormat("dd MMM", Locale.US)

            canvas.drawText("$reportDays-Day Wellness Report - Routinely", margin, y, titlePaint)
            y += 30f
            canvas.drawText("User: ${UserPreferencesStore.getUserName(context)}", margin, y, textPaint)
            y += 18f
            canvas.drawText("Generated on: ${SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.US).format(Date())}", margin, y, textPaint)
            y += 18f
            canvas.drawText("Period: $startDate to $endDate ($reportDays days)", margin, y, textPaint)
            y += 24f

            fun drawTableHeader() {
                val columns = listOf("Date") + dailyParameters.map { it.columnLabel!! }
                val columnWidth = (tableRight - margin) / columns.size
                columns.forEachIndexed { index, label ->
                    val x = margin + index * columnWidth
                    val clipped = headerPaint.breakText(label, true, columnWidth - 4f, null)
                    canvas.drawText(label.take(clipped), x, y, headerPaint)
                }
                y += 8f
                canvas.drawLine(margin, y, tableRight, y, linePaint)
                y += 14f
            }

            fun startNewPage(includeTableHeader: Boolean = true) {
                pdfDocument.finishPage(page)
                pageNumber++
                page = pdfDocument.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create())
                canvas = page.canvas
                y = 45f
                canvas.drawText("$reportDays-Day Wellness Report - continued", margin, y, headerPaint)
                y += 24f
                if (includeTableHeader) {
                    drawTableHeader()
                }
            }

            canvas.drawText("Daily Details", margin, y, headerPaint)
            y += 16f
            drawTableHeader()

            var totalSteps = 0L
            var totalIntake = 0
            var totalBurned = 0
            var sleepDays = 0
            var sleepTotal = 0.0
            var weightDays = 0
            var weightTotal = 0.0
            val cal = Calendar.getInstance()

            for (dayOffset in 0 until reportDays) {
                if (y > 800) startNewPage(includeTableHeader = true)
                val dateStr = sdf.format(cal.time)
                val m = metricsMap[dateStr]
                val steps = m?.steps ?: hdm.getHistoricalSteps(dateStr)
                val sleep = m?.sleepHours ?: hdm.getHistoricalSleep(dateStr)
                val weight = m?.weightKg ?: hdm.getWeight(dateStr)
                val intake = allMealsMap[dateStr].orEmpty().sumOf { (it.displayCalories ?: 0).coerceAtLeast(0) }
                val effectiveWeight = if (weight > 0.0) weight else fallbackWeight
                val bmr = WellnessEngine.calculateBMRForDateRoom(context, dateStr, m)
                val activeBurn = WellnessEngine.calculateActiveBurnForDateRoom(context, dateStr, steps.toInt(), effectiveWeight, m)
                val tef = WellnessEngine.calculateTEF(intake)
                val hasActivityOrIntake = intake > 0 || steps > 0L || activeBurn > 0.0
                val burned = if (hasActivityOrIntake) (bmr + activeBurn + tef).toInt() else 0
                val net = intake - burned
                val bmi = ProfileHealthMetricsCalculator.calculate(
                    age = userAge,
                    heightCm = userHeight,
                    weightKg = effectiveWeight,
                    gender = userGender
                )?.bmi ?: 0.0
                val note = when {
                    intake == 0 && steps == 0L && sleep == 0.0 && weight == 0.0 -> "No data"
                    hasActivityOrIntake && net > 250 -> "Surplus"
                    else -> ""
                }
                totalSteps += steps
                totalIntake += intake
                totalBurned += burned
                if (sleep > 0.0) { sleepDays++; sleepTotal += sleep }
                if (weight > 0.0) { weightDays++; weightTotal += weight }

                val values = listOf(displaySdf.format(cal.time)) + dailyParameters.map { parameter ->
                    when (parameter) {
                        Parameter.STEPS -> steps.toString()
                        Parameter.INTAKE -> if (intake > 0) intake.toString() else "-"
                        Parameter.BURNED -> if (burned > 0) burned.toString() else "-"
                        Parameter.NET -> if (hasActivityOrIntake) net.toString() else "-"
                        Parameter.SLEEP -> if (sleep > 0.0) "%.1fh".format(Locale.US, sleep) else "-"
                        Parameter.WEIGHT -> if (weight > 0.0) "%.1f".format(Locale.US, weight) else "-"
                        Parameter.BMI -> if (bmi > 0.0) "%.1f".format(Locale.US, bmi) else "-"
                        Parameter.NOTE -> note
                        else -> ""
                    }
                }
                val columnWidth = (tableRight - margin) / values.size
                values.forEachIndexed { index, value ->
                    val x = margin + index * columnWidth
                    val clipped = textPaint.breakText(value, true, columnWidth - 4f, null)
                    canvas.drawText(value.take(clipped), x, y, textPaint)
                }
                y += rowHeight
                cal.add(Calendar.DAY_OF_YEAR, -1)
            }

            if (y > 730) startNewPage(includeTableHeader = false)
            y += 14f
            canvas.drawLine(margin, y, tableRight, y, linePaint)
            y += 22f
            if (summaryParameters.isNotEmpty()) {
                canvas.drawText("Summary", margin, y, headerPaint)
                y += 18f
                summaryParameters.forEach { parameter ->
                    if (y > 800) startNewPage(includeTableHeader = false)
                    val summary = when (parameter) {
                        Parameter.TOTAL_STEPS -> "Total steps: $totalSteps"
                        Parameter.TOTAL_INTAKE -> "Total calorie intake: $totalIntake kcal"
                        Parameter.TOTAL_BURNED -> "Total calories burned: $totalBurned kcal"
                        Parameter.AVERAGE_SLEEP -> "Average sleep: ${if (sleepDays > 0) "%.1fh".format(Locale.US, sleepTotal / sleepDays) else "-"}"
                        Parameter.AVERAGE_WEIGHT -> "Average logged weight: ${if (weightDays > 0) "%.1f kg".format(Locale.US, weightTotal / weightDays) else "-"}"
                        else -> ""
                    }
                    canvas.drawText(summary, margin, y, textPaint)
                    y += 16f
                }
            }

            if (reportSelection.includesProfileMetrics) {
                if (y > 770) startNewPage(includeTableHeader = false)
                y += if (summaryParameters.isEmpty()) 4f else 8f
                canvas.drawText("Profile metrics", margin, y, headerPaint)
                y += 18f
                val description = profileMetrics?.let {
                    "BMI %.1f (%s) • BMR %d kcal/day • Ideal intake %d kcal/day • Ideal weight %.1f kg"
                        .format(Locale.US, it.bmi, it.bmiCategory, it.bmr, it.idealCalories, it.idealWeightKg)
                } ?: "Add profile details to see BMI, BMR, and ideal targets."
                canvas.drawText(description.take(textPaint.breakText(description, true, tableRight - margin, null)), margin, y, textPaint)
            }

            pdfDocument.finishPage(page)
            val reportsDir = File(context.cacheDir, "reports")
            if (!reportsDir.exists()) reportsDir.mkdirs()
            pruneOldReports(reportsDir)
            val file = File(reportsDir, "routinely_${reportDays}_day_wellness_report_${System.currentTimeMillis()}.pdf")
            try {
                FileOutputStream(file).use { pdfDocument.writeTo(it) }
                withContext(Dispatchers.Main) { sharePdf(context, file) }
            } catch (e: Exception) {
                AppLogger.e("WellnessReportManager", "Failed to write report PDF: ${e.message}", e)
            } finally {
                pdfDocument.close()
            }
        }
    }

    private fun pruneOldReports(reportsDir: File) {
        val cutoff = System.currentTimeMillis() - 24L * 60L * 60L * 1000L
        val reportFiles = reportsDir.listFiles { file ->
            file.isFile && file.name.startsWith("routinely_") && file.name.endsWith("_wellness_report_", false).not() && file.name.endsWith(".pdf")
        }?.sortedByDescending { it.lastModified() }.orEmpty()
        reportFiles.forEachIndexed { index, file ->
            if (index >= 5 || file.lastModified() < cutoff) {
                runCatching { file.delete() }
            }
        }
    }

    private fun sharePdf(context: Context, file: File) {
        if (context is Activity && (context.isFinishing || context.isDestroyed)) return
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_SUBJECT, "Wellness Report")
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        try {
            context.startActivity(Intent.createChooser(intent, "Share Wellness Report"))
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(context, "No app available to share PDF reports.", Toast.LENGTH_SHORT).show()
        }
    }
}
