package com.pantrymate.data.model

sealed class IngredientWriteResult {
    data object Success : IngredientWriteResult()
    data class Conflict(val latest: Ingredient?) : IngredientWriteResult()
    data object Error : IngredientWriteResult()
}

class IngredientConflictException(val latest: Ingredient?) : Exception()

@com.google.firebase.firestore.IgnoreExtraProperties
data class Inventory(
    val id: String = "",
    val kitchen_id: String = "",
    val ingredients: List<Ingredient> = emptyList()
) {
    fun save(item: Ingredient, original: Ingredient? = null): Inventory {
        val current = ingredients.find { it.id == item.id }
        if (original == null) {
            if (current != null) throw IngredientConflictException(current)
            return copy(ingredients = ingredients + item.copy(revision = 0))
        }
        require(original.id == item.id)
        if (current != original) throw IngredientConflictException(current)
        checkNotNull(current)
        return copy(ingredients = ingredients.map {
            if (it.id == item.id) item.copy(revision = current.revision + 1) else it
        })
    }

    fun remove(original: Ingredient): Inventory {
        val current = ingredients.find { it.id == original.id }
        if (current != original) throw IngredientConflictException(current)
        return copy(ingredients = ingredients.filterNot { it.id == original.id })
    }

    fun consume(original: Ingredient, amount: Double): Inventory {
        val current = ingredients.find { it.id == original.id }
        if (current != original) throw IngredientConflictException(current)
        val remaining = original.remainingAfterUse(amount)
        return if (remaining == 0.0) remove(original)
            else save(original.copy(quantity = remaining), original)
    }
}
