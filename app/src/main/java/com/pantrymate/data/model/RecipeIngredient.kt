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
