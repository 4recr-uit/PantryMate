package com.pantrymate.data.model

data class Kitchen(
    val id: String = "",
    val name: String = "",
    val code: String = "",
    val members: Map<String, KitchenMember> = emptyMap()
) {
    @get:com.google.firebase.firestore.Exclude
    val memberCount get() = members.size
}
