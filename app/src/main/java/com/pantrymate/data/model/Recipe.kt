package com.pantrymate.data.model

enum class RecipeFailure { NETWORK, SETUP, QUOTA, RESPONSE, TIMEOUT, AUTH, INVENTORY, GENERAL }

data class Recipe(
    val id: String,
    val name: String,
    val description: String,
    val minutes: Int,
    val servings: Int,
    val ingredients: List<RecipeIngredient>,
    val steps: List<String>
)

data class RecipeSuggestion(
    val recipe: Recipe,
    val missing: List<RecipeIngredient>,
    val coverage: Double,
    val expiringCount: Int
) {
    val readyToCook get() = missing.isEmpty()
    val matchPercent get() = kotlin.math.round(coverage * 100).toInt()
        .coerceIn(0, if (readyToCook) 100 else 99)
}

fun Recipe.assess(stock: List<Ingredient>): RecipeSuggestion {
    val usable = stock.filter { it.quantity.isFinite() && it.quantity > 0 && it.expiry > 0 && it.days >= 0 }
    var coverage = 0.0
    var expiringCount = 0
    val missing = ingredients.mapNotNull { required ->
        val matching = usable.filter {
            it.name.trim().equals(required.stockName.trim(), true) && quantityIn(1.0, it.unit, required.unit) > 0
        }
        val available = matching.sumOf { quantityIn(it.quantity, it.unit, required.unit) }
        val shortage = required.quantity - available
        coverage += if (shortage <= 1e-9) 1.0 else (available / required.quantity).coerceIn(0.0, 1.0)
        if (matching.any { it.days <= 3 }) expiringCount++
        if (shortage > 1e-9) required.copy(quantity = shortage) else null
    }
    return RecipeSuggestion(this, missing, if (ingredients.isEmpty()) 0.0 else coverage / ingredients.size, expiringCount)
}

fun List<Recipe>.suggest(stock: List<Ingredient>): List<RecipeSuggestion> =
    map { it.assess(stock) }.filter { it.coverage > 0 }.sortedWith(
        compareByDescending<RecipeSuggestion> { it.readyToCook }
            .thenByDescending { it.coverage }
            .thenByDescending { it.expiringCount }
            .thenBy { it.missing.size }
            .thenBy { it.recipe.minutes }
            .thenBy { it.recipe.name }
    )
