package com.dailyroutine.app

import android.annotation.SuppressLint
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Color
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.TextView
import androidx.appcompat.widget.SwitchCompat
import androidx.core.content.ContextCompat
import androidx.core.widget.ImageViewCompat
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.card.MaterialCardView

internal enum class ReminderSection(
    val title: String,
    val windowLabel: String,
    val iconRes: Int,
    val badgeRes: Int,
    val tintRes: Int
) {
    MORNING("Morning", "5:00 AM - 11:59 AM", R.drawable.ic_breakfast, R.drawable.bg_circle_breakfast, R.color.iconBreakfast),
    AFTERNOON("Afternoon", "12:00 PM - 4:59 PM", R.drawable.ic_lunch, R.drawable.bg_circle_diet, R.color.iconNutrition),
    EVENING("Evening", "5:00 PM - 9:59 PM", R.drawable.ic_dinner, R.drawable.bg_circle_dinner, R.color.iconDinner),
    NIGHT("Night", "10:00 PM - 4:59 AM", R.drawable.ic_sleep, R.drawable.bg_circle_sleep, R.color.iconSleep),
    INTERVAL("Interval Reminders", "Repeating alerts", R.drawable.ic_alarm, R.drawable.bg_circle_reminders, R.color.iconReminder)
}

internal sealed class ReminderRow {
    data class Header(val section: ReminderSection, val count: Int) : ReminderRow()
    data class Item(val reminder: Reminder) : ReminderRow()
}

internal object ReminderGrouping {
    fun sectionFor(reminder: Reminder): ReminderSection {
        if (reminder.isIntervalBased) return ReminderSection.INTERVAL
        return when (reminder.hour) {
            in 5..11 -> ReminderSection.MORNING
            in 12..16 -> ReminderSection.AFTERNOON
            in 17..21 -> ReminderSection.EVENING
            else -> ReminderSection.NIGHT
        }
    }

    fun buildRows(reminders: List<Reminder>): List<ReminderRow> {
        if (reminders.isEmpty()) return emptyList()
        val grouped = reminders.groupBy { sectionFor(it) }
        val rows = mutableListOf<ReminderRow>()
        ReminderSection.entries.forEach { section ->
            val sectionItems = grouped[section].orEmpty()
            if (sectionItems.isNotEmpty()) {
                val sorted = when (section) {
                    ReminderSection.INTERVAL -> sectionItems.sortedWith(
                        compareBy<Reminder> { it.intervalMinutes }.thenBy { it.title.lowercase() }
                    )
                    ReminderSection.NIGHT -> sectionItems.sortedWith(
                        compareBy<Reminder> { ((it.hour + 2) % 24) * 60 + it.minute }.thenBy { it.title.lowercase() }
                    )
                    else -> sectionItems.sortedWith(
                        compareBy<Reminder> { it.hour * 60 + it.minute }.thenBy { it.title.lowercase() }
                    )
                }
                rows += ReminderRow.Header(section, sorted.size)
                sorted.forEach { reminder -> rows += ReminderRow.Item(reminder) }
            }
        }
        return rows
    }
}

class ReminderAdapter(
    private val listener: OnReminderListener
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    interface OnReminderListener {
        fun onToggle(reminder: Reminder)
        fun onEdit(reminder: Reminder)
        fun onDelete(reminder: Reminder)
        fun onSelectionChanged(count: Int)
    }

    private companion object {
        const val VIEW_TYPE_HEADER = 0
        const val VIEW_TYPE_ITEM = 1
    }

    private val rows = mutableListOf<ReminderRow>()
    private val selectedIds = mutableSetOf<Int>()

    fun getSelectedIds(): Set<Int> = selectedIds

    @SuppressLint("NotifyDataSetChanged")
    fun clearSelection() {
        selectedIds.clear()
        notifyDataSetChanged()
        listener.onSelectionChanged(0)
    }

    @SuppressLint("NotifyDataSetChanged")
    fun toggleSelection(id: Int) {
        if (selectedIds.contains(id)) {
            selectedIds.remove(id)
        } else {
            selectedIds.add(id)
        }
        notifyDataSetChanged()
        listener.onSelectionChanged(selectedIds.size)
    }

    @SuppressLint("NotifyDataSetChanged")
    fun setReminders(list: List<Reminder>) {
        rows.clear()
        rows.addAll(ReminderGrouping.buildRows(list))
        notifyDataSetChanged()
    }

    override fun getItemViewType(position: Int): Int = when (rows[position]) {
        is ReminderRow.Header -> VIEW_TYPE_HEADER
        is ReminderRow.Item -> VIEW_TYPE_ITEM
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return if (viewType == VIEW_TYPE_HEADER) {
            HeaderVH(inflater.inflate(R.layout.item_reminder_section_header, parent, false))
        } else {
            VH(inflater.inflate(R.layout.item_reminder, parent, false))
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        when (val row = rows[position]) {
            is ReminderRow.Header -> (holder as HeaderVH).bind(row)
            is ReminderRow.Item -> (holder as VH).bind(row.reminder)
        }
    }

    override fun getItemCount() = rows.size

    internal class HeaderVH(view: View) : RecyclerView.ViewHolder(view) {
        private val ivIcon: ImageView = view.findViewById(R.id.ivSectionIcon)
        private val tvTitle: TextView = view.findViewById(R.id.tvSectionTitle)
        private val tvWindow: TextView = view.findViewById(R.id.tvSectionWindow)
        private val tvCount: TextView = view.findViewById(R.id.tvSectionCount)

        internal fun bind(header: ReminderRow.Header) {
            val section = header.section
            ivIcon.setImageResource(section.iconRes)
            ivIcon.setBackgroundResource(section.badgeRes)
            ImageViewCompat.setImageTintList(
                ivIcon,
                ColorStateList.valueOf(ContextCompat.getColor(itemView.context, section.tintRes))
            )
            tvTitle.text = section.title
            tvWindow.text = section.windowLabel
            tvCount.text = header.count.toString()
        }
    }

    inner class VH(view: View) : RecyclerView.ViewHolder(view) {
        private val ivIcon: MealIconView = view.findViewById(R.id.tvEmoji)
        private val tvTitle: TextView = view.findViewById(R.id.tvTitle)
        private val tvSubtitle: TextView = view.findViewById(R.id.tvSubtitle)
        private val tvTime: TextView = view.findViewById(R.id.tvTime)
        private val switchEnabled: SwitchCompat = view.findViewById(R.id.switchEnabled)
        private val btnEdit: ImageButton = view.findViewById(R.id.btnEdit)
        private val btnDelete: ImageButton = view.findViewById(R.id.btnDelete)

        fun bind(r: Reminder) {
            val isSelected = selectedIds.contains(r.id)
            ivIcon.setImageResource(RoutineIconMapper.iconForReminder(r.type))
            ivIcon.setBackgroundResource(RoutineIconMapper.badgeForReminder(r.type))
            tvTitle.text = r.title

            val sub = r.type.label
            tvSubtitle.text = sub

            tvTime.text = if (r.isIntervalBased) {
                "Every ${r.intervalMinutes} min"
            } else {
                val days = buildDaysLabel(r.repeatDays)
                "${r.formatTime()}  $days"
            }

            val cardView = itemView as MaterialCardView
            val isNightMode = (itemView.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
            val dpDensity = itemView.resources.displayMetrics.density

            if (isSelected) {
                cardView.strokeColor = if (isNightMode) Color.parseColor("#9FA8DA") else Color.parseColor("#3F51B5")
                cardView.strokeWidth = (2 * dpDensity).toInt()
                cardView.setCardBackgroundColor(if (isNightMode) Color.parseColor("#1A237E") else Color.parseColor("#E8EAF6"))
            } else {
                cardView.strokeColor = ContextCompat.getColor(itemView.context, R.color.cardStroke)
                cardView.strokeWidth = (1 * dpDensity).toInt()
                cardView.setCardBackgroundColor(ContextCompat.getColor(itemView.context, R.color.cardBg))
            }

            itemView.alpha = if (r.isEnabled || isSelected) 1f else 0.45f

            switchEnabled.visibility = if (selectedIds.isNotEmpty()) View.GONE else View.VISIBLE
            switchEnabled.setOnCheckedChangeListener(null)
            switchEnabled.isChecked = r.isEnabled
            switchEnabled.setOnCheckedChangeListener { _, _ -> listener.onToggle(r) }

            btnEdit.visibility = View.GONE
            btnEdit.setOnClickListener(null)
            btnDelete.visibility = if (selectedIds.isNotEmpty()) View.GONE else View.VISIBLE
            btnDelete.setOnClickListener { listener.onDelete(r) }

            itemView.setOnLongClickListener {
                if (selectedIds.isEmpty()) {
                    toggleSelection(r.id)
                }
                true
            }

            itemView.setOnClickListener {
                if (selectedIds.isNotEmpty()) {
                    toggleSelection(r.id)
                } else {
                    listener.onEdit(r)
                }
            }
        }

        private fun buildDaysLabel(days: List<Int>): String {
            if (days.size == 7) return "Every day"
            val names = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
            val sorted = days.sorted()
            return when (sorted) {
                listOf(1, 2, 3, 4, 5) -> "Weekdays"
                listOf(6, 7) -> "Weekends"
                else -> sorted.joinToString(", ") { names.getOrElse(it - 1) { "" } }
            }
        }
    }
}
