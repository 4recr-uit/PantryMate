package com.pantrymate.data.model

data class KitchenData(
    val ingredients: List<Ingredient>,
    val shopping: List<ShoppingItem>
) {
    fun removeMemberItems(uid: String, deleteIngredients: Boolean): KitchenData = copy(
        ingredients = ingredients.mapNotNull {
            when {
                it.assigned != uid -> it
                deleteIngredients -> null
                else -> it.copy(assigned = null, revision = it.revision + 1)
            }
        },
        shopping = shopping.map { if (it.assigned == uid) it.copy(assigned = null) else it }
    )

    fun addPurchase(original: ShoppingItem, ingredient: Ingredient): KitchenData {
        val current = shopping.find { it.id == original.id }
        if (current == null) {
            // A concurrent transfer may already have completed.
            check(ingredients.any { it.id == ingredient.id })
            return this
        }
        fun purchased(pantryId: String) = shopping.map {
            if (it.id == current.id) it.copy(purchased = true, pantryIngredientId = pantryId) else it
        }
        // Repeated saves only restore the checkmark; the stock must not be added twice.
        if (current.pantryIngredientId != null) return copy(shopping = purchased(current.pantryIngredientId))
        check(current.name == original.name && current.quantity == original.quantity && current.unit == original.unit) {
            "This shopping item changed. Reopen the form."
        }
        require(ingredient.name.isNotBlank() && ingredient.quantity.isFinite() && ingredient.quantity > 0)
        require(ingredient.unit.isNotBlank() && ingredient.location.isNotBlank() && ingredient.expiry > 0)
        check(ingredients.none { it.id == ingredient.id })
        return copy(ingredients = ingredients + ingredient, shopping = purchased(ingredient.id))
    }
}
