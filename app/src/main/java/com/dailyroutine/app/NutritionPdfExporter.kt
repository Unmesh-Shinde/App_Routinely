package com.dailyroutine.app

import android.content.ContentValues
import android.content.Context
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import java.io.FileOutputStream

object NutritionPdfExporter {

    private const val TAG = "NutritionPdfExporter"
    const val PDF_FILE_NAME = "Routinely_Nutrition_Fair_Use_Guide.pdf"

    fun generatePdf(context: Context): File? {
        val pdfDocument = PdfDocument()
        return try {
            val pageWidth = 595 // Standard A4 width in points
            val pageHeight = 842 // Standard A4 height in points
            val margin = 32f
            val maxLineWidth = pageWidth - (margin * 2f)

            var pageNumber = 1
            var pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create()
            var page = pdfDocument.startPage(pageInfo)
            var canvas = page.canvas
            var pageFinished = false

            val titlePaint = Paint().apply {
                color = Color.parseColor("#17351E")
                textSize = 18f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                isAntiAlias = true
            }

            val subtitlePaint = Paint().apply {
                color = Color.parseColor("#4CAF50")
                textSize = 11f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                isAntiAlias = true
            }

            val headerPaint = Paint().apply {
                color = Color.parseColor("#2E7D32")
                textSize = 12f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                isAntiAlias = true
            }

            val bodyPaint = Paint().apply {
                color = Color.parseColor("#333333")
                textSize = 9.5f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
                isAntiAlias = true
            }

            val metaPaint = Paint().apply {
                color = Color.parseColor("#666666")
                textSize = 8.5f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.ITALIC)
                isAntiAlias = true
            }

            var y = margin + 18f

            fun finishCurrentPage() {
                if (!pageFinished) {
                    metaPaint.textAlign = Paint.Align.RIGHT
                    canvas.drawText("Page $pageNumber", pageWidth - margin, pageHeight - margin, metaPaint)
                    metaPaint.textAlign = Paint.Align.LEFT
                    pdfDocument.finishPage(page)
                    pageFinished = true
                }
            }

            fun checkPageOverflow(requiredHeight: Float) {
                if (y + requiredHeight > pageHeight - margin - 20f) {
                    finishCurrentPage()

                    pageNumber++
                    pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create()
                    page = pdfDocument.startPage(pageInfo)
                    canvas = page.canvas
                    pageFinished = false
                    y = margin + 18f
                }
            }

            val isAck = UserSettingsStore.hasAcknowledgedNutritionPolicy(context)
            val ackDate = UserSettingsStore.getNutritionPolicyAcknowledgedDate(context)

            // --- Document Header ---
            canvas.drawText("ROUTINELY - NUTRITION & AI FAIR USE GUIDE", margin, y, titlePaint)
            y += 20f
            canvas.drawText("Official Guidelines for Calorie & Nutrient Estimation Engine", margin, y, subtitlePaint)
            y += 15f

            val headerMeta = if (isAck && !ackDate.isNullOrBlank()) {
                "Document Version: 1.0 • Acknowledgment Record: $ackDate"
            } else {
                "Document Version: 1.0 • Status: Pending Acknowledgment"
            }
            canvas.drawText(headerMeta, margin, y, metaPaint)
            y += 20f

            fun drawSection(title: String, paragraphs: List<String>) {
                checkPageOverflow(24f)
                canvas.drawText(title, margin, y, headerPaint)
                y += 15f

                for (p in paragraphs) {
                    val words = p.split(" ")
                    var line = ""
                    for (w in words) {
                        val testLine = if (line.isEmpty()) w else "$line $w"
                        val isWidthOver = bodyPaint.measureText(testLine) > maxLineWidth
                        if (isWidthOver && line.isNotEmpty()) {
                            checkPageOverflow(13f)
                            canvas.drawText(line, margin, y, bodyPaint)
                            y += 13f
                            line = w
                        } else {
                            line = testLine
                        }
                    }
                    if (line.isNotEmpty()) {
                        checkPageOverflow(13f)
                        canvas.drawText(line, margin, y, bodyPaint)
                        y += 13f
                    }
                    y += 3f
                }
                y += 6f
            }

            drawSection(
                "1. Purpose & Core AI Principles",
                listOf(
                    "Routinely integrates Gemini AI to provide natural language calorie and nutrient estimations for your meal plan.",
                    "To maintain low latency, fast response times, and prevent quota exhaustion for all users, fair-use calculation limits and cached estimation rules are applied."
                )
            )

            drawSection(
                "2. Daily Meal Category Limits",
                listOf(
                    "Each calendar date allows up to two active meals per category (Breakfast, Lunch, Dinner, Snack). This limits saved plan entries; AI request quotas are separate.",
                    "Deleting a meal frees an active meal slot but does not restore the date/category's addition or replacement estimate allowance."
                )
            )

            drawSection(
                "3. AI Estimation Allowances",
                listOf(
                    "Each category and calendar date has up to 9 permanent fresh-estimate requests: 2 initial meal estimates, 1 replacement estimate, and up to 6 estimates for two edits on each of three meal entries.",
                    "Historical edits use the meal date's allowance. Allowances never expire or transfer between dates. Deleting a meal does not use or restore an allowance.",
                    "A local cache hit uses no AI request; a fresh estimate does."
                )
            )

            drawSection(
                "4. Per-Meal Edit Cap & Lifetime Rules",
                listOf(
                    "Updating AI Fields: Changing a meal's Name, Details, or Category, or requesting a fresh estimate, consumes 1 allowed edit (capped at 2 lifetime edits per meal).",
                    "Unlimited Non-AI Updates: Adjusting meal time or toggling reminder switches does NOT consume edit attempts."
                )
            )

            drawSection(
                "5. Automatic Retry Schedule & Batch Queue",
                listOf(
                    "When temporary network or server errors occur on an initial estimate, the meal is queued for automatic retries at 30 minutes, 45 minutes, and 1 hour, followed by overnight and morning retry windows at 12 AM, 2 AM, 6 AM, and 8 AM.",
                    "Queued items are processed sequentially (up to 4 due meals per background run)."
                )
            )

            drawSection(
                "6. Automatic Estimate Retries",
                listOf(
                    "Failed estimates use a separate automatic retry allowance of up to 8 retries per category and calendar date, tied to the meal date.",
                    "Automatic retries do not consume your 9 manual estimate allowances."
                )
            )

            val ackStatusLine = if (isAck && !ackDate.isNullOrBlank()) {
                "Recorded Acknowledgment Date: $ackDate"
            } else {
                "Recorded Acknowledgment Date: Pending (Not yet acknowledged by user)"
            }

            drawSection(
                "7. User Declaration & Compliance",
                listOf(
                    "By acknowledging this policy, the user confirms that they have read and understood the fair-use rules for Routinely's AI Nutrition features.",
                    ackStatusLine
                )
            )

            finishCurrentPage()

            val reportsDir = File(context.cacheDir, "reports").apply { mkdirs() }
            val outputFile = File(reportsDir, PDF_FILE_NAME)
            FileOutputStream(outputFile).use { pdfDocument.writeTo(it) }

            saveCopyToDownloads(context, outputFile)
            AppLogger.d(TAG, "Successfully generated PDF: ${outputFile.absolutePath}")
            outputFile
        } catch (e: Exception) {
            AppLogger.e(TAG, "Failed to write PDF: ${e.message}")
            null
        } finally {
            pdfDocument.close()
        }
    }

    private fun saveCopyToDownloads(context: Context, sourceFile: File) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching {
                val resolver = context.contentResolver
                val collection = MediaStore.Downloads.EXTERNAL_CONTENT_URI
                resolver.delete(
                    collection,
                    "${MediaStore.Downloads.DISPLAY_NAME} = ?",
                    arrayOf(PDF_FILE_NAME)
                )
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, PDF_FILE_NAME)
                    put(MediaStore.Downloads.MIME_TYPE, "application/pdf")
                    put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                }
                val uri = resolver.insert(collection, values) ?: return
                resolver.openOutputStream(uri)?.use { out ->
                    sourceFile.inputStream().use { input -> input.copyTo(out) }
                }
            }
        } else {
            runCatching {
                val downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                if (!downloadsDir.exists()) downloadsDir.mkdirs()
                sourceFile.copyTo(File(downloadsDir, PDF_FILE_NAME), overwrite = true)
            }
        }
    }
}
