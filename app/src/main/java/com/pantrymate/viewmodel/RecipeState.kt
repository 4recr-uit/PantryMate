package com.pantrymate.viewmodel

import com.pantrymate.data.demo.Recipe

sealed interface RecipeState {
    data object Initial : RecipeState
    data object Loading : RecipeState
    data class Success(val recipes: List<Recipe>) : RecipeState
    data object Empty : RecipeState
    data object Error : RecipeState
}