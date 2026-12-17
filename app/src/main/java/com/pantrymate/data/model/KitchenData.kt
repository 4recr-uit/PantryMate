package com.pantrymate.data.model

data class KitchenData(
    val ingredients: List<Ingredient>,
    val shopping: List<ShoppingItem>
) {
    fun addPurchase(original: ShoppingItem, ingredient: Ingredient): KitchenData {
        val current = shopping.find { it.id == original.id }
        if (current == null) {
            // A concurrent transfer may already have completed.
            check(ingredients.any { it.id == ingredient.id })
            return this
        }
        val remaining = shopping.filterNot { it.id == current.id }
        // Clean up items transferred by the previous version without adding stock again.
        if (current.pantryIngredientId != null) return copy(shopping = remaining)
        check(current.name == original.name && current.quantity == original.quantity && current.unit == original.unit) {
            "This shopping item changed. Reopen the form."
        }
        require(ingredient.name.isNotBlank() && ingredient.quantity.isFinite() && ingredient.quantity > 0)
        require(ingredient.unit.isNotBlank() && ingredient.location.isNotBlank() && ingredient.expiry > 0)
        check(ingredients.none { it.id == ingredient.id })
        return copy(ingredients = ingredients + ingredient, shopping = remaining)
    }
}
