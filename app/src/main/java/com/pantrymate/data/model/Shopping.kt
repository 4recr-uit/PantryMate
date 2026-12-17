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
        val updated = items.toMutableList()
        missing.forEach { required ->
            val matching = updated.indices.filter { index ->
                val item = updated[index]
                !item.purchased && item.name.trim().equals(required.stockName.trim(), true) &&
                    quantityIn(1.0, item.unit, required.unit) > 0
            }
            val pending = matching.sumOf { index ->
                val item = updated[index]
                quantityIn(item.quantity, item.unit, required.unit)
            }
            val extra = required.quantity - pending
            if (extra > 1e-9) {
                val index = matching.firstOrNull()
                if (index == null) {
                    updated += ShoppingItem(name = required.stockName, quantity = extra, unit = required.unit)
                } else {
                    val item = updated[index]
                    updated[index] = item.copy(
                        quantity = item.quantity + quantityIn(extra, required.unit, item.unit)
                    )
                }
            }
        }
        return copy(items = updated)
    }
}
