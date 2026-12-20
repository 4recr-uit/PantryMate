package com.pantrymate.ui

import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.core.view.isVisible
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.pantrymate.R
import com.pantrymate.data.model.ShoppingItem
import com.pantrymate.databinding.BottomSheetShoppingActionsBinding
import com.pantrymate.viewmodel.DataLoadState

class ShoppingActionsBottomSheet :
    BindingSheet<BottomSheetShoppingActionsBinding>(BottomSheetShoppingActionsBinding::inflate) {
    private var deleteDialog: AlertDialog? = null
    private val kitchenId get() = requireArguments().getString("kitchenId").orEmpty()
    private val itemId get() = requireArguments().getString("shoppingId").orEmpty()

    private fun currentItem(): ShoppingItem? {
        val item = vm.state.value.current.shopping.find { it.id == itemId }
        if (kitchenId != vm.state.value.selected || vm.shoppingState.value != DataLoadState.Ready || item == null) {
            Toast.makeText(requireContext(), R.string.error_title, Toast.LENGTH_LONG).show()
            return null
        }
        return item
    }

    private fun update(write: ((Boolean) -> Unit) -> Unit) {
        val currentView = requireView()
        fun busy(value: Boolean) {
            listOf(b.edit, b.claim, b.addToPantry, b.delete, b.cancel).forEach { it.isEnabled = !value }
            b.loading.isVisible = value
            isCancelable = !value
        }
        busy(true)
        write { success ->
            if (view === currentView) {
                busy(false)
                if (success) dismissAllowingStateLoss()
                else Toast.makeText(requireContext(), R.string.error_title, Toast.LENGTH_LONG).show()
            }
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val item = currentItem() ?: return dismissAllowingStateLoss()
        b.itemName.text = item.name
        b.detail.text = shoppingRow(vm, item).subtitle
        b.claim.isVisible = !item.purchased && (item.assigned == null || item.assigned == vm.currentMemberId)
        b.claim.setText(if (item.assigned == vm.currentMemberId) R.string.unclaim else R.string.claim)
        b.addToPantry.setText(when {
            item.pantryIngredientId == null -> R.string.add_to_pantry
            item.purchased -> R.string.undo_purchased
            else -> R.string.mark_purchased
        })
        b.addToPantry.setIconResource(if (item.pantryIngredientId == null) R.drawable.ic_pantry else R.drawable.ic_check)
        b.edit.setOnClickListener {
            if (currentItem() == null || parentFragmentManager.findFragmentByTag("shoppingItem") != null) return@setOnClickListener
            ShoppingItemBottomSheet().apply {
                arguments = Bundle().apply { putString("shoppingId", itemId) }
            }.show(parentFragmentManager, "shoppingItem")
            dismiss()
        }
        b.claim.setOnClickListener {
            val current = currentItem() ?: return@setOnClickListener
            if (!current.purchased) update { vm.claim(itemId, it) }
        }
        b.addToPantry.setOnClickListener {
            val current = currentItem() ?: return@setOnClickListener
            if (current.pantryIngredientId != null) update { vm.togglePurchased(itemId, it) }
            else { openShoppingPurchase(kitchenId, current); dismiss() }
        }
        b.delete.setOnClickListener {
            val current = currentItem() ?: return@setOnClickListener
            if (deleteDialog?.isShowing == true) return@setOnClickListener
            deleteDialog = ingredientDialog(
                title = R.string.delete_title,
                message = getString(R.string.shopping_delete_confirm, current.name),
                danger = true,
                actions = listOf(
                    IngredientAction(R.string.delete) { if (this.view === view && currentItem() != null) update { vm.deleteShopping(itemId, it) } },
                    IngredientAction(R.string.cancel) {}
                )
            )
        }
        b.cancel.setOnClickListener { dismiss() }
    }

    override fun onStart() {
        super.onStart()
        (dialog as? BottomSheetDialog)?.behavior?.state = BottomSheetBehavior.STATE_EXPANDED
    }

    override fun onDestroyView() {
        deleteDialog?.dismiss()
        deleteDialog = null
        super.onDestroyView()
    }
}
