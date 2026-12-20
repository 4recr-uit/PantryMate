package com.pantrymate.ui

import android.content.res.ColorStateList
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.pantrymate.Language
import com.pantrymate.R
import com.pantrymate.data.model.Ingredient
import com.pantrymate.databinding.DialogIngredientActionBinding

internal data class IngredientAction(val label: Int, val run: () -> Unit)

/** Full-width actions keep long Vietnamese labels readable on small screens. */
internal fun Fragment.ingredientDialog(
    title: Int,
    message: String,
    summary: Ingredient? = null,
    summaryLabel: Int = R.string.ingredient_latest_version,
    note: String? = null,
    danger: Boolean = false,
    cancelable: Boolean = true,
    actions: List<IngredientAction>
): AlertDialog {
    val b = DialogIngredientActionBinding.inflate(layoutInflater)
    b.title.setText(title)
    b.message.text = message
    b.summary.isVisible = summary != null
    b.summaryLabel.setText(summaryLabel)
    summary?.let {
        b.itemName.text = it.name
        b.detail.text = getString(R.string.ingredient_summary, number(it.quantity), it.unit, Language.location(it.location))
    }
    b.note.isVisible = !note.isNullOrBlank()
    b.note.text = note
    if (danger) {
        b.primary.backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(requireContext(), R.color.error_container))
        b.primary.setTextColor(ContextCompat.getColor(requireContext(), R.color.error_text))
    }
    val dialog = MaterialAlertDialogBuilder(requireContext()).setView(b.root).setCancelable(cancelable).create()
    listOf(b.primary, b.secondary, b.tertiary).forEachIndexed { index, button ->
        val action = actions.getOrNull(index)
        button.isVisible = action != null
        if (action != null) {
            button.setText(action.label)
            button.setOnClickListener { dialog.dismiss(); action.run() }
        }
    }
    dialog.show()
    return dialog
}

internal fun Fragment.confirmIngredientDelete(item: Ingredient?, delete: () -> Unit): AlertDialog = ingredientDialog(
    title = R.string.delete_title,
    message = getString(R.string.ingredient_delete_confirm),
    summary = item,
    summaryLabel = R.string.ingredient_name,
    danger = true,
    actions = listOf(IngredientAction(R.string.ingredient_delete_action, delete), IngredientAction(R.string.cancel) {})
)
