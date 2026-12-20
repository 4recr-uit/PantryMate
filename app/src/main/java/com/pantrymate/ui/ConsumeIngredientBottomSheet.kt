package com.pantrymate.ui

import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import com.pantrymate.R
import com.pantrymate.data.model.Ingredient
import com.pantrymate.data.model.IngredientWriteResult
import com.pantrymate.databinding.BottomSheetConsumeIngredientBinding
import java.math.BigDecimal

class ConsumeIngredientBottomSheet :
    BindingSheet<BottomSheetConsumeIngredientBinding>(BottomSheetConsumeIngredientBinding::inflate) {
    private lateinit var original: Ingredient
    private var conflictDialog: AlertDialog? = null

    private fun quantityText(value: Double) = BigDecimal.valueOf(value).stripTrailingZeros().toPlainString()

    private fun updatePreview() {
        val amount = b.quantity.text.toString().trim().replace(',', '.').toDoubleOrNull()
        val remaining = amount?.let { runCatching { original.remainingAfterUse(it) }.getOrNull() }
        b.remaining.isVisible = remaining != null
        if (remaining != null) b.remaining.text = if (remaining == 0.0) getString(R.string.usage_removes_item)
            else getString(R.string.usage_remaining, quantityText(remaining), original.unit)
    }

    private fun showIngredient() {
        b.itemName.text = original.name
        b.available.text = getString(R.string.usage_available, quantityText(original.quantity), original.unit)
        b.quantityLayout.suffixText = original.unit
        b.quantityLayout.error = null
        updatePreview()
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        original = requireNotNull(savedInstanceState?.getBundle("original")
            ?: requireArguments().getBundle("original")).ingredient()
        val kitchenId = requireArguments().getString("kitchenId").orEmpty()
        isCancelable = true
        showIngredient()
        b.quantity.doAfterTextChanged {
            b.quantityLayout.error = null
            updatePreview()
        }
        b.useAll.setOnClickListener { b.quantity.setText(quantityText(original.quantity)) }
        b.cancel.setOnClickListener { dismiss() }
        b.save.setOnClickListener {
            val amount = b.quantity.text.toString().trim().replace(',', '.').toDoubleOrNull()
            if (amount == null || runCatching { original.remainingAfterUse(amount) }.isFailure) {
                b.quantityLayout.error = getString(R.string.invalid_used_quantity, quantityText(original.quantity), original.unit)
                return@setOnClickListener
            }
            b.save.isEnabled = false
            b.useAll.isEnabled = false
            b.cancel.isEnabled = false
            b.quantity.isEnabled = false
            b.loading.isVisible = true
            isCancelable = false
            vm.consumeIngredient(kitchenId, original, amount) { result ->
                if (this.view !== view) return@consumeIngredient
                b.save.isEnabled = true
                b.useAll.isEnabled = true
                b.cancel.isEnabled = true
                b.quantity.isEnabled = true
                b.loading.isVisible = false
                isCancelable = true
                when (result) {
                    IngredientWriteResult.Success -> {
                        Toast.makeText(requireContext(), R.string.usage_saved, Toast.LENGTH_SHORT).show()
                        dismissAllowingStateLoss()
                    }
                    IngredientWriteResult.Error -> b.quantityLayout.error = getString(R.string.usage_failed)
                    is IngredientWriteResult.Conflict -> {
                        val latest = result.latest
                        conflictDialog = ingredientDialog(
                            title = if (latest == null) R.string.ingredient_deleted_title else R.string.ingredient_changed_title,
                            message = getString(if (latest == null) R.string.usage_deleted else R.string.usage_conflict_intro),
                            summary = latest,
                            cancelable = latest != null,
                            actions = if (latest == null) listOf(
                                IngredientAction(R.string.close) { dismissAllowingStateLoss() }
                            ) else listOf(
                                IngredientAction(R.string.load_latest) {
                                    if (this.view === view) {
                                        original = latest
                                        b.quantity.text?.clear()
                                        showIngredient()
                                    }
                                },
                                IngredientAction(R.string.cancel) {}
                            )
                        )
                    }
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        (dialog as? com.google.android.material.bottomsheet.BottomSheetDialog)?.behavior?.state =
            com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_EXPANDED
    }

    override fun onSaveInstanceState(outState: Bundle) {
        if (::original.isInitialized) outState.putBundle("original", original.snapshot())
        super.onSaveInstanceState(outState)
    }

    override fun onDestroyView() {
        conflictDialog?.dismiss()
        conflictDialog = null
        super.onDestroyView()
    }
}
