package com.pantrymate.ui

import android.os.Bundle
import androidx.fragment.app.viewModels
import androidx.core.view.isVisible
import com.pantrymate.R
import com.pantrymate.data.repo.PantryState
import com.pantrymate.viewmodel.ActivityViewModel
import com.pantrymate.viewmodel.ActivityState
import java.text.DateFormat

class ActivityFragment : ScreenFragment(R.layout.fragment_activity) {
    private val history: ActivityViewModel by viewModels()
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
        b.loading.isVisible = state.loading
        b.retry.isVisible = state.error
        b.primary.isVisible = state.canLoadMore
        b.primary.isEnabled = !state.loading
        b.status.isVisible = state.error || !state.loading && state.items.isEmpty()
        b.status.setText(if (state.error) R.string.activity_error else R.string.activity_empty)
        rows.submitList(state.items.map {
            val time = it.createdAt?.toDate()?.let { date -> DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(date) }
                ?: getString(R.string.activity_sending)
            UiRow(it.id, it.title, "${it.actorName}\n$time", it.details,
                RowKind.ACTIVITY, R.drawable.ic_account)
        })
    }
}
