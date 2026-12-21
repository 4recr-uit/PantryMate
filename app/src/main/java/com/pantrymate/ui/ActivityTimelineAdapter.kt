package com.pantrymate.ui

import android.content.Context
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.core.view.ViewCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.pantrymate.R
import com.pantrymate.data.repo.KitchenActivity
import com.pantrymate.databinding.ItemActivityTimelineBinding
import java.text.DateFormat
import java.util.Calendar
import java.util.Date

internal data class ActivityTimelineRow(
    val event: KitchenActivity,
    val day: String?,
    val meta: String,
    val lastInDay: Boolean
)

internal fun activityTimelineRows(context: Context, items: List<KitchenActivity>): List<ActivityTimelineRow> {
    fun dayKey(date: Date) = Calendar.getInstance().apply { time = date }.let {
        "${it.get(Calendar.YEAR)}:${it.get(Calendar.DAY_OF_YEAR)}"
    }
    val today = dayKey(Date())
    val yesterday = dayKey(Calendar.getInstance().apply { add(Calendar.DATE, -1) }.time)
    val dates = items.map { it.createdAt?.toDate() }
    val keys = dates.map { it?.let(::dayKey) }
    val dateFormat = DateFormat.getDateInstance(DateFormat.MEDIUM)
    val timeFormat = DateFormat.getTimeInstance(DateFormat.SHORT)
    return items.mapIndexed { index, event ->
        val date = dates[index]
        val day = if (index > 0 && keys[index - 1] == keys[index]) null else when (keys[index]) {
            today -> context.getString(R.string.activity_today)
            yesterday -> context.getString(R.string.activity_yesterday)
            else -> date?.let(dateFormat::format) ?: context.getString(R.string.activity_sending)
        }
        val time = date?.let(timeFormat::format) ?: context.getString(R.string.activity_sending)
        ActivityTimelineRow(event, day, "$time · ${event.actorName}",
            index == items.lastIndex || keys[index] != keys[index + 1])
    }
}

internal class ActivityTimelineAdapter : ListAdapter<ActivityTimelineRow, ActivityTimelineAdapter.Holder>(
    object : DiffUtil.ItemCallback<ActivityTimelineRow>() {
        override fun areItemsTheSame(oldItem: ActivityTimelineRow, newItem: ActivityTimelineRow) = oldItem.event.id == newItem.event.id
        override fun areContentsTheSame(oldItem: ActivityTimelineRow, newItem: ActivityTimelineRow) = oldItem == newItem
    }
) {
    class Holder(val binding: ItemActivityTimelineBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        Holder(ItemActivityTimelineBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val row = getItem(position)
        with(holder.binding) {
            day.isVisible = row.day != null
            ViewCompat.setAccessibilityHeading(day, true)
            day.text = row.day
            meta.text = row.meta
            title.text = row.event.title
            details.isVisible = row.event.details.isNotBlank()
            details.text = row.event.details
            line.isVisible = !row.lastInDay
        }
    }
}
