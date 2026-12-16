package com.pantrymate.data.model

data class ShoppingItem(
    val id: String = newId(),
    val name: String,
    val quantity: Double,
    val unit: String,
    val assigned: String? = null,
    val purchased: Boolean = false
)