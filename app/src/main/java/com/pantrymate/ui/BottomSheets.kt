package com.pantrymate.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import androidx.core.view.isVisible
import androidx.fragment.app.activityViewModels
import androidx.viewbinding.ViewBinding
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.pantrymate.R
import com.pantrymate.data.model.ShoppingItem
import com.pantrymate.data.model.newId
import com.pantrymate.databinding.*
import com.pantrymate.viewmodel.PantryViewModel

abstract class BindingSheet<B : ViewBinding>(private val inflate: (LayoutInflater, ViewGroup?, Boolean) -> B) :
    BottomSheetDialogFragment() {
    private var reference: B? = null
    protected val b get() = requireNotNull(reference)
    protected val vm: PantryViewModel by activityViewModels()

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View = inflate(inflater, container, false).also { reference = it }.root

    override fun onStart() {
        super.onStart()
        dialog?.window?.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
    }

    override fun onDestroyView() {
        reference = null
        super.onDestroyView()
    }
}

class CreateKitchenBottomSheet :
    BindingSheet<BottomSheetCreateKitchenBinding>(BottomSheetCreateKitchenBinding::inflate) {

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        fun busy(value: Boolean) {
            b.save.isEnabled = !value
            b.cancel.isEnabled = !value
            b.nameLayout.isEnabled = !value
            b.loading.isVisible = value
            isCancelable = !value
        }
        b.cancel.setOnClickListener { dismiss() }
        b.save.setOnClickListener {
            val name = b.name.text.toString().trim()
            b.nameLayout.error = if (name.isBlank()) getString(R.string.required) else null

            if (name.isNotBlank()) {
                busy(true)
                vm.createKitchen(name) { success ->
                    if (this.view !== view) return@createKitchen
                    busy(false)
                    if (success == true) dismissAllowingStateLoss()
                    else b.nameLayout.error = getString(R.string.error_title)
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        (dialog as? com.google.android.material.bottomsheet.BottomSheetDialog)?.behavior?.state =
            com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_EXPANDED
    }
}

class JoinKitchenBottomSheet : BindingSheet<BottomSheetJoinKitchenBinding>(BottomSheetJoinKitchenBinding::inflate) {
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        fun busy(value: Boolean) {
            b.save.isEnabled = !value
            b.cancel.isEnabled = !value
            b.codeLayout.isEnabled = !value
            b.loading.isVisible = value
            isCancelable = !value
        }
        b.description.setText(R.string.join_help)
        b.cancel.setOnClickListener { dismiss() }
        b.save.setOnClickListener {
            val code = b.code.text.toString().trim()
            b.codeLayout.error = if (code.isBlank()) getString(R.string.required) else null
            if (code.isBlank()) return@setOnClickListener
            busy(true)
            vm.joinKitchen(code) { success ->
                if (this.view !== view) return@joinKitchen
                busy(false)
                when (success) {
                    true -> dismissAllowingStateLoss()
                    false -> b.codeLayout.error = getString(R.string.invalid_code)
                    null -> b.codeLayout.error = getString(R.string.error_title)
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        (dialog as? com.google.android.material.bottomsheet.BottomSheetDialog)?.behavior?.state =
            com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_EXPANDED
    }
}

class ShoppingItemBottomSheet : BindingSheet<BottomSheetShoppingItemBinding>(BottomSheetShoppingItemBinding::inflate) {
    private var deleteDialog: androidx.appcompat.app.AlertDialog? = null
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val editId = arguments?.getString("shoppingId")
        val item = vm.state.value.current.shopping.find { it.id == editId }
        if (editId != null && item == null) return dismissAllowingStateLoss()
        val kitchenId = vm.state.value.selected
        b.title.setText(if (item == null) R.string.shopping_add_title else R.string.shopping_edit_title)
        b.save.setText(if (item == null) R.string.shopping_add_action else R.string.shopping_save_action)
        fun busy(value: Boolean) {
            b.save.isEnabled = !value
            b.delete.isEnabled = !value
            b.cancel.isEnabled = !value
            b.loading.isVisible = value
            isCancelable = !value
            listOf(b.nameLayout, b.quantityLayout, b.unitLayout, b.memberLayout).forEach { it.isEnabled = !value }
        }
        fun complete(success: Boolean) {
            if (this.view !== view) return
            busy(false)
            if (success) dismissAllowingStateLoss()
            else b.nameLayout.error = getString(R.string.error_title)
        }
        val members = vm.members
        val names = members.map { if (it.id == vm.currentMemberId) vm.state.value.displayName else it.name }
        val labels = listOf(getString(R.string.unassigned)) + names.mapIndexed { index, name ->
            if (names.count { it == name } > 1) "$name (#${index + 1})" else name
        }

        b.unit.setAdapter(
            ArrayAdapter(
                requireContext(),
                android.R.layout.simple_dropdown_item_1line,
                resources.getStringArray(R.array.units)
            )
        )

        b.member.setAdapter(
            ArrayAdapter(
                requireContext(),
                android.R.layout.simple_dropdown_item_1line,
                labels
            )
        )

        if (savedInstanceState == null) {
            b.name.setText(item?.name.orEmpty())
            b.quantity.setText(item?.quantity?.let(::number) ?: "1")
            b.unit.setText(item?.unit ?: "pcs", false)

            b.member.setText(
                labels.getOrElse(members.indexOfFirst { it.id == item?.assigned } + 1) { labels.first() },
                false
            )
        }

        b.cancel.setOnClickListener {
            dismiss()
        }

        b.delete.isVisible = item != null
        b.save.setOnClickListener {
            val name = b.name.text.toString().trim()
            val quantity = b.quantity.text.toString().replace(',', '.').toDoubleOrNull()

            b.nameLayout.error = if (name.isBlank()) getString(R.string.required) else null
            b.quantityLayout.error =
                if (quantity == null || !quantity.isFinite() || quantity <= 0) getString(R.string.invalid_quantity) else null

            if (b.nameLayout.error != null || b.quantityLayout.error != null)
                return@setOnClickListener

            if (kitchenId != vm.state.value.selected) return@setOnClickListener complete(false)
            val assigned = members.getOrNull(labels.indexOf(b.member.text.toString()) - 1)?.id
            busy(true)

            vm.save(
                ShoppingItem(
                    item?.id ?: newId(),
                    name,
                    requireNotNull(quantity),
                    b.unit.text.toString(),
                    assigned,
                    item?.purchased ?: false,
                    item?.pantryIngredientId
                ),
                item,
                ::complete
            )
        }
        b.delete.setOnClickListener {
            if (deleteDialog?.isShowing == true) return@setOnClickListener
            deleteDialog = ingredientDialog(
                title = R.string.delete_title,
                message = getString(R.string.shopping_delete_confirm, item?.name.orEmpty()),
                danger = true,
                actions = listOf(
                    IngredientAction(R.string.delete) {
                        if (this.view === view && item != null && kitchenId == vm.state.value.selected) {
                            busy(true)
                            vm.deleteShopping(item.id, ::complete)
                        }
                    },
                    IngredientAction(R.string.cancel) {}
                )
            )
        }
    }

    override fun onStart() {
        super.onStart()
        (dialog as? com.google.android.material.bottomsheet.BottomSheetDialog)?.behavior?.state =
            com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_EXPANDED
    }

    override fun onDestroyView() {
        deleteDialog?.dismiss()
        deleteDialog = null
        super.onDestroyView()
    }

}
