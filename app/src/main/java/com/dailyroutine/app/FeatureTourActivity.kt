package com.dailyroutine.app

import android.animation.ValueAnimator
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.google.android.material.button.MaterialButton
import kotlin.math.abs

internal object FeatureTourPreferences {
    private const val PREFS_NAME = "app_prefs"
    private const val KEY_HAS_SEEN = "has_seen_feature_tour"

    fun hasSeen(context: android.content.Context): Boolean =
        context.getSharedPreferences(PREFS_NAME, android.content.Context.MODE_PRIVATE).getBoolean(KEY_HAS_SEEN, false)

    fun markSeen(context: android.content.Context) {
        context.getSharedPreferences(PREFS_NAME, android.content.Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_HAS_SEEN, true).apply()
    }
}

/** A short, illustrated introduction shown once after a user's first sign-in. */
class FeatureTourActivity : AppCompatActivity() {
    private data class Slide(
        val kicker: String,
        val title: String,
        val body: String,
        val image: Int,
        val primaryTint: Int?,
        val miniOneImage: Int,
        val miniOneBg: Int,
        val miniTwoImage: Int,
        val miniTwoBg: Int,
        val iconBg: Int,
        val accentSurface: Int,
        val highlights: List<String>
    )

    private val slides by lazy {
        listOf(
            Slide(
                kicker = "ROUTINES & REMINDERS",
                title = "Plan Your Day With Clarity",
                body = "Schedule meals, workouts, hydration, sleep, and daily to-dos with fixed or interval alerts, and tap Done or Snooze right from notifications.",
                image = R.drawable.ic_task,
                primaryTint = R.color.iconTask,
                miniOneImage = R.drawable.ic_alarm,
                miniOneBg = R.color.badgeReminder,
                miniTwoImage = R.drawable.ic_meditation,
                miniTwoBg = R.color.badgeMeditation,
                iconBg = R.color.badgeTask,
                accentSurface = R.color.surfaceReminder,
                highlights = listOf("9 categories", "Interval alerts", "Done & Snooze")
            ),
            Slide(
                kicker = "WORKOUTS & MOVEMENT",
                title = "Move On Your Schedule",
                body = "Plan strength, cardio, HIIT, or mobility sessions by date, reuse workout templates, and track steps, distance, and estimated calorie burn.",
                image = R.drawable.ic_workout,
                primaryTint = R.color.iconWorkout,
                miniOneImage = R.drawable.ic_steps,
                miniOneBg = R.color.badgeWalking,
                miniTwoImage = R.drawable.ic_calories,
                miniTwoBg = R.color.badgeCalories,
                iconBg = R.color.badgeWorkout,
                accentSurface = R.color.surfaceWorkout,
                highlights = listOf("Date plans", "Templates", "MET burn")
            ),
            Slide(
                kicker = "MEALS & HYDRATION",
                title = "Fuel Every Goal Easily",
                body = "Organize daily meals with reusable templates, get AI-powered calorie and nutrient insights, and log water intake from the dashboard or home widget.",
                image = R.drawable.ic_food_fruit_bowl,
                primaryTint = null,
                miniOneImage = R.drawable.ic_water,
                miniOneBg = R.color.badgeHydration,
                miniTwoImage = R.drawable.ic_breakfast,
                miniTwoBg = R.color.badgeBreakfast,
                iconBg = R.color.badgeNutrition,
                accentSurface = R.color.surfaceNutrition,
                highlights = listOf("Meal templates", "AI nutrition", "Water log")
            ),
            Slide(
                kicker = "HEALTH CONNECT & INSIGHTS",
                title = "Sync Health Data Effortlessly",
                body = "Connect Android Health Connect to sync steps, sleep, distance, calories, and weight into your daily habit score, 180-day reports, and private Drive backups.",
                image = R.drawable.ic_health_sync,
                primaryTint = R.color.healthSync,
                miniOneImage = R.drawable.ic_sleep,
                miniOneBg = R.color.badgeSleep,
                miniTwoImage = R.drawable.ic_weight,
                miniTwoBg = R.color.badgeWeight,
                iconBg = R.color.badgeWellness,
                accentSurface = R.color.surfaceWellness,
                highlights = listOf("Health Connect", "Habit score", "PDF & Drive")
            )
        )
    }

    private var current = 0
    private lateinit var illustration: FrameLayout
    private lateinit var kicker: TextView
    private lateinit var orb: View
    private lateinit var miniOne: ImageView
    private lateinit var miniTwo: ImageView
    private lateinit var icon: ImageView
    private lateinit var title: TextView
    private lateinit var body: TextView
    private lateinit var highlightsRow: LinearLayout
    private lateinit var dots: LinearLayout
    private lateinit var backButton: MaterialButton
    private lateinit var nextButton: MaterialButton
    private val dotAnimators = mutableListOf<ValueAnimator>()
    private val transitionInterpolator = DecelerateInterpolator(1.5f)
    private var downX = 0f

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (current > 0) showPage(current - 1) else finishTour()
            }
        })
        buildScreen()
        renderSlide(animateDirection = 0)
    }

    override fun onDestroy() {
        cancelRunningTransitions()
        super.onDestroy()
    }

    private fun buildScreen() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(24), dp(22), dp(24), dp(20))
            setBackgroundColor(ContextCompat.getColor(this@FeatureTourActivity, R.color.bgPage))
        }
        val baseLeft = root.paddingLeft
        val baseTop = root.paddingTop
        val baseRight = root.paddingRight
        val baseBottom = root.paddingBottom
        ViewCompat.setOnApplyWindowInsetsListener(root) { view, windowInsets ->
            val safeInsets = windowInsets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            view.setPadding(
                baseLeft + safeInsets.left,
                baseTop + safeInsets.top,
                baseRight + safeInsets.right,
                baseBottom + safeInsets.bottom
            )
            windowInsets
        }
        val top = LinearLayout(this).apply { gravity = Gravity.END; orientation = LinearLayout.HORIZONTAL }
        val skip = TextView(this).apply {
            text = "Skip"
            textSize = 15f
            setTextColor(ContextCompat.getColor(this@FeatureTourActivity, R.color.textSecondary))
            setPadding(dp(12), dp(8), dp(4), dp(8))
            setOnClickListener { finishTour() }
        }
        top.addView(skip)
        root.addView(top, LinearLayout.LayoutParams(-1, dp(42)))

        illustration = FrameLayout(this).apply {
            background = rounded(ContextCompat.getColor(this@FeatureTourActivity, R.color.primaryLight), 32)
            clipToOutline = true
        }
        kicker = TextView(this).apply {
            textSize = 11f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            letterSpacing = 0.08f
            setTextColor(ContextCompat.getColor(this@FeatureTourActivity, R.color.textPrimary))
            setPadding(dp(12), dp(6), dp(12), dp(6))
            elevation = dp(3).toFloat()
        }
        illustration.addView(
            kicker,
            FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.START).apply {
                setMargins(dp(16), dp(16), 0, 0)
            }
        )
        orb = View(this)
        illustration.addView(orb, FrameLayout.LayoutParams(dp(186), dp(186), Gravity.CENTER))

        miniOne = ImageView(this).apply {
            setPadding(dp(12), dp(12), dp(12), dp(12))
            elevation = dp(5).toFloat()
        }
        illustration.addView(
            miniOne,
            FrameLayout.LayoutParams(dp(54), dp(54), Gravity.TOP or Gravity.END).apply {
                setMargins(0, dp(44), dp(24), 0)
            }
        )
        miniTwo = ImageView(this).apply {
            setPadding(dp(12), dp(12), dp(12), dp(12))
            elevation = dp(5).toFloat()
        }
        illustration.addView(
            miniTwo,
            FrameLayout.LayoutParams(dp(54), dp(54), Gravity.BOTTOM or Gravity.START).apply {
                setMargins(dp(24), 0, 0, dp(22))
            }
        )
        icon = ImageView(this).apply {
            elevation = dp(8).toFloat()
        }
        illustration.addView(icon, FrameLayout.LayoutParams(dp(116), dp(116), Gravity.CENTER))
        root.addView(
            illustration,
            LinearLayout.LayoutParams(-1, 0, 1f).apply { setMargins(0, dp(8), 0, dp(20)) }
        )

        title = TextView(this).apply {
            textSize = 26f
            setTextColor(ContextCompat.getColor(this@FeatureTourActivity, R.color.textPrimary))
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
            gravity = Gravity.CENTER
        }
        root.addView(title, LinearLayout.LayoutParams(-1, -2).apply { setMargins(0, 0, 0, dp(10)) })

        body = TextView(this).apply {
            textSize = 15.5f
            setTextColor(ContextCompat.getColor(this@FeatureTourActivity, R.color.textSecondary))
            gravity = Gravity.CENTER
            setLineSpacing(dp(3).toFloat(), 1f)
        }
        root.addView(body, LinearLayout.LayoutParams(-1, -2).apply { setMargins(dp(4), 0, dp(4), dp(14)) })

        highlightsRow = LinearLayout(this).apply {
            gravity = Gravity.CENTER
            orientation = LinearLayout.HORIZONTAL
        }
        root.addView(highlightsRow, LinearLayout.LayoutParams(-1, -2).apply { setMargins(0, 0, 0, dp(12)) })

        dots = LinearLayout(this).apply { gravity = Gravity.CENTER; orientation = LinearLayout.HORIZONTAL }
        root.addView(dots, LinearLayout.LayoutParams(-1, dp(30)).apply { setMargins(0, dp(2), 0, dp(8)) })

        val actions = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; orientation = LinearLayout.HORIZONTAL }
        backButton = MaterialButton(this).apply { text = "Back"; isAllCaps = false; setOnClickListener { showPage(current - 1) } }
        nextButton = MaterialButton(this).apply { text = "Next"; isAllCaps = false; setOnClickListener { if (current == slides.lastIndex) finishTour() else showPage(current + 1) } }
        actions.addView(backButton, LinearLayout.LayoutParams(0, dp(54), 1f).apply { setMargins(0, 0, dp(8), 0) })
        actions.addView(nextButton, LinearLayout.LayoutParams(0, dp(54), 1f).apply { setMargins(dp(8), 0, 0, 0) })
        root.addView(actions, LinearLayout.LayoutParams(-1, dp(58)))

        setContentView(root)
        ViewCompat.requestApplyInsets(root)
        root.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> { downX = event.x; true }
                MotionEvent.ACTION_UP -> {
                    val delta = event.x - downX
                    if (abs(delta) > dp(56)) showPage((current + if (delta < 0) 1 else -1).coerceIn(0, slides.lastIndex))
                    true
                }
                else -> true
            }
        }
    }

    private fun renderSlide(animateDirection: Int) {
        cancelRunningTransitions()

        val slide = slides[current]
        val isNightMode = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        val elevatedSurface = if (isNightMode) ContextCompat.getColor(this, R.color.cardBg) else Color.WHITE
        val strokeColor = ContextCompat.getColor(this, R.color.cardStroke)

        kicker.text = slide.kicker
        kicker.background = rounded(elevatedSurface, 999, strokeColor)

        title.text = slide.title
        body.text = slide.body

        orb.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(elevatedSurface)
            alpha = if (isNightMode) 220 else 190
        }

        icon.setImageResource(slide.image)
        val iconPadding = dp(if (slide.primaryTint == null) 14 else 24)
        icon.setPadding(iconPadding, iconPadding, iconPadding, iconPadding)
        icon.background = rounded(ContextCompat.getColor(this, slide.iconBg), 30)
        if (slide.primaryTint != null) {
            icon.setColorFilter(ContextCompat.getColor(this, slide.primaryTint))
        } else {
            icon.clearColorFilter()
        }

        miniOne.setImageResource(slide.miniOneImage)
        miniOne.background = rounded(ContextCompat.getColor(this, slide.miniOneBg), 18, strokeColor)
        miniTwo.setImageResource(slide.miniTwoImage)
        miniTwo.background = rounded(ContextCompat.getColor(this, slide.miniTwoBg), 18, strokeColor)

        illustration.background = rounded(ContextCompat.getColor(this, slide.accentSurface), 32)

        highlightsRow.removeAllViews()
        slide.highlights.forEachIndexed { index, label ->
            val chip = TextView(this).apply {
                text = label
                textSize = 11.5f
                typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                setTextColor(ContextCompat.getColor(this@FeatureTourActivity, R.color.textPrimary))
                background = rounded(elevatedSurface, 999, strokeColor)
                setPadding(dp(11), dp(6), dp(11), dp(6))
                maxLines = 1
            }
            val params = LinearLayout.LayoutParams(-2, -2).apply {
                if (index > 0) marginStart = dp(6)
            }
            highlightsRow.addView(chip, params)
        }

        backButton.isEnabled = current > 0
        backButton.alpha = if (current > 0) 1f else 0.55f
        nextButton.text = if (current == slides.lastIndex) "Get started" else "Next"

        val shouldAnimate = animateDirection != 0 && ValueAnimator.areAnimatorsEnabled() && illustration.isAttachedToWindow
        updateDots(animate = shouldAnimate)

        if (shouldAnimate) {
            val shiftPx = animateDirection * dp(26).toFloat()
            listOf(illustration, title, body, highlightsRow).forEachIndexed { index, view ->
                view.translationX = shiftPx
                view.alpha = 0f
                view.animate()
                    .translationX(0f)
                    .alpha(1f)
                    .setStartDelay((index * 28).toLong())
                    .setDuration(230L)
                    .setInterpolator(transitionInterpolator)
                    .start()
            }
            listOf(icon, miniOne, miniTwo).forEachIndexed { index, badge ->
                badge.scaleX = 0.9f
                badge.scaleY = 0.9f
                badge.animate()
                    .scaleX(1f)
                    .scaleY(1f)
                    .setStartDelay((index * 25).toLong())
                    .setDuration(250L)
                    .setInterpolator(transitionInterpolator)
                    .start()
            }
        } else {
            listOf(illustration, title, body, highlightsRow).forEach { view ->
                view.translationX = 0f
                view.alpha = 1f
            }
            listOf(icon, miniOne, miniTwo).forEach { badge ->
                badge.scaleX = 1f
                badge.scaleY = 1f
            }
        }
    }

    private fun updateDots(animate: Boolean) {
        if (dots.childCount != slides.size) {
            dots.removeAllViews()
            slides.indices.forEach { index ->
                val dot = View(this).apply {
                    background = rounded(
                        ContextCompat.getColor(
                            this@FeatureTourActivity,
                            if (index == current) R.color.primary else R.color.cardStroke
                        ),
                        8
                    )
                }
                val width = dp(if (index == current) 22 else 8)
                dots.addView(
                    dot,
                    LinearLayout.LayoutParams(width, dp(8)).apply { setMargins(dp(4), 0, dp(4), 0) }
                )
            }
            return
        }

        slides.indices.forEach { index ->
            val dot = dots.getChildAt(index)
            val colorRes = if (index == current) R.color.primary else R.color.cardStroke
            dot.background = rounded(ContextCompat.getColor(this, colorRes), 8)
            val targetWidth = dp(if (index == current) 22 else 8)
            val params = dot.layoutParams as LinearLayout.LayoutParams
            val startWidth = params.width
            if (animate && startWidth != targetWidth) {
                val animator = ValueAnimator.ofInt(startWidth, targetWidth).apply {
                    duration = 200L
                    interpolator = transitionInterpolator
                    addUpdateListener { valueAnimator ->
                        params.width = valueAnimator.animatedValue as Int
                        dot.layoutParams = params
                    }
                    start()
                }
                dotAnimators += animator
            } else {
                params.width = targetWidth
                dot.layoutParams = params
            }
        }
    }

    private fun cancelRunningTransitions() {
        dotAnimators.forEach { it.cancel() }
        dotAnimators.clear()
        listOf(illustration, title, body, highlightsRow, icon, miniOne, miniTwo).forEach {
            it.animate().cancel()
        }
    }

    private fun showPage(page: Int) {
        if (page !in slides.indices || page == current) return
        val direction = if (page > current) 1 else -1
        current = page
        renderSlide(animateDirection = direction)
    }

    private fun finishTour() {
        FeatureTourPreferences.markSeen(this)
        finish()
    }

    private fun rounded(color: Int, radiusDp: Int, strokeColor: Int? = null) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radiusDp).toFloat()
        if (strokeColor != null) setStroke(dp(1), strokeColor)
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
