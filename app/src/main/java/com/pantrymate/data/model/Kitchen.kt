package com.pantrymate.data.model

data class Kitchen(
    val id: String,
    val name: String,
    val code: String,
    val role: String = "Owner",
    val memberCount: Int = 3
)