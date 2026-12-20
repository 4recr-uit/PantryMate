package com.pantrymate.ui

import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.core.view.isVisible
import androidx.navigation.fragment.NavHostFragment
import com.pantrymate.R
import com.pantrymate.data.model.Ingredient
import com.pantrymate.data.model.IngredientWriteResult
import com.pantrymate.databinding.BottomSheetIngredientActionsBinding
import com.pantrymate.viewmodel.DataLoadState

class IngredientActionsBottomSheet :
    BindingSheet<BottomSheetIngredientActionsBinding>(BottomSheetIngredientActionsBinding::inflate) {
    private lateinit var original: Ingredient
    private var actionDialog: AlertDialog? = null
    private val kitchenId get() = requireArguments().getString("kitchenId").orEmpty()

    private fun showIngredient() {
        b.itemName.text = original.name
        b.detail.text = toIngredientRow(vm, original).subtitle
    }

    private fun canAct(): Boolean {
        val current = vm.state.value.current.ingredients.find { it.id == original.id }
        val message = when {
            vm.state.value.selected != kitchenId || vm.inventoryState.value != DataLoadState.Ready -> R.string.error_title
            current == null -> R.string.ingredient_menu_deleted
            !vm.canEdit(current) -> R.string.ingredient_owner_only
            else -> return true
        }
        Toast.makeText(requireContext(), message, Toast.LENGTH_LONG).show()
        return false
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        original = requireNotNull(savedInstanceState?.getBundle("original")
            ?: requireArguments().getBundle("original")).ingredient()
        showIngredient()
        b.cancel.setOnClickListener { dismiss() }
        b.consume.setOnClickListener {
            if (!canAct()) return@setOnClickListener
            val manager = parentFragmentManager
            if (manager.findFragmentByTag("consumeIngredient") != null) return@setOnClickListener
            ConsumeIngredientBottomSheet().apply {
                arguments = Bundle().apply {
                    putString("kitchenId", this@IngredientActionsBottomSheet.kitchenId)
                    putBundle("original", this@IngredientActionsBottomSheet.original.snapshot())
                }
            }.show(manager, "consumeIngredient")
            dismiss()
        }
        b.edit.setOnClickListener {
            if (!canAct()) return@setOnClickListener
            val host = requireActivity().supportFragmentManager.findFragmentById(R.id.navHost) as NavHostFragment
            host.navController.navigate(R.id.ingredientFormFragment, Bundle().apply { putString("ingredientId", original.id) })
            dismiss()
        }
        b.delete.setOnClickListener {
            if (!canAct() || actionDialog?.isShowing == true) return@setOnClickListener
            actionDialog = confirmIngredientDelete(original) {
                if (this.view !== view || !canAct()) return@confirmIngredientDelete
                listOf(b.consume, b.edit, b.delete, b.cancel).forEach { it.isEnabled = false }
                b.loading.isVisible = true
                isCancelable = false
                vm.deleteIngredient(original) { result ->
                    if (this.view !== view) return@deleteIngredient
                    listOf(b.consume, b.edit, b.delete, b.cancel).forEach { it.isEnabled = true }
                    b.loading.isVisible = false
                    isCancelable = true
                    when (result) {
                        IngredientWriteResult.Success -> {
                            Toast.makeText(requireContext(), R.string.ingredient_delete_saved, Toast.LENGTH_SHORT).show()
                            dismissAllowingStateLoss()
                        }
                        IngredientWriteResult.Error -> Toast.makeText(requireContext(), R.string.error_title, Toast.LENGTH_LONG).show()
                        is IngredientWriteResult.Conflict -> {
                            val latest = result.latest
                            actionDialog = ingredientDialog(
                                title = if (latest == null) R.string.ingredient_deleted_title else R.string.ingredient_changed_title,
                                message = getString(if (latest == null) R.string.ingredient_menu_deleted else R.string.ingredient_delete_conflict),
                                summary = latest,
                                actions = if (latest == null) listOf(IngredientAction(R.string.close) { dismissAllowingStateLoss() })
                                else listOf(
                                    IngredientAction(R.string.load_latest) {
                                        if (this.view === view) { original = latest; showIngredient() }
                                    },
                                    IngredientAction(R.string.cancel) {}
                                )
                            )
                        }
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
        actionDialog?.dismiss()
        actionDialog = null
        super.onDestroyView()
    }
}
