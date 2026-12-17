package com.pantrymate.ui

import android.os.Bundle
import android.view.View
import android.widget.ArrayAdapter
import androidx.core.view.isVisible
import androidx.navigation.fragment.findNavController
import com.google.android.material.datepicker.MaterialDatePicker
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.pantrymate.R
import android.widget.Toast
import com.pantrymate.data.model.ShoppingItem
import com.pantrymate.data.model.Ingredient
import com.pantrymate.data.model.newId
import com.pantrymate.databinding.FragmentIngredientFormBinding
import java.text.DateFormat
import java.util.Date
import java.util.TimeZone

class IngredientFormFragment :
    BindingFragment<FragmentIngredientFormBinding>(FragmentIngredientFormBinding::inflate) {
    private var expiry: Long? = null
    private var formItemId: String? = null
    private var formKitchenId: String? = null
    private val formatter
        get() = DateFormat.getDateInstance(DateFormat.MEDIUM)
            .apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val id = arguments?.getString("ingredientId")
        val existing = vm.state.value.current.ingredients.find { it.id == id }
        val shoppingId = arguments?.getString("shoppingId")
        val source = shoppingId?.let {
            ShoppingItem(it, arguments?.getString("shoppingName").orEmpty(),
                arguments?.getDouble("shoppingQuantity") ?: 0.0,
                arguments?.getString("shoppingUnit").orEmpty())
        }
        val kitchenId = arguments?.getString("kitchenId")
            ?: savedInstanceState?.getString("kitchenId") ?: vm.state.value.selected
        val itemId = id ?: shoppingId?.let { "shopping-$it" }
            ?: savedInstanceState?.getString("itemId") ?: newId()
        formItemId = itemId
        formKitchenId = kitchenId
        fun setBusy(busy: Boolean) {
            binding.save.isEnabled = !busy
            binding.delete.isEnabled = !busy
        }
        fun complete(success: Boolean) {
            if (this.view !== view) return
            setBusy(false)
            if (success) findNavController().navigateUp()
            else Toast.makeText(requireContext(), if (source == null) R.string.error_title else R.string.transfer_failed, Toast.LENGTH_LONG).show()
        }

        binding.toolbar.menu.clear()
        binding.toolbar.setNavigationIcon(R.drawable.ic_back)
        binding.toolbar.setNavigationContentDescription(R.string.back)
        binding.toolbar.setNavigationOnClickListener {
            findNavController().navigateUp()
        }

        binding.title.setText(if (source != null) R.string.add_to_pantry else if (existing == null) R.string.add_ingredient else R.string.edit_ingredient
        )
        binding.unit.setAdapter(
            ArrayAdapter(
                requireContext(),
                android.R.layout.simple_dropdown_item_1line,
                resources.getStringArray(R.array.units)
            )
        )

        binding.location.setAdapter(
            ArrayAdapter(
                requireContext(),
                android.R.layout.simple_dropdown_item_1line,
                resources.getStringArray(R.array.locations)
            )
        )

        if (savedInstanceState == null) {
            binding.name.setText(existing?.name ?: source?.name.orEmpty())
            binding.quantity.setText(
                (existing?.quantity ?: source?.quantity)?.let(
                    ::number
                ) ?: "1"
            )

            binding.unit.setText(
                existing?.unit ?: source?.unit ?: "pcs",
                false
            )

            binding.location.setText(existing?.location ?: "Fridge", false)
        }

        expiry =
            if (savedInstanceState?.containsKey("expiry") == true)
                savedInstanceState.getLong("expiry")
            else
                existing?.expiry

        expiry?.let { binding.expiry.setText(formatter.format(Date(it))) }
        binding.expiry.isFocusable = false
        binding.expiry.isClickable = true

        binding.expiry.setOnClickListener {
            if (parentFragmentManager.findFragmentByTag("expiryPicker") != null)
                return@setOnClickListener

            val picker = MaterialDatePicker.Builder.datePicker().setTitleText(R.string.expiry)
                .setSelection(expiry ?: MaterialDatePicker.todayInUtcMilliseconds()).build()

            picker.addOnPositiveButtonClickListener {
                expiry = it
                binding.expiry.setText(formatter.format(Date(it)))
                binding.expiryLayout.error = null
            }

            picker.show(parentFragmentManager, "expiryPicker")
        }
        binding.save.setOnClickListener {
            val name = binding.name.text.toString().trim()
            val quantity = binding.quantity.text.toString().replace(',', '.').toDoubleOrNull()

            binding.nameLayout.error = if (name.isBlank()) getString(R.string.required) else null
            binding.quantityLayout.error =
                if (quantity == null || !quantity.isFinite() || quantity <= 0) getString(R.string.invalid_quantity) else null

            binding.expiryLayout.error =
                if (expiry == null) getString(R.string.date_required) else null
            if (binding.nameLayout.error != null || binding.quantityLayout.error != null || binding.expiryLayout.error != null) return@setOnClickListener

            if (kitchenId != vm.state.value.selected) return@setOnClickListener complete(false)
            setBusy(true)
            val ingredient = Ingredient(
                itemId, name, requireNotNull(quantity), binding.unit.text.toString(),
                binding.location.text.toString(), requireNotNull(expiry)
            )
            if (source == null) vm.save(ingredient, ::complete)
            else vm.addPurchase(kitchenId, source, ingredient, ::complete)
        }
        binding.delete.isVisible = existing != null && source == null
        binding.delete.setOnClickListener {
            MaterialAlertDialogBuilder(requireContext()).setTitle(R.string.delete_title)
                .setMessage(existing?.name).setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.delete) { _, _ ->
                    setBusy(true)
                    vm.deleteIngredient(itemId, ::complete)
                }
                .show()
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        expiry?.let { outState.putLong("expiry", it) }
        outState.putString("itemId", formItemId)
        outState.putString("kitchenId", formKitchenId)
        super.onSaveInstanceState(outState)
    }
}
