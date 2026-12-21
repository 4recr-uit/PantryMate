package com.pantrymate.ui

import com.pantrymate.R

enum class RowKind { KITCHEN, MEMBER, INGREDIENT, EXPIRING, RECIPE, RECIPE_INGREDIENT, SHOPPING, NOTIFICATION, HEADER }
data class UiRow(
    val id: String,
    val title: String,
    val subtitle: String = "",
    val badge: String = "",
    val kind: RowKind,
    val icon: Int = R.drawable.ic_leaf,
    val tone: Int = R.color.primary,
    val purchased: Boolean = false,
    val hasMenu: Boolean = false,
    val menuEnabled: Boolean = true,
    val avatarId: Int = 0
)
