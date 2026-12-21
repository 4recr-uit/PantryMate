package com.pantrymate.ui

internal fun String.foodTitle() = trim().replaceFirstChar { it.titlecase() }

internal fun recipeSummary(recipe: com.pantrymate.data.model.Recipe) =
    listOfNotNull(
        recipe.cardDescription.takeIf { it.isNotBlank() },
        recipe.aiReason
    ).joinToString("\n\n")
