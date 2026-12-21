package com.pantrymate.ui

import android.os.Bundle
import android.view.View
import androidx.core.view.isVisible
import androidx.fragment.app.viewModels
import androidx.recyclerview.widget.LinearLayoutManager
import com.pantrymate.R
import com.pantrymate.databinding.FragmentActivityBinding
import com.pantrymate.viewmodel.ActivityFilter
import com.pantrymate.viewmodel.ActivityState
import com.pantrymate.viewmodel.ActivityType
import com.pantrymate.viewmodel.ActivityViewModel
import java.text.DateFormat
import java.util.Date
import java.util.TimeZone

internal fun activityTypeLabel(type: ActivityType) = when (type) {
    ActivityType.ALL -> R.string.all
    ActivityType.INVENTORY -> R.string.activity_type_inventory
    ActivityType.SHOPPING -> R.string.shopping
    ActivityType.MEMBERS -> R.string.activity_type_members
    ActivityType.OTHER -> R.string.activity_type_other
}

internal fun activityFilterDate(day: Long): String =
    DateFormat.getDateInstance(DateFormat.SHORT).apply { timeZone = TimeZone.getTimeZone("UTC") }.format(Date(day))

class ActivityFragment : BindingFragment<FragmentActivityBinding>(FragmentActivityBinding::inflate) {
    private val history: ActivityViewModel by viewModels()
    private val rows = ActivityTimelineAdapter()

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        binding.list.layoutManager = LinearLayoutManager(requireContext())
        binding.list.adapter = rows
        binding.filter.setOnClickListener {
            if (childFragmentManager.findFragmentByTag("activityFilter") == null) {
                ActivityFilterBottomSheet().apply {
                    arguments = Bundle().apply { putString("kitchenId", vm.state.value.selected) }
                }.show(childFragmentManager, "activityFilter")
            }
        }
        binding.clear.setOnClickListener { history.clearFilters() }
        binding.retry.setOnClickListener { history.reload() }
        binding.more.setOnClickListener { history.more() }
        observe {
            vm.state.collect { state ->
                history.bind(if (state.selected.isBlank()) "" else vm.currentMemberId, state.selected)
                binding.kitchen.text = state.kitchen.name
                display(history.state.value)
            }
        }
        observe { history.state.collect(::display) }
    }

    private fun filterSummary(filter: ActivityFilter): String = listOfNotNull(
        getString(activityTypeLabel(filter.type)).takeIf { filter.type != ActivityType.ALL },
        when {
            filter.actorName.isNotBlank() -> filter.actorName
            filter.actorId != null -> vm.members.find { it.id == filter.actorId }?.name ?: filter.actorLabel
            else -> null
        },
        filter.startDay?.let(::activityFilterDate)?.let { from ->
            filter.endDay?.let { "$from – ${activityFilterDate(it)}" } ?: from
        }
    ).joinToString(" · ")

    private fun display(state: ActivityState) {
        binding.clear.isVisible = state.filter.active
        binding.filterSummary.isVisible = state.filter.active
        binding.filterSummary.text = filterSummary(state.filter)
        binding.loading.isVisible = state.loading
        binding.retry.isVisible = state.error
        binding.more.isVisible = state.canLoadMore
        binding.more.isEnabled = !state.loading
        binding.status.isVisible = state.error || state.items.isEmpty()
        binding.status.setText(when {
            state.error -> R.string.activity_error
            state.loading -> R.string.activity_searching
            state.filter.active -> R.string.activity_no_matches
            else -> R.string.activity_empty
        })
        rows.submitList(activityTimelineRows(requireContext(), state.items))
    }

    override fun onDestroyView() {
        binding.list.adapter = null
        super.onDestroyView()
    }
}
