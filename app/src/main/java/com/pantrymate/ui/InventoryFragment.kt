package com.pantrymate.ui

import android.os.Bundle
import android.view.View
import android.view.inputmethod.EditorInfo
import androidx.appcompat.app.AlertDialog
import androidx.core.view.isVisible
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.widget.doAfterTextChanged
import androidx.recyclerview.widget.LinearLayoutManager
import com.pantrymate.R
import com.pantrymate.databinding.FragmentInventoryBinding
import com.pantrymate.viewmodel.DataLoadState
import com.pantrymate.viewmodel.InventorySort
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.flow.combine

class InventoryFragment : BindingFragment<FragmentInventoryBinding>(FragmentInventoryBinding::inflate) {
    private var sortDialog: AlertDialog? = null
    private val sortOptions = listOf(
        InventorySort.EXPIRY to R.string.pantry_sorted_expiry,
        InventorySort.NAME to R.string.pantry_sorted_name,
        InventorySort.NEWEST to R.string.pantry_sorted_newest
    )
    private val rows = InventoryIngredientAdapter(
        click = { openIngredient(vm, it.id) },
        menu = { row, _ -> showIngredientMenu(vm, row) }
    )
    private val locations = mapOf(R.id.locationAll to "All", R.id.locationFridge to "Fridge",
        R.id.locationFreezer to "Freezer", R.id.locationPantry to "Pantry")
    private val owners = mapOf(R.id.ownerAll to "All", R.id.ownerShared to "Shared",
        R.id.ownerMine to "Mine", R.id.ownerOthers to "Others")

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        binding.list.layoutManager = LinearLayoutManager(requireContext())
        binding.list.adapter = rows
        binding.locations.check(locations.entries.firstOrNull { it.value == vm.inventoryFilter }?.key ?: R.id.locationAll)
        binding.owners.check(owners.entries.firstOrNull { it.value == vm.inventoryOwnerFilter }?.key ?: R.id.ownerAll)
        binding.search.setText(vm.inventoryQuery)
        binding.search.doAfterTextChanged {
            vm.inventoryQuery = it.toString()
            render()
        }
        binding.search.setOnEditorActionListener { _, action, _ ->
            if (action != EditorInfo.IME_ACTION_SEARCH) false else {
                WindowInsetsControllerCompat(requireActivity().window, view).hide(WindowInsetsCompat.Type.ime())
                binding.search.clearFocus()
                true
            }
        }
        binding.locations.setOnCheckedChangeListener { _, id ->
            vm.inventoryFilter = locations[id] ?: "All"
            render()
        }
        binding.owners.setOnCheckedChangeListener { _, id ->
            vm.inventoryOwnerFilter = owners[id] ?: "All"
            render()
        }
        binding.fab.setOnClickListener { go(R.id.ingredientFormFragment) }
        binding.retry.setOnClickListener { vm.loadInventory() }
        binding.sortOrder.setOnClickListener {
            if (sortDialog?.isShowing == true) return@setOnClickListener
            sortDialog = MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.pantry_sort_title)
                .setSingleChoiceItems(sortOptions.map { getString(it.second) }.toTypedArray(),
                    sortOptions.indexOfFirst { it.first == vm.inventorySort }) { dialog, index ->
                    vm.inventorySort = sortOptions[index].first
                    render()
                    dialog.dismiss()
                }
                .setNegativeButton(R.string.cancel, null)
                .show()
        }
        binding.clearFilters.setOnClickListener {
            binding.locations.check(R.id.locationAll)
            binding.owners.check(R.id.ownerAll)
            binding.search.text?.clear()
        }
        observe {
            combine(vm.state, vm.inventoryState) { _, _ -> Unit }.collect { render() }
        }
    }

    override fun onResume() {
        super.onResume()
        render()
    }

    private fun render() {
        val load = vm.inventoryState.value
        val ready = load == DataLoadState.Ready
        val items = if (ready) vm.inventory() else emptyList()
        val filtered = vm.inventoryQuery.isNotBlank() || vm.inventoryFilter != "All" || vm.inventoryOwnerFilter != "All"
        rows.submitList(items.map { toIngredientRow(vm, it, compactExpiry = true) })
        binding.fab.isEnabled = ready
        binding.rowMeta.isVisible = ready
        binding.count.text = resources.getQuantityString(R.plurals.pantry_ingredient_count, items.size, items.size)
        binding.sortOrder.setText(sortOptions.first { it.first == vm.inventorySort }.second)
        binding.list.isVisible = ready && items.isNotEmpty()
        binding.loading.isVisible = load == DataLoadState.Loading
        binding.loadMessage.isVisible = load == DataLoadState.Loading
        binding.emptyState.isVisible = load == DataLoadState.Error || (ready && items.isEmpty())
        binding.retry.isVisible = load == DataLoadState.Error
        binding.clearFilters.isVisible = ready && items.isEmpty() && filtered
        binding.emptyIcon.setImageResource(if (load == DataLoadState.Error) R.drawable.ic_warning else R.drawable.ic_pantry)
        binding.emptyTitle.setText(when {
            load == DataLoadState.Error -> R.string.error_title
            filtered -> R.string.pantry_no_results_title
            else -> R.string.pantry_empty_title
        })
        binding.emptyDescription.setText(when {
            load == DataLoadState.Error -> R.string.pantry_load_error
            filtered -> R.string.pantry_no_results_help
            else -> R.string.pantry_empty_help
        })
    }

    override fun onDestroyView() {
        sortDialog?.dismiss()
        sortDialog = null
        binding.list.adapter = null
        super.onDestroyView()
    }
}
