package com.pantrymate.data.model

data class ShoppingItem(
    val id: String = newId(),
    val name: String = "",
    val quantity: Double = 0.0,
    val unit: String = "",
    val assigned: String? = null,
    val purchased: Boolean = false,
    val pantryIngredientId: String? = null
)
