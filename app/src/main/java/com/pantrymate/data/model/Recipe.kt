package com.pantrymate.data.model

data class Recipe(
    val id: String,
    val name: String,
    val description: String,
    val minutes: Int,
    val servings: Int,
    val ingredients: List<RecipeIngredient>,
    val steps: List<String>
)
