package com.pantrymate.data.model

data class Shopping(
    val id: String = "",
    val kitchen_id: String = "",
    val items: List<ShoppingItem> = emptyList()
) {
    fun save(item: ShoppingItem, original: ShoppingItem?): Shopping {
        if (original == null) {
            check(items.none { it.id == item.id })
            return copy(items = items + item)
        }
        return edit(item.id) { current ->
            // A purchase on another device must survive edits to the form.
            check(current.copy(purchased = original.purchased, pantryIngredientId = original.pantryIngredientId) == original)
            item.copy(purchased = current.purchased, pantryIngredientId = current.pantryIngredientId)
        }
    }

    fun remove(id: String) = copy(items = items.filterNot { it.id == id })

    fun edit(id: String, change: (ShoppingItem) -> ShoppingItem): Shopping {
        val index = items.indexOfFirst { it.id == id }
        check(index >= 0)
        val updated = items.toMutableList()
        updated[index] = change(items[index])
        return copy(items = updated)
    }

    fun addMissing(missing: List<RecipeIngredient>): Shopping {
        val pending = items.filterNot { it.purchased }.map { it.name.lowercase() }.toMutableSet()
        val additions = missing.filter { pending.add(it.name.lowercase()) }.map {
            ShoppingItem(name = it.name, quantity = it.quantity, unit = it.unit)
        }
        return copy(items = items + additions)
    }
}
