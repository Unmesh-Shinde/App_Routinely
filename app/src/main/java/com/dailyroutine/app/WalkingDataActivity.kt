package com.dailyroutine.app

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.widget.*
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.Toolbar
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.tabs.TabLayout
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.*

class WalkingDataActivity : AppCompatActivity() {

    private lateinit var healthDataManager: HealthDataManager
    private lateinit var weeklyAdapter: WeeklyGraphAdapter
    private val monthlySnapHelper = androidx.recyclerview.widget.PagerSnapHelper()
    private var stepGoal: Int = 10000

    private companion object {
        private const val BAR_MAX_HEIGHT_DP = 200
        private const val WEEKLY_STEPS_BAR_SCALE = 20_000
        private const val MONTHLY_STEPS_BAR_SCALE = 140_000
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_walking_data)
        InsetHelper.applyTopPadding(findViewById(R.id.appBar))
        InsetHelper.applyBottomPadding(findViewById(R.id.contentRoot))

        val toolbar = findViewById<Toolbar>(R.id.toolbar)
        setSupportActionBar(toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        toolbar.navigationIcon?.setTint(ContextCompat.getColor(this, R.color.textPrimary))
        toolbar.setNavigationOnClickListener { finish() }

        healthDataManager = HealthDataManager(this)
        
        stepGoal = healthDataManager.getDailyStepGoal()
        updateGoalDisplay()

        findViewById<Button>(R.id.btnEditStepGoal).setOnClickListener { showStepGoalDialog() }
        findViewById<View>(R.id.cardDistance).setOnClickListener {
            startActivity(Intent(this, DistanceActivity::class.java))
        }

        // Navigation shortcuts to Weekly tab
        findViewById<View>(R.id.tvCurrentSteps).setOnClickListener {
            findViewById<TabLayout>(R.id.tabLayout).getTabAt(1)?.select()
        }

        setupTabs()
        setupWeeklyGraph()
        setupMonthlyGraph()
        refreshTodayView()
    }

    private fun setupMonthlyGraph() {
        val rv = findViewById<RecyclerView>(R.id.rvMonthlySteps)
        if (rv.onFlingListener == null) {
            monthlySnapHelper.attachToRecyclerView(rv)
        }
    }

    override fun onResume() {
        super.onResume()
        if (::healthDataManager.isInitialized) {
            stepGoal = healthDataManager.getDailyStepGoal()
            updateGoalDisplay()
            when (findViewById<TabLayout>(R.id.tabLayout).selectedTabPosition) {
                0 -> refreshTodayView()
                1 -> refreshWeeklyView()
                2 -> refreshMonthlyView()
            }
        }
    }

    private fun setupWeeklyGraph() {
        val rv = findViewById<RecyclerView>(R.id.rvWeeklyStepsGraph)
        rv.layoutManager = LinearLayoutManager(this, RecyclerView.HORIZONTAL, false)
        weeklyAdapter = WeeklyGraphAdapter()
        rv.adapter = weeklyAdapter
    }

    private fun showStepGoalDialog() {
        val input = EditText(this).apply {
            hint = "e.g. 10000"
            inputType = android.text.InputType.TYPE_CLASS_NUMBER
            setText(stepGoal.toString())
        }
        
        MaterialAlertDialogBuilder(this)
            .setTitle("Set Daily Step Goal")
            .setView(input)
            .setPositiveButton("Save") { _, _ ->
                val goal = input.text.toString().toIntOrNull() ?: 10000
                stepGoal = goal
                healthDataManager.setDailyStepGoal(goal)
                updateGoalDisplay()
                when (findViewById<TabLayout>(R.id.tabLayout).selectedTabPosition) {
                    1 -> refreshWeeklyView()
                    2 -> refreshMonthlyView()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun updateGoalDisplay() {
        findViewById<TextView>(R.id.tvStepGoal).text = getString(R.string.step_goal_value, stepGoal)
    }

    private fun setupTabs() {
        val tabLayout = findViewById<TabLayout>(R.id.tabLayout)
        val vToday = findViewById<View>(R.id.viewToday)
        val vWeekly = findViewById<View>(R.id.viewWeekly)
        val vMonthly = findViewById<View>(R.id.viewMonthly)

        tabLayout.addOnTabSelectedListener(object : TabLayout.OnTabSelectedListener {
            override fun onTabSelected(tab: TabLayout.Tab?) {
                vToday.visibility = if (tab?.position == 0) View.VISIBLE else View.GONE
                vWeekly.visibility = if (tab?.position == 1) View.VISIBLE else View.GONE
                vMonthly.visibility = if (tab?.position == 2) View.VISIBLE else View.GONE
                
                when (tab?.position) {
                    0 -> refreshTodayView()
                    1 -> refreshWeeklyView()
                    2 -> refreshMonthlyView()
                }
            }
            override fun onTabUnselected(tab: TabLayout.Tab?) {}
            override fun onTabReselected(tab: TabLayout.Tab?) {}
        })
    }

    private fun refreshTodayView() {
        val todayStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        val stepsStr = healthDataManager.getSteps().replace(",", "")
        val steps = stepsStr.toIntOrNull() ?: 0
        
        findViewById<TextView>(R.id.tvCurrentSteps).text = "%,d".format(Locale.US, steps)
        
        val syncedDistance = healthDataManager.getHistoricalDistance(todayStr)
        findViewById<TextView>(R.id.tvDistance).text = getString(R.string.distance_km_value, syncedDistance)
        val duration = healthDataManager.getHistoricalWalkingDuration(todayStr)
        findViewById<TextView>(R.id.tvDuration).text = getString(R.string.duration_min_value, duration)
    }

    private fun refreshWeeklyView() {
        lifecycleScope.launch {
            val today = Calendar.getInstance()
            val todayStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(today.time)
            val startRange = (today.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -(HealthDataManager.SYNC_HISTORY_DAYS - 1)) }
            val dateFormatter = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            
            // 🚀 BATCH FETCH
            val metricsMap = healthDataManager.getMetricsMap(dateFormatter.format(startRange.time), dateFormatter.format(today.time))

            val weekGroups = HistoryDateOrder.monthBoundedWeeklyGroups(HealthDataManager.SYNC_HISTORY_DAYS)
            val dayLabelFormatter = SimpleDateFormat("EEE", Locale.US)
            val dateBarFormatter = SimpleDateFormat("dd MMM", Locale.US)

            val graphItems = mutableListOf<WeeklyGraphItem>()
            val stepGraphColor = ContextCompat.getColor(this@WalkingDataActivity, R.color.graphSteps)

            weekGroups.forEachIndexed { weekIndex, weekDates ->
                weekDates.forEach { calendar ->
                    val dateStr = dateFormatter.format(calendar.time)
                    val metrics = metricsMap[dateStr]
                    val isConnected = healthDataManager.isConnected()
                    
                    val dailySteps = if (dateStr == todayStr) {
                        healthDataManager.getSteps().replace(",", "").toIntOrNull() ?: 0
                    } else if (isConnected) {
                        metrics?.steps?.toInt() ?: healthDataManager.getHistoricalSteps(dateStr).toInt()
                    } else 0
                    
                    val hasSignal = dailySteps >= 200

                    val sHeight = if (hasSignal && dailySteps > 0) (dailySteps.toDouble() * BAR_MAX_HEIGHT_DP.toDouble() / WEEKLY_STEPS_BAR_SCALE).toInt().coerceAtLeast(2) else 0

                    graphItems.add(WeeklyGraphItem(
                        dayLabel = dayLabelFormatter.format(calendar.time),
                        dateLabel = dateBarFormatter.format(calendar.time),
                        primaryValue = if (dailySteps > 0) formatStepText(dailySteps) else "0",
                        primaryHeightPx = dpToPx(sHeight.coerceAtMost(BAR_MAX_HEIGHT_DP)),
                        primaryColor = stepGraphColor,
                        primaryBackgroundRes = R.drawable.bg_step_bar_rounded,
                        secondaryValue = null,
                        secondaryHeightPx = 0,
                        showSecondaryBar = false,
                        hasSignal = hasSignal
                    ))
                }

                if (weekIndex != weekGroups.lastIndex) {
                    graphItems.add(WeeklyGraphItem(
                        dayLabel = "", dateLabel = "", primaryValue = "", primaryHeightPx = 0, primaryColor = 0, isDivider = true
                    ))
                }
            }

            withContext(Dispatchers.Main) {
                findViewById<GoalLineOverlayView>(R.id.weeklyStepsGoalOverlay).apply {
                    visibility = View.VISIBLE
                    setGoalLines(stepsGoalLines(stepGoal.toDouble(), WEEKLY_STEPS_BAR_SCALE.toDouble()))
                }
                weeklyAdapter.submitList(graphItems)
            }
        }
    }

    private fun formatStepText(steps: Int): String {
        return if (steps >= 1000) "%.1fk".format(Locale.US, steps / 1000.0) else steps.toString()
    }

    private fun refreshMonthlyView() {
        lifecycleScope.launch {
            val rv = findViewById<RecyclerView>(R.id.rvMonthlySteps)
            val stepGraphColor = ContextCompat.getColor(this@WalkingDataActivity, R.color.graphSteps)

            val monthDataList = withContext(Dispatchers.IO) {
                val today = Calendar.getInstance().apply {
                    set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
                }
                val oldestSyncedDay = HistoryDateOrder.oldestSyncedDate(HealthDataManager.SYNC_HISTORY_DAYS, today)
                val dateFormatter = SimpleDateFormat("yyyy-MM-dd", Locale.US)

                // Batch fetch
                val metricsMap = healthDataManager.getMetricsMap(dateFormatter.format(oldestSyncedDay.time), dateFormatter.format(today.time))

                val result = mutableListOf<MonthData>()
                val calendar = oldestSyncedDay.clone() as Calendar
                calendar.firstDayOfWeek = Calendar.MONDAY
                calendar.set(Calendar.DAY_OF_MONTH, 1)

                val monthFormatter = SimpleDateFormat("MMMM", Locale.US)
                val yearFormatter = SimpleDateFormat("yyyy", Locale.US)
                val rangeFormatter = SimpleDateFormat("dd MMM", Locale.US)

                while (!calendar.after(today)) {
                    val monthName = monthFormatter.format(calendar.time)
                    val yearName = yearFormatter.format(calendar.time)
                    val currentMonth = calendar.get(Calendar.MONTH)
                    val isCurrentMonth = calendar.get(Calendar.YEAR) == today.get(Calendar.YEAR) && currentMonth == today.get(Calendar.MONTH)

                    val barItems = mutableListOf<BarItem>()
                    var weekIndex = 1

                    if (isCurrentMonth) {
                        HistoryDateOrder.monthWeeksForMonthlyView(calendar, today).forEach { week ->
                            var weekSteps = 0L

                            week.dates.forEach { day ->
                                val dateKey = dateFormatter.format(day.time)
                                if (!day.before(oldestSyncedDay) && !day.after(today)) {
                                    val m = metricsMap[dateKey]
                                    weekSteps += m?.steps ?: healthDataManager.getHistoricalSteps(dateKey)
                                }
                            }

                            val heightSteps = (weekSteps.toDouble() * 200.0 / MONTHLY_STEPS_BAR_SCALE.toDouble()).toInt().coerceIn(if (weekSteps > 0) 2 else 0, 200)

                            barItems.add(BarItem(BarData(
                                label = "Week $weekIndex",
                                date = rangeFormatter.format(week.start.time),
                                valueDisplay = if (weekSteps > 0) formatStepText(weekSteps.toInt()) else "0",
                                heightPx = dpToPx(heightSteps),
                                color = stepGraphColor,
                                backgroundRes = R.drawable.bg_step_bar_rounded,
                                isDoubleBar = false,
                                isEmpty = weekSteps < 200
                            )))
                            weekIndex++
                        }

                        calendar.add(Calendar.MONTH, 1)
                        calendar.set(Calendar.DAY_OF_MONTH, 1)
                        if (barItems.isNotEmpty()) {
                            result.add(MonthData(monthName, yearName, barItems, stepsGoalLines(stepGoal * 7.0, MONTHLY_STEPS_BAR_SCALE.toDouble())))
                        }
                        continue
                    }

                    while (calendar.get(Calendar.MONTH) == currentMonth) {
                        var weekSteps = 0L
                        val weekStart = calendar.time

                        var isWeekOver = false
                        while (!isWeekOver) {
                            val dateKey = dateFormatter.format(calendar.time)
                            if (!calendar.before(oldestSyncedDay) && !calendar.after(today)) {
                                val m = metricsMap[dateKey]
                                weekSteps += m?.steps ?: healthDataManager.getHistoricalSteps(dateKey)
                            }

                            val isSunday = (calendar.get(Calendar.DAY_OF_WEEK) == Calendar.SUNDAY)

                            calendar.add(Calendar.DAY_OF_YEAR, 1)
                            val isNewMonth = (calendar.get(Calendar.MONTH) != currentMonth)
                            val isAfterToday = calendar.after(today)

                            if (isSunday || isNewMonth || isAfterToday) {
                                isWeekOver = true
                            }
                        }

                        val displayValSteps = if (weekSteps > 0) formatStepText(weekSteps.toInt()) else "-"
                        val heightSteps = (weekSteps.toDouble() * 200.0 / MONTHLY_STEPS_BAR_SCALE.toDouble()).toInt().coerceIn(if (weekSteps > 0) 2 else 0, 200)

                        barItems.add(BarItem(BarData(
                            label = "Week $weekIndex",
                            date = rangeFormatter.format(weekStart),
                            valueDisplay = displayValSteps,
                            heightPx = dpToPx(heightSteps),
                            color = stepGraphColor,
                            backgroundRes = R.drawable.bg_step_bar_rounded,
                            isDoubleBar = false
                        )))
                        weekIndex++
                    }

                    if (barItems.isNotEmpty()) {
                        result.add(MonthData(monthName, yearName, barItems, stepsGoalLines(stepGoal * 7.0, MONTHLY_STEPS_BAR_SCALE.toDouble())))
                    }
                }
                result
            }

            rv.adapter = MonthGraphAdapter(monthDataList.asReversed())
        }
    }

    private fun dpToPx(dp: Int): Int = (dp * resources.displayMetrics.density).toInt()

    private fun stepsGoalLines(goal: Double, maxValue: Double): List<GoalLineSpec> {
        return if (goal > 0.0) listOf(
            GoalLineSpec(
                value = goal,
                maxValue = maxValue,
                label = "Steps Goal: %,d".format(Locale.US, goal.toLong()),
                color = ContextCompat.getColor(this, R.color.graphSteps)
            )
        ) else emptyList()
    }
}
