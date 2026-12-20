package com.pantrymate.viewmodel

import com.pantrymate.data.model.RecipeSuggestion
import com.pantrymate.data.model.RecipeFailure

sealed interface RecipeState {
    data object Initial : RecipeState
    data object Loading : RecipeState
    data class Success(val suggestions: List<RecipeSuggestion>, val allowExtras: Boolean = true) : RecipeState
    data object Empty : RecipeState
    data object NoMatches : RecipeState
    data class Error(val reason: RecipeFailure, val diagnostic: String? = null) : RecipeState
}
