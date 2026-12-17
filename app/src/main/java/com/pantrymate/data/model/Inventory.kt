package com.pantrymate.data.model

data class Inventory(
    val id: String = "",
    val kitchen_id: String = "",
    val ingredients: List<Ingredient> = emptyList()
) {
    fun save(item: Ingredient): Inventory {
        val index = ingredients.indexOfFirst { it.id == item.id }
        val updated = ingredients.toMutableList()
        if (index < 0) updated.add(item) else updated[index] = item
        return copy(ingredients = updated)
    }

    fun remove(id: String) = copy(ingredients = ingredients.filterNot { it.id == id })
}
