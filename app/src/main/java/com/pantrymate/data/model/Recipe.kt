package com.pantrymate.data.model

enum class RecipeFailure { NETWORK, SETUP, QUOTA, RESPONSE, TIMEOUT, AUTH, INVENTORY, GENERAL }

data class Recipe(
    val id: String,
    val name: String,
    val description: String,
    val minutes: Int,
    val servings: Int,
    val ingredients: List<RecipeIngredient>,
    val steps: List<String>,
    val snapshot: String? = null,
    val requiresConfirmation: Boolean = false,
    val aiReason: String? = null,
    @Transient val wasteReductionTip: String? = null
) {
    // Saved API recipes also store attribution on separate lines in the description.
    val cardDescription: String
        get() = if (snapshot == null) description else description.lineSequence()
            .filterNot { line ->
                val text = line.trim()
                text.startsWith("https://") || text.startsWith("http://") || text.startsWith("CC-BY")
            }.joinToString("\n").trim()
}

data class RecipeSuggestion(
    val recipe: Recipe,
    val missing: List<RecipeIngredient>,
    val coverage: Double,
    val expiringCount: Int,
    val needsReview: Boolean = false,
    val stale: Boolean = false
) {
    val readyToCook get() = !needsReview && missing.isEmpty()
    val toReview get() = if (stale) emptyList() else recipe.ingredients.filter { it.review }

    fun availableForRecipe(): List<RecipeIngredient> {
        if (stale) return emptyList()
        return recipe.ingredients.filterNot { it.review }.mapNotNull { item ->
            val shortage = item.apiMissing ?: missing.find {
                it.stockName == item.stockName && it.unit == item.unit
            }?.quantity ?: 0.0
            val used = item.quantity - shortage
            if (used > 1e-9 || (item.quantity <= 0 && shortage == 0.0)) item.copy(quantity = used) else null
        }
    }
    val matchPercent get() = kotlin.math.round(coverage * 100).toInt()
        .coerceIn(0, if (readyToCook) 100 else 99)
}

fun List<Ingredient>.recipeSnapshot(): String {
    val entries = filter { it.quantity > 0 && it.days >= 0 }.map {
        "${it.name.length}:${it.name}:${it.unit.length}:${it.unit}:${it.quantity}:${it.days}"
    }.sorted()
    return java.math.BigInteger(1, java.security.MessageDigest.getInstance("SHA-256")
        .digest(entries.joinToString("\n").toByteArray())).toString(16)
}

fun Recipe.assess(stock: List<Ingredient>): RecipeSuggestion {
    val usable = stock.filter { it.quantity.isFinite() && it.quantity > 0 && it.expiry > 0 && it.days >= 0 }
    if (snapshot != null) {
        if (snapshot != usable.recipeSnapshot()) return RecipeSuggestion(this, emptyList(), 0.0, 0, true, stale = true)
        // Resolve legacy responses at read time; saved recipes need no migration.
        val resolved = ingredients.map { item ->
            val matching = usable.filter {
                it.name.trim().equals(item.stockName.trim(), true) ||
                    it.name.trim().equals(item.name.trim(), true)
            }
            val unknown = !item.quantity.isFinite() || item.quantity <= 0 ||
                item.unit.isBlank() || item.unit.trim().lowercase() in setOf("unknown", "pinch", "pinches")
            if (unknown && matching.isNotEmpty()) {
                item.copy(quantity = 0.0, review = false, apiMissing = 0.0)
            } else if ((item.review || item.isTableSalt()) && !unknown && matching.isNotEmpty()) {
                val converted = matching.map { recipeQuantityIn(it.quantity, it.unit, item) }
                if (converted.any { it > 0 }) item.copy(review = false,
                    apiMissing = (item.quantity - converted.sum()).coerceAtLeast(0.0)) else item
            } else item
        }
        val known = resolved.filter { !it.review && it.apiMissing != null }
        val missing = known.filter { it.apiMissing!! > 0 }.map { it.copy(quantity = it.apiMissing!!) }
        val match = known.sumOf { if (it.quantity <= 0) 1.0 else 1 - it.apiMissing!! / it.quantity } / ingredients.size.coerceAtLeast(1)
        return RecipeSuggestion(copy(ingredients = resolved), missing, match, 0, known.size != ingredients.size)
    }
    var coverage = 0.0
    var expiringCount = 0
    val missing = ingredients.mapNotNull { required ->
        val matching = usable.filter {
            it.name.trim().equals(required.stockName.trim(), true) && recipeQuantityIn(1.0, it.unit, required) > 0
        }
        val available = matching.sumOf { recipeQuantityIn(it.quantity, it.unit, required) }
        val shortage = required.quantity - available
        coverage += if (shortage <= 1e-9) 1.0 else (available / required.quantity).coerceIn(0.0, 1.0)
        if (matching.any { it.days <= 3 }) expiringCount++
        if (shortage > 1e-9) required.copy(quantity = shortage) else null
    }
    return RecipeSuggestion(this, missing, if (ingredients.isEmpty()) 0.0 else coverage / ingredients.size, expiringCount)
}

fun List<Recipe>.suggest(stock: List<Ingredient>): List<RecipeSuggestion> =
    map { it.assess(stock) }.filter {
        // A server match can have no measurable coverage when units are incompatible.
        it.coverage > 0 || (it.needsReview && !it.stale)
    }.sortedWith(
        compareByDescending<RecipeSuggestion> { it.readyToCook }
            .thenByDescending { it.coverage }
            .thenByDescending { it.expiringCount }
            .thenBy { it.missing.size }
            .thenBy { it.recipe.minutes }
            .thenBy { it.recipe.name }
    )
