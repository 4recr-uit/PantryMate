package com.pantrymate.data.repo

import com.pantrymate.data.model.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

data class PantryState(
    val kitchens: List<Kitchen> = emptyList(),
    val selected: String = "",
    val data: Map<String, KitchenData> = emptyMap(),
    val displayName: String = "",
    val email: String = "",
    val avatarId: Int = 0
) {
    val kitchen get() = kitchens.firstOrNull { it.id == selected } ?: Kitchen()
    val current get() = data[selected] ?: KitchenData(emptyList(), emptyList())
}

/** In-memory view of the current Firebase session. */
class SessionStore {
    private val _state = MutableStateFlow(PantryState())
    val state = _state.asStateFlow()
    fun reset() { _state.value = PantryState() }
    fun profile(name: String, email: String, avatarId: Int = 0) {
        _state.value = state.value.copy(displayName = name.trim().ifBlank { email.substringBefore("@") }, email = email, avatarId = avatarId)
    }
    fun replaceKitchens(kitchens: List<Kitchen>, preferred: String = state.value.selected) {
        val old = state.value
        _state.value = old.copy(kitchens = kitchens,
            selected = kitchens.find { it.id == preferred }?.id ?: kitchens.firstOrNull()?.id.orEmpty(),
            data = kitchens.associate { it.id to (old.data[it.id] ?: KitchenData(emptyList(), emptyList())) })
    }
    fun select(id: String) {
        if (id in state.value.data) _state.value = state.value.copy(selected = id)
    }
    private fun update(change: (KitchenData) -> KitchenData) {
        val s = state.value
        if (s.selected.isNotBlank()) _state.value = s.copy(data = s.data + (s.selected to change(s.current)))
    }
    fun replaceIngredients(items: List<Ingredient>) = update { it.copy(ingredients = items) }
    fun replaceShopping(items: List<ShoppingItem>) = update { it.copy(shopping = items) }
}
