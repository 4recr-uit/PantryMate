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

data class ActivityState(val items: List<KitchenActivity> = emptyList(), val loading: Boolean = false,
    val error: Boolean = false, val canLoadMore: Boolean = false)

class ActivityViewModel : ViewModel() {
    private val repo = ActivityRepo()
    private var key: Pair<String, String>? = null
    private var limit = 50L
    private var job: Job? = null
    private val _state = MutableStateFlow(ActivityState())
    val state = _state.asStateFlow()
    fun bind(uid: String, kitchenId: String) {
        if (key == (uid to kitchenId)) return
        job?.cancel()
        key = uid to kitchenId
        limit = 50
        _state.value = ActivityState()
        reload()
    }
    fun more() { if (_state.value.loading || !_state.value.canLoadMore) return; limit += 50; reload() }
    fun reload() {
        job?.cancel()
        val current = key ?: return
        if (current.first.isBlank() || current.second.isBlank()) { _state.value = ActivityState(); return }
        _state.value = _state.value.copy(loading = true, error = false)
        job = viewModelScope.launch {
            try {
                repo.observe(current.second, limit).collect { entries ->
                    if (key == current) _state.value = ActivityState(entries, canLoadMore = entries.size.toLong() == limit)
                }
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { if (key == current) _state.value = ActivityState(error = true) }
        }
    }
}
