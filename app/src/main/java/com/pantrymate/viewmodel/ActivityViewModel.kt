package com.pantrymate.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pantrymate.data.repo.ActivityRepo
import com.pantrymate.data.repo.KitchenActivity
import kotlinx.coroutines.Job
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.TimeZone
import java.text.Normalizer

enum class ActivityType { ALL, INVENTORY, SHOPPING, MEMBERS, OTHER }

data class ActivityFilter(val type: ActivityType = ActivityType.ALL, val actorId: String? = null,
    val actorName: String = "", val actorLabel: String = "", val startDay: Long? = null, val endDay: Long? = null) {
    val active get() = this != ActivityFilter()
    fun matches(item: KitchenActivity): Boolean {
        val inventory = item.title in setOf("Added ingredient", "Updated ingredient", "Saved ingredient", "Deleted ingredient", "Moved purchase to pantry") || item.title.startsWith("Used ingredient (")
        val shopping = item.title in setOf("Added shopping item", "Updated shopping item", "Deleted shopping item", "Moved purchase to pantry", "Added missing recipe ingredients")
        val members = item.title in setOf("Created kitchen", "Joined kitchen", "Left kitchen", "Removed kitchen member", "Transferred kitchen ownership", "Changed account name")
        val category = when(type) {
            ActivityType.ALL -> true
            ActivityType.INVENTORY -> inventory
            ActivityType.SHOPPING -> shopping
            ActivityType.MEMBERS -> members
            ActivityType.OTHER -> !inventory && !shopping && !members
        }
        fun normalize(value: String) = Normalizer.normalize(value, Normalizer.Form.NFD)
            .replace(Regex("\\p{M}+"), "").replace('đ', 'd').replace('Đ', 'D').lowercase(java.util.Locale.ROOT)
        return category && (actorId == null || item.actorId == actorId) &&
            (actorName.isBlank() || normalize(item.actorName).contains(normalize(actorName.trim())))
    }
}

data class ActivityState(val items: List<KitchenActivity> = emptyList(), val loading: Boolean = false,
    val error: Boolean = false, val canLoadMore: Boolean = false,
    val filter: ActivityFilter = ActivityFilter(), val actors: Map<String, String> = emptyMap())

class ActivityViewModel : ViewModel() {
    private val repo = ActivityRepo()
    private var key: Pair<String, String>? = null
    private var wanted = 50
    private var scanLimit = 50L
    private var serial = 0
    private var job: Job? = null
    private val _state = MutableStateFlow(ActivityState())
    val state = _state.asStateFlow()
    fun bind(uid: String, kitchenId: String) {
        if (key == (uid to kitchenId)) return
        job?.cancel()
        key = uid to kitchenId
        wanted = 50
        scanLimit = 50
        _state.value = ActivityState()
        reload()
    }
    fun filter(value: ActivityFilter) {
        if (value == _state.value.filter) return
        wanted = 50
        scanLimit = 50
        _state.value = ActivityState(filter = value, actors = _state.value.actors)
        reload()
    }
    fun clearFilters() = filter(ActivityFilter())
    fun more() {
        if (_state.value.loading || !_state.value.canLoadMore) return
        wanted += 50
        scanLimit += 50
        reload()
    }
    // MaterialDatePicker uses UTC midnight; the range applies to whole local calendar days.
    private fun boundary(day: Long, nextDay: Boolean): Long {
        val utc = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = day }
        return Calendar.getInstance().apply {
            clear()
            set(utc.get(Calendar.YEAR), utc.get(Calendar.MONTH), utc.get(Calendar.DAY_OF_MONTH))
            if (nextDay) add(Calendar.DATE, 1)
        }.timeInMillis
    }
    fun reload() {
        job?.cancel()
        val request = ++serial
        val current = key ?: return
        val selected = _state.value.filter
        if (current.first.isBlank() || current.second.isBlank()) { _state.value = ActivityState(); return }
        _state.value = _state.value.copy(loading = true, error = false)
        val requestedLimit = scanLimit
        job = viewModelScope.launch {
            try {
                repo.observe(current.second, requestedLimit,
                    selected.startDay?.let { boundary(it, false) }, selected.endDay?.let { boundary(it, true) }).collect { entries ->
                    if (key != current || request != serial) return@collect
                    val matches = entries.filter(selected::matches)
                    val actors = _state.value.actors + entries.asReversed().associate { it.actorId to it.actorName }
                    val hasOlder = entries.size.toLong() == requestedLimit
                    _state.value = ActivityState(matches.take(wanted), canLoadMore = hasOlder || matches.size > wanted,
                        filter = selected, actors = actors)
                    // Search older batches too: a filter must not silently cover only the newest 50 events.
                    if (matches.size < wanted && hasOlder) {
                        scanLimit += 100
                        reload()
                    }
                }
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { if (key == current && request == serial) _state.value = _state.value.copy(loading = false, error = true) }
        }
    }
}
