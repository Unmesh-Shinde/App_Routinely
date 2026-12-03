package com.dailyroutine.app

import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.google.android.material.button.MaterialButton
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class FeatureTourActivityTest {
    private val appContext = ApplicationProvider.getApplicationContext<android.content.Context>()

    @Before
    fun clearTourPreference() {
        appContext.getSharedPreferences("app_prefs", android.content.Context.MODE_PRIVATE)
            .edit().clear().commit()
    }

    @Test
    fun nextBackAndGetStartedNavigateSlidesAndPersistCompletion() {
        val controller = Robolectric.buildActivity(FeatureTourActivity::class.java).setup()
        val activity = controller.get()

        assertEquals("Plan Your Day With Clarity", title(activity))
        assertSlideDrawables(activity, R.drawable.ic_task, R.drawable.ic_alarm, R.drawable.ic_meditation, expectPrimaryTint = true)
        assertNoExaggeratedClaims(activity)
        assertFalse(FeatureTourPreferences.hasSeen(appContext))

        clickButton(activity, "Next")
        assertEquals("Move On Your Schedule", title(activity))
        assertSlideDrawables(activity, R.drawable.ic_workout, R.drawable.ic_steps, R.drawable.ic_calories, expectPrimaryTint = true)
        assertNoExaggeratedClaims(activity)

        clickButton(activity, "Next")
        assertEquals("Fuel Every Goal Easily", title(activity))
        assertSlideDrawables(activity, R.drawable.ic_food_fruit_bowl, R.drawable.ic_water, R.drawable.ic_breakfast, expectPrimaryTint = false)
        assertNoExaggeratedClaims(activity)

        clickButton(activity, "Next")
        assertEquals("Sync Health Data Effortlessly", title(activity))
        assertSlideDrawables(activity, R.drawable.ic_health_sync, R.drawable.ic_sleep, R.drawable.ic_weight, expectPrimaryTint = true)
        assertNoExaggeratedClaims(activity)

        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
        assertEquals(1f, findText(activity, "Sync Health Data Effortlessly").alpha, 0.01f)
        assertEquals(0f, findText(activity, "Sync Health Data Effortlessly").translationX, 0.01f)

        activity.onBackPressedDispatcher.onBackPressed()
        assertEquals("Fuel Every Goal Easily", title(activity))
        clickButton(activity, "Next")
        assertEquals("Sync Health Data Effortlessly", title(activity))
        clickButton(activity, "Get started")

        assertTrue(activity.isFinishing)
        assertTrue(FeatureTourPreferences.hasSeen(appContext))
        controller.pause().stop().destroy()
    }

    @Test
    fun skipMarksTourSeenAndPreferenceDefaultsToNotSeen() {
        assertFalse(FeatureTourPreferences.hasSeen(appContext))
        val controller = Robolectric.buildActivity(FeatureTourActivity::class.java).setup()
        val activity = controller.get()

        findText(activity, "Skip").performClick()

        assertTrue(activity.isFinishing)
        assertTrue(FeatureTourPreferences.hasSeen(appContext))
        controller.pause().stop().destroy()
    }

    @Test
    @Config(sdk = [30])
    fun screenContentAddsSystemBarAndCutoutInsetsToItsSafePadding() {
        val controller = Robolectric.buildActivity(FeatureTourActivity::class.java).setup()
        val activity = controller.get()
        val content = activity.findViewById<ViewGroup>(android.R.id.content)
        val root = content.getChildAt(0)
        val systemBars = Insets.of(0, 40, 0, 50)
        val cutout = Insets.of(12, 0, 12, 0)
        val insets = WindowInsetsCompat.Builder()
            .setInsets(WindowInsetsCompat.Type.systemBars(), systemBars)
            .setInsets(WindowInsetsCompat.Type.displayCutout(), cutout)
            .build()

        ViewCompat.dispatchApplyWindowInsets(root, insets)
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()

        assertEquals(dp(activity, 22) + 40, root.paddingTop)
        assertEquals(dp(activity, 20) + 50, root.paddingBottom)
        assertEquals(dp(activity, 24) + 12, root.paddingLeft)
        assertEquals(dp(activity, 24) + 12, root.paddingRight)
        controller.pause().stop().destroy()
    }

    @Test
    fun swipeNavigationUpdatesSlidesAndActiveDotWidthSmoothly() {
        val controller = Robolectric.buildActivity(FeatureTourActivity::class.java).setup()
        val activity = controller.get()
        val root = activity.findViewById<ViewGroup>(android.R.id.content).getChildAt(0) as ViewGroup
        val dots = root.getChildAt(5) as ViewGroup

        assertEquals(4, dots.childCount)
        assertTrue(dots.getChildAt(0).layoutParams.width > dots.getChildAt(1).layoutParams.width)

        val downLeft = android.view.MotionEvent.obtain(0L, 0L, android.view.MotionEvent.ACTION_DOWN, 400f, 300f, 0)
        val upLeft = android.view.MotionEvent.obtain(0L, 50L, android.view.MotionEvent.ACTION_UP, 50f, 300f, 0)
        root.dispatchTouchEvent(downLeft)
        root.dispatchTouchEvent(upLeft)
        downLeft.recycle()
        upLeft.recycle()
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()

        assertEquals("Move On Your Schedule", title(activity))
        assertTrue(dots.getChildAt(1).layoutParams.width > dots.getChildAt(0).layoutParams.width)

        val downRight = android.view.MotionEvent.obtain(0L, 100L, android.view.MotionEvent.ACTION_DOWN, 50f, 300f, 0)
        val upRight = android.view.MotionEvent.obtain(0L, 150L, android.view.MotionEvent.ACTION_UP, 400f, 300f, 0)
        root.dispatchTouchEvent(downRight)
        root.dispatchTouchEvent(upRight)
        downRight.recycle()
        upRight.recycle()
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()

        assertEquals("Plan Your Day With Clarity", title(activity))
        assertTrue(dots.getChildAt(0).layoutParams.width > dots.getChildAt(1).layoutParams.width)
        controller.pause().stop().destroy()
    }

    private fun assertSlideDrawables(
        activity: FeatureTourActivity,
        primaryResId: Int,
        miniOneResId: Int,
        miniTwoResId: Int,
        expectPrimaryTint: Boolean
    ) {
        val images = allViews(activity).filterIsInstance<ImageView>()
        assertEquals(3, images.size)
        images.forEach { assertNotNull(it.drawable) }

        val drawableIds = images.map { Shadows.shadowOf(it.drawable).createdFromResId }
        assertTrue(drawableIds.contains(primaryResId))
        assertTrue(drawableIds.contains(miniOneResId))
        assertTrue(drawableIds.contains(miniTwoResId))

        val primaryImage = images.first { Shadows.shadowOf(it.drawable).createdFromResId == primaryResId }
        if (expectPrimaryTint) {
            assertNotNull(primaryImage.colorFilter)
        } else {
            assertNull(primaryImage.colorFilter)
        }
    }

    private fun assertNoExaggeratedClaims(activity: FeatureTourActivity) {
        val visibleText = allViews(activity).filterIsInstance<TextView>().joinToString(" ") { it.text.toString() }
        val forbiddenTerms = listOf(
            "VitalFlow",
            "Streak Rewards",
            "Smart Lists",
            "Adaptive Plans",
            "Plate Builder",
            "Heart rate",
            "Live Wearables",
            "Hydration Rings",
            "3.2x"
        )
        forbiddenTerms.forEach { term ->
            assertFalse("Unexpected onboarding claim '$term' in: $visibleText", visibleText.contains(term, ignoreCase = true))
        }
    }

    private fun title(activity: FeatureTourActivity): String =
        allViews(activity).filterIsInstance<TextView>().first {
            it.text == "Plan Your Day With Clarity" ||
                it.text == "Move On Your Schedule" ||
                it.text == "Fuel Every Goal Easily" ||
                it.text == "Sync Health Data Effortlessly"
        }.text.toString()

    private fun clickButton(activity: FeatureTourActivity, label: String) {
        allViews(activity).filterIsInstance<MaterialButton>().first { it.text.toString() == label }.performClick()
    }

    private fun findText(activity: FeatureTourActivity, value: String): TextView =
        allViews(activity).filterIsInstance<TextView>().first { it.text.toString() == value }

    private fun allViews(activity: FeatureTourActivity): List<View> {
        val result = mutableListOf<View>()
        fun collect(view: View) {
            result += view
            if (view is ViewGroup) for (index in 0 until view.childCount) collect(view.getChildAt(index))
        }
        collect(activity.findViewById(android.R.id.content))
        return result
    }

    private fun dp(activity: FeatureTourActivity, value: Int): Int =
        (value * activity.resources.displayMetrics.density).toInt()
}
