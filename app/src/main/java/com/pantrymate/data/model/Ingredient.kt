package com.pantrymate.data.model

data class Ingredient(
    val id: String = newId(),
    val name: String = "",
    val quantity: Double = 0.0,
    val unit: String = "",
    val location: String = "",
    val expiry: Long = 0L,
    val revision: Long = 0L,
    val assigned: String? = null
) {
    @get:com.google.firebase.firestore.Exclude
    val days: Int get() = ((expiry - today()) / DAY).toInt()
}
