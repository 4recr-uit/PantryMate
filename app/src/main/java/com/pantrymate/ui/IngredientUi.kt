package com.pantrymate.ui

import android.os.Bundle
import android.widget.Toast
import androidx.fragment.app.Fragment
import com.pantrymate.R
import com.pantrymate.data.model.Ingredient
import com.pantrymate.viewmodel.DataLoadState
import com.pantrymate.viewmodel.PantryViewModel

internal fun Fragment.showIngredientMenu(vm: PantryViewModel, row: UiRow) {
    if (row.kind !in setOf(RowKind.INGREDIENT, RowKind.EXPIRING, RowKind.NOTIFICATION) ||
        vm.inventoryState.value != DataLoadState.Ready) return
    val item = vm.state.value.current.ingredients.find { it.id == row.id } ?: return
    if (!vm.canEdit(item)) return
    val kitchenId = vm.state.value.selected
    if (parentFragmentManager.isStateSaved || parentFragmentManager.findFragmentByTag("ingredientActions") != null) return
    IngredientActionsBottomSheet().apply {
        arguments = Bundle().apply {
            putString("kitchenId", kitchenId)
            putBundle("original", item.snapshot())
        }
    }.show(parentFragmentManager, "ingredientActions")
}

internal fun Fragment.toIngredientRow(
    vm: PantryViewModel, item: Ingredient, kind: RowKind = RowKind.INGREDIENT,
    compactExpiry: Boolean = false
): UiRow {
    val (status, tone) = when {
        item.days < 0 -> resources.getQuantityString(
            R.plurals.days_expired,
            -item.days,
            -item.days
        ) to R.color.error
        item.days == 0 -> getString(R.string.expiry_today) to R.color.warning
        item.days <= 3 -> resources.getQuantityString(
            R.plurals.days_left,
            item.days,
            item.days
        ) to R.color.warning
        else -> resources.getQuantityString(
            R.plurals.days_left,
            item.days,
            item.days
        ) to R.color.primary
    }
    val owner = item.assigned?.let { uid ->
        val name = if (uid == vm.currentMemberId) vm.state.value.displayName
            else vm.state.value.kitchen.members[uid]?.name ?: getString(R.string.former_member)
        getString(R.string.personal_ingredient, name)
    } ?: getString(R.string.shared_ingredient)
    val badge = if (compactExpiry || item.days < 0) status
        else getString(if (item.days <= 3) R.string.soon else R.string.fresh) + " · " + status

    return UiRow(
        item.id,
        item.name,
        getString(R.string.ingredient_summary, number(item.quantity), item.unit, com.pantrymate.Language.location(item.location)) + " · " + owner,
        badge,
        kind,
        if (item.days < 0 || kind == RowKind.NOTIFICATION) R.drawable.ic_warning else R.drawable.ic_leaf,
        tone,
        hasMenu = true,
        menuEnabled = vm.inventoryState.value == DataLoadState.Ready && vm.canEdit(item)
    )
}

internal fun Fragment.openIngredient(vm: PantryViewModel, id: String) {
    val item = vm.state.value.current.ingredients.find { it.id == id } ?: return
    if (!vm.canEdit(item)) {
        Toast.makeText(requireContext(), R.string.ingredient_owner_only, Toast.LENGTH_SHORT).show()
        return
    }
    go(R.id.ingredientFormFragment, Bundle().apply { putString("ingredientId", id) })
}

