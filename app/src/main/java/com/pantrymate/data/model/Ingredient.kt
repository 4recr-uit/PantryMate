package com.pantrymate.data.model

const val DAY = 86_400_000L

data class Ingredient(
    val id: String = newId(),
    val name: String,
    val quantity: Double,
    val unit: String,
    val location: String,
    val expiry: Long
) {
    val days: Int get() = ((expiry - today()) / DAY).toInt()
}
