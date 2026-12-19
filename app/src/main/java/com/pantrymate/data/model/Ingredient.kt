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
    fun remainingAfterUse(amount: Double): Double {
        require(quantity.isFinite() && quantity > 0 && amount.isFinite() && amount > 0)
        val remaining = java.math.BigDecimal.valueOf(quantity)
            .subtract(java.math.BigDecimal.valueOf(amount)).toDouble()
        val tolerance = Math.ulp(quantity) * 2
        require(remaining >= -tolerance) { "Cannot use more than the available quantity" }
        return if (kotlin.math.abs(remaining) <= tolerance) 0.0 else remaining
    }

    @get:com.google.firebase.firestore.Exclude
    val days: Int get() = ((expiry - today()) / DAY).toInt()
}

fun List<Ingredient>.expiryAlerts(memberId: String): List<Ingredient> = filter {
    (it.assigned == null || it.assigned == memberId) && it.quantity > 0 && it.expiry > 0 && it.days <= 3
}.sortedBy { it.expiry }
