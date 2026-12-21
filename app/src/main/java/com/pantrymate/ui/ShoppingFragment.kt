package com.pantrymate.ui

import android.os.Bundle
import android.view.View
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.navigation.fragment.NavHostFragment
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.snackbar.Snackbar
import com.pantrymate.R
import com.pantrymate.data.model.ShoppingItem
import com.pantrymate.databinding.FragmentShoppingBinding
import com.pantrymate.viewmodel.DataLoadState
import com.pantrymate.viewmodel.PantryViewModel
import kotlinx.coroutines.flow.combine

class ShoppingFragment : BindingFragment<FragmentShoppingBinding>(FragmentShoppingBinding::inflate) {
    private val pending = mutableSetOf<String>()
    private val filters = mapOf(R.id.filterAll to "All", R.id.filterToBuy to "To Buy",
        R.id.filterMine to "My Items", R.id.filterPurchased to "Purchased")
    private val rows = ShoppingListAdapter(
        click = { edit(it.id) },
        menu = { row ->
            if (!parentFragmentManager.isStateSaved && parentFragmentManager.findFragmentByTag("shoppingActions") == null) {
                ShoppingActionsBottomSheet().apply {
                    arguments = Bundle().apply {
                        putString("shoppingId", row.id)
                        putString("kitchenId", vm.state.value.selected)
                    }
                }.show(parentFragmentManager, "shoppingActions")
            }
        },
        toggle = { row ->
            val item = vm.state.value.current.shopping.find { it.id == row.id }
            if (item != null && vm.shoppingState.value == DataLoadState.Ready) {
                if (!item.purchased && item.pantryIngredientId == null) openShoppingPurchase(vm.state.value.selected, item)
                else if (pending.add(item.id)) {
                    render()
                    vm.togglePurchased(item.id) { success ->
                        pending.remove(item.id)
                        if (view != null) {
                            render()
                            if (!success) Snackbar.make(binding.root, R.string.error_title, Snackbar.LENGTH_LONG).show()
                        }
                    }
                }
            }
        }
    )

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        binding.list.layoutManager = LinearLayoutManager(requireContext())
        binding.list.adapter = rows
        binding.filters.check(filters.entries.firstOrNull { it.value == vm.shoppingFilter }?.key ?: R.id.filterAll)
        binding.filters.setOnCheckedChangeListener { _, id ->
            vm.shoppingFilter = filters[id] ?: "All"
            render()
        }
        binding.fab.setOnClickListener { edit(null) }
        binding.retry.setOnClickListener { vm.loadShopping() }
        binding.clearFilters.setOnClickListener { binding.filters.check(R.id.filterAll) }
        binding.assignedSummary.setOnClickListener { binding.filters.check(R.id.filterMine) }
        observe { combine(vm.state, vm.shoppingState) { _, _ -> Unit }.collect { render() } }
    }

    private fun edit(id: String?) {
        if (vm.shoppingState.value != DataLoadState.Ready || parentFragmentManager.isStateSaved ||
            parentFragmentManager.findFragmentByTag("shoppingItem") != null) return
        ShoppingItemBottomSheet().apply {
            arguments = Bundle().apply { putString("shoppingId", id) }
        }.show(parentFragmentManager, "shoppingItem")
    }

    private fun render() {
        val state = vm.state.value
        val load = vm.shoppingState.value
        val ready = load == DataLoadState.Ready
        val all = state.current.shopping
        val items = if (ready) vm.shopping() else emptyList()
        rows.submitList(items.map { shoppingRow(vm, it).copy(menuEnabled = it.id !in pending) })
        val mine = all.filter { !it.purchased && it.assigned == vm.currentMemberId }
        binding.assignedSummary.isVisible = ready && all.isNotEmpty()
        binding.assignedTitle.text = if (mine.isEmpty()) getString(R.string.shopping_assigned_none)
            else resources.getQuantityString(R.plurals.shopping_assigned_count, mine.size, mine.size)
        binding.assignedNames.isVisible = mine.isNotEmpty()
        binding.assignedNames.text = mine.joinToString(", ") { it.name }
        binding.filterScroll.isVisible = ready && all.isNotEmpty()
        binding.fab.isEnabled = ready
        binding.list.isVisible = ready && items.isNotEmpty()
        binding.loading.isVisible = load == DataLoadState.Loading
        binding.loadMessage.isVisible = load == DataLoadState.Loading
        binding.emptyState.isVisible = load == DataLoadState.Error || (ready && items.isEmpty())
        binding.retry.isVisible = load == DataLoadState.Error
        binding.clearFilters.isVisible = ready && all.isNotEmpty() && items.isEmpty() && vm.shoppingFilter != "All"
        binding.emptyIcon.setImageResource(if (load == DataLoadState.Error) R.drawable.ic_warning else R.drawable.ic_shopping)
        binding.emptyTitle.setText(when {
            load == DataLoadState.Error -> R.string.error_title
            all.isEmpty() -> R.string.shopping_empty_title
            else -> R.string.shopping_filter_empty_title
        })
        binding.emptyDescription.setText(when {
            load == DataLoadState.Error -> R.string.shopping_load_error
            all.isEmpty() -> R.string.shopping_empty_help
            else -> R.string.shopping_filter_empty_help
        })
    }

    override fun onDestroyView() {
        binding.list.adapter = null
        super.onDestroyView()
    }
}

internal fun Fragment.shoppingRow(vm: PantryViewModel, item: ShoppingItem): UiRow {
    val state = vm.state.value
    val assignment = when (val uid = item.assigned) {
        null -> getString(R.string.unassigned)
        vm.currentMemberId -> getString(R.string.shopping_you_buy)
        else -> getString(R.string.assigned_to, state.kitchen.members[uid]?.name ?: getString(R.string.former_member))
    }
    return UiRow(item.id, item.name,
        getString(R.string.recipe_quantity, number(item.quantity), item.unit) + " · " + assignment,
        if (item.pantryIngredientId != null) getString(R.string.added_to_pantry)
            else if (item.purchased) getString(R.string.purchased) else "",
        RowKind.SHOPPING, purchased = item.purchased)
}

internal fun Fragment.openShoppingPurchase(kitchenId: String, item: ShoppingItem) {
    val host = requireActivity().supportFragmentManager.findFragmentById(R.id.navHost) as NavHostFragment
    if (host.navController.currentDestination?.id == R.id.ingredientFormFragment) return
    host.navController.navigate(R.id.ingredientFormFragment, Bundle().apply {
        putString("kitchenId", kitchenId)
        putString("shoppingId", item.id)
        putString("shoppingName", item.name)
        putDouble("shoppingQuantity", item.quantity)
        putString("shoppingUnit", item.unit)
    })
}
