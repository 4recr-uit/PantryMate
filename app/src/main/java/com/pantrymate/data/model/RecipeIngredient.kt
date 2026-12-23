package com.pantrymate.data.model

data class RecipeIngredient(
    val name: String,
    val quantity: Double,
    val unit: String,
    val pantryName: String? = null,
    val apiMissing: Double? = null,
    val review: Boolean = false
) {
    val stockName get() = pantryName ?: name
}

// Only convert compatible units; pieces and packs need an explicit quantity.
fun quantityIn(quantity: Double, from: String, to: String): Double {
    val source = from.trim().lowercase()
    val target = to.trim().lowercase()
    return when {
        source == target -> quantity
        source == "kg" && target == "g" || source == "l" && target == "ml" -> quantity * 1000
        source == "g" && target == "kg" || source == "ml" && target == "l" -> quantity / 1000
        else -> 0.0
    }
}

internal fun RecipeIngredient.isTableSalt(): Boolean {
    val names = setOf("salt", "table salt", "muối", "muối ăn")
    return stockName.trim().lowercase() in names || name.trim().lowercase() in names
}

private fun recipeVolumeMl(unit: String): Double? = when (unit.trim().lowercase()) {
    "ml" -> 1.0
    "l" -> 1000.0
    "tsp", "teaspoon", "teaspoons" -> 5.0
    "tbsp", "tablespoon", "tablespoons" -> 15.0
    else -> null
}

// Table salt approximation: 18 g per 15 ml tablespoon.
// https://www.kingarthurbaking.com/learn/ingredient-weight-chart
internal fun recipeQuantityIn(quantity: Double, from: String, item: RecipeIngredient): Double {
    val direct = quantityIn(quantity, from, item.unit)
    if (direct > 0) return direct
    val sourceVolume = recipeVolumeMl(from)
    val targetVolume = recipeVolumeMl(item.unit)
    if (sourceVolume != null && targetVolume != null) return quantity * sourceVolume / targetVolume
    if (!item.isTableSalt()) return 0.0
    val source = from.trim().lowercase()
    val target = item.unit.trim().lowercase()
    val grams = when (source) {
        "g" -> quantity
        "kg" -> quantity * 1000
        else -> quantity * (sourceVolume ?: return 0.0) * 1.2
    }
    return when (target) {
        "g" -> grams
        "kg" -> grams / 1000
        else -> grams / 1.2 / (targetVolume ?: return 0.0)
    }
}
