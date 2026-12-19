package com.pantrymate.ui

import android.os.Bundle
import androidx.fragment.app.viewModels
import androidx.core.view.isVisible
import com.pantrymate.R
import com.pantrymate.data.repo.PantryState
import com.pantrymate.viewmodel.ActivityViewModel
import com.pantrymate.viewmodel.ActivityState
import java.text.DateFormat
import com.pantrymate.viewmodel.ActivityFilter
import com.pantrymate.viewmodel.ActivityType
import com.google.android.material.chip.Chip
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.datepicker.MaterialDatePicker
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import java.util.Date
import java.util.TimeZone

class ActivityFragment : ScreenFragment(R.layout.fragment_activity) {
    private val history: ActivityViewModel by viewModels()
    private var filterDialog: androidx.appcompat.app.AlertDialog? = null
    private fun typeLabel(type: ActivityType) = when(type) {
        ActivityType.ALL -> R.string.all
        ActivityType.INVENTORY -> R.string.activity_type_inventory
        ActivityType.SHOPPING -> R.string.shopping
        ActivityType.MEMBERS -> R.string.activity_type_members
        ActivityType.OTHER -> R.string.activity_type_other
    }
    private fun showTypes() {
        val types = ActivityType.entries
        filterDialog = MaterialAlertDialogBuilder(requireContext()).setTitle(R.string.activity_filter_type)
            .setSingleChoiceItems(types.map { getString(typeLabel(it)) }.toTypedArray(),
                types.indexOf(history.state.value.filter.type)) { dialog, index ->
                history.filter(history.state.value.filter.copy(type = types[index]))
                dialog.dismiss()
            }.setNegativeButton(R.string.cancel, null).show()
    }
    private fun searchActor() {
        val layout = TextInputLayout(requireContext()).apply {
            val padding = resources.getDimensionPixelSize(R.dimen.space_24)
            setPadding(padding, 0, padding, 0)
            hint = getString(R.string.activity_actor_name)
        }
        val input = TextInputEditText(layout.context).apply {
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_CAP_WORDS
            setSingleLine(true)
            setText(history.state.value.filter.actorName)
        }
        layout.addView(input)
        filterDialog = MaterialAlertDialogBuilder(requireContext()).setTitle(R.string.activity_actor_search)
            .setView(layout).setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.confirm) { _, _ ->
                val name = input.text.toString().trim()
                history.filter(history.state.value.filter.copy(actorId = null, actorName = name, actorLabel = name))
            }.show()
    }
    private fun showActors() {
        val members = vm.members.associate { it.id to it.name }
        val actors = (history.state.value.actors + members).toList().sortedBy { it.second.lowercase() }
        val labels = listOf(getString(R.string.all_owners)) + actors.mapIndexed { index, (id, name) ->
            val duplicate = actors.count { it.second == name } > 1
            name + (if (duplicate) " (${index + 1})" else "") +
                (if (id !in members) " · " + getString(R.string.former_member) else "")
        } + getString(R.string.activity_actor_search)
        filterDialog = MaterialAlertDialogBuilder(requireContext()).setTitle(R.string.activity_filter_actor)
            .setItems(labels.toTypedArray()) { _, index ->
                when(index) {
                    0 -> history.filter(history.state.value.filter.copy(actorId = null, actorName = "", actorLabel = ""))
                    labels.lastIndex -> searchActor()
                    else -> {
                        val actor = actors[index - 1]
                        history.filter(history.state.value.filter.copy(actorId = actor.first, actorName = "", actorLabel = actor.second))
                    }
                }
            }.setNegativeButton(R.string.cancel, null).show()
    }
    private fun showDates() {
        if (parentFragmentManager.findFragmentByTag("activityDates") != null) return
        val selected = history.state.value.filter
        val builder = MaterialDatePicker.Builder.dateRangePicker().setTitleText(R.string.activity_filter_dates)
            .setNegativeButtonText(R.string.cancel).setPositiveButtonText(R.string.confirm)
        if (selected.startDay != null && selected.endDay != null)
            builder.setSelection(androidx.core.util.Pair(selected.startDay, selected.endDay))
        val picker = builder.build()
        picker.addOnPositiveButtonClickListener { range ->
            if (view != null) history.filter(history.state.value.filter.copy(startDay = range.first, endDay = range.second))
        }
        picker.show(parentFragmentManager, "activityDates")
    }
    private fun displayFilters(filter: ActivityFilter) {
        b.filters.isVisible = true
        b.filters.isSingleSelection = false
        b.filters.isSelectionRequired = false
        b.filters.removeAllViews()
        fun chip(label: String, click: () -> Unit) {
            b.filters.addView(Chip(requireContext()).apply {
                text = label
                isCheckable = false
                setOnClickListener { click() }
            })
        }
        chip(getString(R.string.activity_type_selection, getString(typeLabel(filter.type))), ::showTypes)
        chip(getString(R.string.activity_actor_selection,
            if (filter.actorId == null && filter.actorName.isBlank()) getString(R.string.all_owners)
            else vm.members.find { it.id == filter.actorId }?.name ?: filter.actorLabel), ::showActors)
        val dateLabel = if (filter.startDay == null || filter.endDay == null) getString(R.string.activity_any_date) else {
            val formatter = DateFormat.getDateInstance(DateFormat.SHORT).apply { timeZone = TimeZone.getTimeZone("UTC") }
            formatter.format(Date(filter.startDay)) + " – " + formatter.format(Date(filter.endDay))
        }
        chip(dateLabel, ::showDates)
        if (filter.startDay != null || filter.endDay != null) chip(getString(R.string.activity_clear_dates)) {
            history.filter(history.state.value.filter.copy(startDay = null, endDay = null))
        }
        if (filter.active) chip(getString(R.string.clear_filters)) { history.clearFilters() }
    }
    override fun onDestroyView() {
        filterDialog?.dismiss()
        filterDialog = null
        super.onDestroyView()
    }
    override fun configure() {
        back()
        title(R.string.kitchen_activity, R.string.activity_help)
        b.retry.setOnClickListener { history.reload() }
        action(R.string.activity_more) { history.more() }
        observe { history.state.collect { display(it) } }
    }
    override fun render(state: PantryState) {
        history.bind(if (state.selected.isBlank()) "" else vm.currentMemberId, state.selected)
        b.subtitle.text = state.kitchen.name + "\n" + getString(R.string.activity_help)
        display(history.state.value)
    }
    private fun display(state: ActivityState) {
        displayFilters(state.filter)
        b.loading.isVisible = state.loading
        b.retry.isVisible = state.error
        b.primary.isVisible = state.canLoadMore
        b.primary.isEnabled = !state.loading
        b.status.isVisible = state.error || state.items.isEmpty()
        b.status.setText(when {
            state.error -> R.string.activity_error
            state.loading -> R.string.activity_searching
            state.filter.active -> R.string.activity_no_matches
            else -> R.string.activity_empty
        })
        rows.submitList(state.items.map {
            val time = it.createdAt?.toDate()?.let { date -> DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(date) }
                ?: getString(R.string.activity_sending)
            UiRow(it.id, it.title, "${it.actorName}\n$time", it.details,
                RowKind.ACTIVITY, R.drawable.ic_account)
        })
    }
}
