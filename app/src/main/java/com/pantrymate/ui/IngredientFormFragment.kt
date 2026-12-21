package com.pantrymate.ui

import android.os.Bundle
import android.view.View
import android.widget.ArrayAdapter
import androidx.core.view.isVisible
import androidx.navigation.fragment.findNavController
import com.google.android.material.datepicker.MaterialDatePicker
import androidx.appcompat.app.AlertDialog
import com.pantrymate.R
import android.widget.Toast
import com.pantrymate.data.model.ShoppingItem
import com.pantrymate.data.model.IngredientWriteResult
import com.pantrymate.data.model.Ingredient
import com.pantrymate.data.model.newId
import com.pantrymate.databinding.FragmentIngredientFormBinding
import java.text.DateFormat
import java.util.Date
import java.util.TimeZone

class IngredientFormFragment :
    BindingFragment<FragmentIngredientFormBinding>(FragmentIngredientFormBinding::inflate) {
    private var locationKey = "Fridge"
    private var expiry: Long? = null
    private var originalIngredient: Ingredient? = null
    private var editingExisting = false
    private var selectedOwnerId: String? = null
    private var ownerIds: List<String?> = emptyList()
    private var actionDialog: AlertDialog? = null

    private fun updateFormMode() {
        val fromShopping = arguments?.getString("shoppingId") != null
        binding.eyebrow.setText(if (fromShopping) R.string.shopping_title else R.string.pantry_screen_title)
        binding.title.setText(when {
            fromShopping -> R.string.add_to_pantry
            editingExisting -> R.string.edit_ingredient
            else -> R.string.add_ingredient
        })
        binding.purchaseHint.isVisible = fromShopping
        binding.save.setText(if (fromShopping) R.string.add_to_pantry else R.string.ingredient_save_action)
    }

    private fun setOwner(uid: String?) {
        selectedOwnerId = uid
        val members = vm.members
        val ids = members.map { it.id }.toMutableList()
        val names = members.map {
            if (it.id == vm.currentMemberId) vm.state.value.displayName else it.name
        }.toMutableList()
        if (uid != null && uid !in ids) {
            ids.add(uid)
            names.add(getString(R.string.former_member))
        }
        ownerIds = listOf(null) + ids
        val labels = listOf(getString(R.string.shared_ingredient)) + names.mapIndexed { index, name ->
            if (names.count { it == name } > 1) name + " (#" + (index + 1) + ")" else name
        }
        binding.owner.setAdapter(ArrayAdapter(requireContext(), android.R.layout.simple_dropdown_item_1line, labels))
        binding.owner.setText(labels[ownerIds.indexOf(uid).coerceAtLeast(0)], false)
        binding.ownerLayout.error = null
    }

    private fun loadLatest(item: Ingredient) {
        originalIngredient = item
        editingExisting = true
        formItemId = item.id
        expiry = item.expiry
        binding.name.setText(item.name)
        binding.quantity.setText(number(item.quantity))
        binding.unit.setText(item.unit, false)
        locationKey = item.location
        binding.location.setText(com.pantrymate.Language.location(locationKey), false)
        setOwner(item.assigned)
        binding.expiry.setText(formatter.format(Date(item.expiry)))
        listOf(binding.nameLayout, binding.quantityLayout, binding.expiryLayout).forEach { it.error = null }
        updateFormMode()
    }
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
        if (existing != null && !vm.canEdit(existing)) {
            Toast.makeText(requireContext(), R.string.ingredient_owner_only, Toast.LENGTH_LONG).show()
            findNavController().navigateUp()
            return
        }
        originalIngredient = if (savedInstanceState?.containsKey("original") == true) {
            savedInstanceState.getBundle("original")?.ingredient()
        } else existing
        editingExisting = if (savedInstanceState?.containsKey("editingExisting") == true)
            savedInstanceState.getBoolean("editingExisting") else id != null
        val shoppingId = arguments?.getString("shoppingId")
        val source = shoppingId?.let {
            ShoppingItem(it, arguments?.getString("shoppingName").orEmpty(),
                arguments?.getDouble("shoppingQuantity") ?: 0.0,
                arguments?.getString("shoppingUnit").orEmpty())
        }
        val kitchenId = arguments?.getString("kitchenId")
            ?: savedInstanceState?.getString("kitchenId") ?: vm.state.value.selected
        val itemId = savedInstanceState?.getString("itemId")
            ?: id ?: shoppingId?.let { "shopping-$it" } ?: newId()
        formItemId = itemId
        formKitchenId = kitchenId
        fun setBusy(busy: Boolean) {
            binding.save.isEnabled = !busy
            binding.cancel.isEnabled = !busy
            binding.progress.isVisible = busy
            listOf(binding.nameLayout, binding.quantityLayout, binding.unitLayout,
                binding.locationLayout, binding.expiryLayout, binding.ownerLayout).forEach { it.isEnabled = !busy }
        }
        fun complete(success: Boolean) {
            if (this.view !== view) return
            setBusy(false)
            if (success) findNavController().navigateUp()
            else Toast.makeText(requireContext(), if (source == null) R.string.error_title else R.string.transfer_failed, Toast.LENGTH_LONG).show()
        }

        fun completeIngredient(result: IngredientWriteResult) {
            if (this.view !== view) return
            setBusy(false)
            when (result) {
                IngredientWriteResult.Success -> findNavController().navigateUp()
                IngredientWriteResult.Error -> complete(false)
                is IngredientWriteResult.Conflict -> {
                    val latest = result.latest
                    val actions = if (latest != null) listOf(
                        IngredientAction(R.string.load_latest) { if (this.view === view) loadLatest(latest) },
                        IngredientAction(R.string.keep_editing) {}
                    ) else listOf(
                        IngredientAction(R.string.save_as_new) {
                            if (this.view === view) {
                                originalIngredient = null
                                editingExisting = false
                                formItemId = newId()
                                updateFormMode()
                            }
                        },
                        IngredientAction(R.string.close) { if (this.view === view) findNavController().navigateUp() },
                        IngredientAction(R.string.keep_editing) {}
                    )
                    actionDialog = ingredientDialog(
                        title = if (latest == null) R.string.ingredient_deleted_title else R.string.ingredient_changed_title,
                        message = getString(if (latest == null) R.string.ingredient_deleted_message else R.string.ingredient_conflict_intro),
                        summary = latest,
                        note = if (latest != null) getString(R.string.ingredient_conflict_note) else null,
                        actions = actions
                    )
                }
            }
        }
        updateFormMode()
        binding.cancel.setOnClickListener { findNavController().navigateUp() }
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
                resources.getStringArray(R.array.locations).map { com.pantrymate.Language.location(it) }
            )
        )

        locationKey = savedInstanceState?.getString("storageLocation") ?: originalIngredient?.location ?: "Fridge"
        binding.location.isSaveEnabled = false
        binding.location.setText(com.pantrymate.Language.location(locationKey), false)
        binding.location.setOnItemClickListener { _, _, position, _ ->
            locationKey = resources.getStringArray(R.array.locations)[position]
        }
        binding.owner.isSaveEnabled = false
        setOwner(if (savedInstanceState?.containsKey("ownerId") == true)
            savedInstanceState.getString("ownerId") else originalIngredient?.assigned)
        binding.owner.setOnItemClickListener { _, _, position, _ ->
            selectedOwnerId = ownerIds[position]
            binding.ownerLayout.error = null
        }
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

            binding.location.setText(com.pantrymate.Language.location(locationKey), false)
        }

        expiry =
            if (savedInstanceState?.containsKey("expiry") == true)
                savedInstanceState.getLong("expiry")
            else
                originalIngredient?.expiry

        expiry?.let { binding.expiry.setText(formatter.format(Date(it))) }
        binding.expiry.isFocusable = false
        binding.expiry.isClickable = true
        binding.expiryLayout.setEndIconOnClickListener { binding.expiry.performClick() }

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
            val invalid = listOf(binding.nameLayout, binding.quantityLayout, binding.expiryLayout)
                .firstOrNull { it.error != null }
            if (invalid != null) {
                invalid.editText?.requestFocus()
                invalid.requestRectangleOnScreen(android.graphics.Rect(0, 0, invalid.width, invalid.height), false)
                return@setOnClickListener
            }

            if (kitchenId != vm.state.value.selected) return@setOnClickListener complete(false)
            if (selectedOwnerId != null && vm.members.none { it.id == selectedOwnerId }
                && selectedOwnerId != originalIngredient?.assigned) {
                binding.ownerLayout.error = getString(R.string.ingredient_owner_unavailable)
                return@setOnClickListener
            }
            setBusy(true)
            val ingredient = Ingredient(
                requireNotNull(formItemId), name, requireNotNull(quantity), binding.unit.text.toString(),
                locationKey, requireNotNull(expiry), assigned = selectedOwnerId
            )
            if (source == null) {
                if (editingExisting && originalIngredient == null) {
                    completeIngredient(IngredientWriteResult.Conflict(null))
                } else vm.save(ingredient, originalIngredient, ::completeIngredient)
            }
            else vm.addPurchase(kitchenId, source, ingredient, ::complete)
        }

    }

    override fun onDestroyView() {
        actionDialog?.dismiss()
        actionDialog = null
        super.onDestroyView()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        expiry?.let { outState.putLong("expiry", it) }
        outState.putString("storageLocation", locationKey)
        outState.putString("ownerId", selectedOwnerId)
        outState.putBundle("original", originalIngredient?.snapshot())
        outState.putBoolean("editingExisting", editingExisting)
        outState.putString("itemId", formItemId)
        outState.putString("kitchenId", formKitchenId)
        super.onSaveInstanceState(outState)
    }
}
