package com.pantrymate.ui

import android.os.Bundle
import android.view.View
import android.widget.ArrayAdapter
import androidx.core.util.Pair
import androidx.core.view.isVisible
import androidx.fragment.app.viewModels
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.datepicker.MaterialDatePicker
import com.pantrymate.R
import com.pantrymate.databinding.BottomSheetActivityFilterBinding
import com.pantrymate.viewmodel.ActivityFilter
import com.pantrymate.viewmodel.ActivityType
import com.pantrymate.viewmodel.ActivityViewModel

class ActivityFilterBottomSheet :
    BindingSheet<BottomSheetActivityFilterBinding>(BottomSheetActivityFilterBinding::inflate) {
    // This sheet belongs to ActivityFragment, so it shares that screen's filters and paging state.
    private val history: ActivityViewModel by viewModels({ requireParentFragment() })
    private var draft = ActivityFilter()

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        draft = savedInstanceState?.let {
            ActivityFilter(
                type = ActivityType.valueOf(it.getString("type") ?: ActivityType.ALL.name),
                actorId = it.getString("actorId"), actorName = it.getString("actorName").orEmpty(),
                actorLabel = it.getString("actorLabel").orEmpty(),
                startDay = if (it.containsKey("startDay")) it.getLong("startDay") else null,
                endDay = if (it.containsKey("endDay")) it.getLong("endDay") else null
            )
        } ?: history.state.value.filter
        val types = ActivityType.entries
        b.type.setAdapter(ArrayAdapter(requireContext(), android.R.layout.simple_dropdown_item_1line,
            types.map { getString(activityTypeLabel(it)) }))
        b.type.setText(getString(activityTypeLabel(draft.type)), false)
        b.type.setOnItemClickListener { _, _, index, _ -> draft = draft.copy(type = types[index]) }

        val members = vm.members.associate { it.id to it.name }
        val selectedActor = draft.actorId?.let { mapOf(it to draft.actorLabel) }.orEmpty()
        val actors = (selectedActor + history.state.value.actors + members).toList().sortedBy { it.second.lowercase() }
        val labels = listOf(getString(R.string.all_owners)) + actors.mapIndexed { index, (id, name) ->
            name + (if (actors.count { it.second == name } > 1) " (${index + 1})" else "") +
                (if (id !in members) " · ${getString(R.string.former_member)}" else "")
        }
        b.actor.setAdapter(ArrayAdapter(requireContext(), android.R.layout.simple_dropdown_item_1line, labels))
        b.actor.setText(labels.getOrElse(actors.indexOfFirst { it.first == draft.actorId } + 1) { labels.first() }, false)
        b.actor.setOnItemClickListener { _, _, index, _ ->
            val actor = actors.getOrNull(index - 1)
            draft = draft.copy(actorId = actor?.first, actorLabel = actor?.second.orEmpty(), actorName = "")
            b.name.text?.clear()
        }
        b.name.setText(draft.actorName)
        b.startDate.setOnClickListener { showDates() }
        b.endDate.setOnClickListener { showDates() }
        b.clearDates.setOnClickListener {
            draft = draft.copy(startDay = null, endDay = null)
            displayDates()
        }
        b.cancel.setOnClickListener { dismiss() }
        b.clear.setOnClickListener { if (sameKitchen()) history.clearFilters(); dismiss() }
        b.apply.setOnClickListener {
            if (sameKitchen()) {
                val name = b.name.text.toString().trim()
                history.filter(if (name.isNotBlank()) draft.copy(actorId = null, actorName = name, actorLabel = name)
                    else draft.copy(actorName = ""))
            }
            dismiss()
        }
        displayDates()
        @Suppress("UNCHECKED_CAST")
        val picker = childFragmentManager.findFragmentByTag("activityDates") as? MaterialDatePicker<Pair<Long, Long>>
        picker?.let(::listenForDates)
    }

    private fun sameKitchen() = requireArguments().getString("kitchenId") == vm.state.value.selected

    private fun showDates() {
        if (childFragmentManager.findFragmentByTag("activityDates") != null) return
        val builder = MaterialDatePicker.Builder.dateRangePicker().setTitleText(R.string.activity_filter_dates)
            .setNegativeButtonText(R.string.cancel).setPositiveButtonText(R.string.confirm)
        if (draft.startDay != null && draft.endDay != null) builder.setSelection(Pair(draft.startDay, draft.endDay))
        builder.build().also {
            listenForDates(it)
            it.show(childFragmentManager, "activityDates")
        }
    }

    private fun listenForDates(picker: MaterialDatePicker<Pair<Long, Long>>) {
        picker.clearOnPositiveButtonClickListeners()
        picker.addOnPositiveButtonClickListener { range ->
            if (view != null) {
                draft = draft.copy(startDay = range.first, endDay = range.second)
                displayDates()
            }
        }
    }

    private fun displayDates() {
        b.startDate.text = draft.startDay?.let(::activityFilterDate) ?: getString(R.string.activity_choose_date)
        b.endDate.text = draft.endDay?.let(::activityFilterDate) ?: getString(R.string.activity_choose_date)
        b.clearDates.isVisible = draft.startDay != null || draft.endDay != null
    }

    override fun onStart() {
        super.onStart()
        (dialog as? BottomSheetDialog)?.behavior?.state = BottomSheetBehavior.STATE_EXPANDED
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString("type", draft.type.name)
        outState.putString("actorId", draft.actorId)
        outState.putString("actorLabel", draft.actorLabel)
        outState.putString("actorName", if (view != null) b.name.text.toString() else draft.actorName)
        draft.startDay?.let { outState.putLong("startDay", it) }
        draft.endDay?.let { outState.putLong("endDay", it) }
        super.onSaveInstanceState(outState)
    }
}
