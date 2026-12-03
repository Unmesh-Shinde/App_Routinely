package com.dailyroutine.app

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.util.AttributeSet
import android.util.TypedValue
import android.view.View
import androidx.core.content.ContextCompat
import java.util.Locale
import kotlin.math.min

internal data class WeightMixSegment(
    val label: String,
    val weight: Float,
    val startAngle: Float,
    val sweepAngle: Float
)

internal object WeightMixSegmentMath {
    const val MAX_TOTAL_WEIGHT = 10f

    fun computeSegments(
        sleep: Float,
        nutrition: Float,
        workout: Float,
        steps: Float
    ): List<WeightMixSegment> {
        val entries = listOf(
            "Sleep" to sleep.coerceAtLeast(0f),
            "Nutrition" to nutrition.coerceAtLeast(0f),
            "Workout" to workout.coerceAtLeast(0f),
            "Steps" to steps.coerceAtLeast(0f)
        )
        val nonZeroCount = entries.count { it.second > 0f }
        if (nonZeroCount == 0) return emptyList()

        val gapDeg = if (nonZeroCount > 1) 5f else 0f
        var currentStart = -90f
        val segments = mutableListOf<WeightMixSegment>()

        entries.forEach { (label, weight) ->
            if (weight > 0f) {
                val fullSweep = (weight / MAX_TOTAL_WEIGHT).coerceIn(0f, 1f) * 360f
                val drawSweep = if (gapDeg > 0f) {
                    (fullSweep - gapDeg).coerceAtLeast(min(fullSweep, 2f))
                } else {
                    fullSweep
                }
                segments += WeightMixSegment(
                    label = label,
                    weight = weight,
                    startAngle = currentStart + gapDeg / 2f,
                    sweepAngle = drawSweep
                )
                currentStart += fullSweep
            }
        }
        return segments
    }
}

class WeightMixRingView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private var sleepWeight = 4f
    private var nutritionWeight = 2f
    private var workoutWeight = 2f
    private var stepsWeight = 2f

    private val arcBounds = RectF()
    private val density = resources.displayMetrics.density
    private val ringStrokePx = 14f * density

    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = ringStrokePx
        strokeCap = Paint.Cap.ROUND
        color = ContextCompat.getColor(context, R.color.cardStroke)
        alpha = 140
    }

    private val segmentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = ringStrokePx
        strokeCap = Paint.Cap.ROUND
    }

    private val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 19f, resources.displayMetrics)
        typeface = Typeface.create("sans-serif", Typeface.BOLD)
    }

    private val captionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 11f, resources.displayMetrics)
        color = ContextCompat.getColor(context, R.color.textSecondary)
    }

    fun setWeights(sleep: Float, nutrition: Float, workout: Float, steps: Float) {
        sleepWeight = sleep.coerceAtLeast(0f)
        nutritionWeight = nutrition.coerceAtLeast(0f)
        workoutWeight = workout.coerceAtLeast(0f)
        stepsWeight = steps.coerceAtLeast(0f)
        contentDescription = "Weight distribution: Sleep ${formatWeight(sleepWeight)}, " +
            "Nutrition ${formatWeight(nutritionWeight)}, Workout ${formatWeight(workoutWeight)}, " +
            "Steps ${formatWeight(stepsWeight)}"
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val size = min(width - paddingLeft - paddingRight, height - paddingTop - paddingBottom).toFloat()
        if (size <= ringStrokePx) return

        val cx = paddingLeft + (width - paddingLeft - paddingRight) / 2f
        val cy = paddingTop + (height - paddingTop - paddingBottom) / 2f
        val radius = (size - ringStrokePx) / 2f
        arcBounds.set(cx - radius, cy - radius, cx + radius, cy + radius)

        canvas.drawOval(arcBounds, trackPaint)

        val colorByLabel = mapOf(
            "Sleep" to ContextCompat.getColor(context, R.color.healthSleep),
            "Nutrition" to ContextCompat.getColor(context, R.color.healthNutrition),
            "Workout" to ContextCompat.getColor(context, R.color.healthWorkout),
            "Steps" to ContextCompat.getColor(context, R.color.healthWalking)
        )

        val segments = WeightMixSegmentMath.computeSegments(
            sleep = sleepWeight,
            nutrition = nutritionWeight,
            workout = workoutWeight,
            steps = stepsWeight
        )
        segments.forEach { segment ->
            segmentPaint.color = colorByLabel[segment.label] ?: ContextCompat.getColor(context, R.color.healthWellness)
            canvas.drawArc(arcBounds, segment.startAngle, segment.sweepAngle, false, segmentPaint)
        }

        val total = sleepWeight + nutritionWeight + workoutWeight + stepsWeight
        valuePaint.color = ContextCompat.getColor(
            context,
            if (total == WeightMixSegmentMath.MAX_TOTAL_WEIGHT) R.color.textPrimary else R.color.nutritionWarning
        )
        val totalText = "${formatWeight(total)} / 10"
        val valueY = cy - (valuePaint.descent() + valuePaint.ascent()) / 2f - 6f * density
        val captionY = valueY + 16f * density
        canvas.drawText(totalText, cx, valueY, valuePaint)
        canvas.drawText("Weight Mix", cx, captionY, captionPaint)
    }

    private fun formatWeight(value: Float): String =
        if (value % 1f == 0f) value.toInt().toString() else "%.1f".format(Locale.US, value)
}
