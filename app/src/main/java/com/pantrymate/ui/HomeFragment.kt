package com.pantrymate.ui

import android.os.Bundle
import android.view.View
import androidx.core.view.isVisible
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.pantrymate.R
import com.pantrymate.data.model.expiryAlerts
import com.pantrymate.data.repo.PantryState
import com.pantrymate.databinding.FragmentHomeBinding
import com.pantrymate.databinding.ItemHomeIngredientBinding
import com.pantrymate.viewmodel.DataLoadState
import java.text.SimpleDateFormat
import java.util.Date
import kotlinx.coroutines.flow.combine

class HomeFragment : BindingFragment<FragmentHomeBinding>(FragmentHomeBinding::inflate) {
    private val priorities = HomeIngredientAdapter(
        click = { openIngredient(vm, it.id) },
        menu = { row, anchor -> showIngredientMenu(vm, row, anchor) }
    )

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        binding.priorityList.layoutManager = LinearLayoutManager(requireContext())
        binding.priorityList.adapter = priorities
        binding.inventoryStat.setOnClickListener { mainTab(R.id.inventoryFragment) }
        binding.expiryStat.setOnClickListener { go(R.id.notificationFragment) }
        binding.viewAll.setOnClickListener { go(R.id.notificationFragment) }
        binding.findRecipes.setOnClickListener { mainTab(R.id.recipeFragment) }
        binding.recipeBanner.setOnClickListener { mainTab(R.id.recipeFragment) }
        binding.shoppingSummary.setOnClickListener { mainTab(R.id.shoppingFragment) }
        binding.membersFooter.setOnClickListener { go(R.id.kitchenMembersFragment) }
        binding.retry.setOnClickListener { vm.loadInventory() }
        observe {
            combine(vm.state, vm.inventoryState, vm.shoppingState) { state, inventory, shopping ->
                Triple(state, inventory, shopping)
            }.collect { (state, inventory, shopping) -> render(state, inventory, shopping) }
        }
    }

    override fun onResume() {
        super.onResume()
        render(vm.state.value, vm.inventoryState.value, vm.shoppingState.value)
    }

    private fun render(state: PantryState, inventory: DataLoadState, shopping: DataLoadState) {
        binding.date.text = SimpleDateFormat("EEEE, d MMMM", resources.configuration.locales[0]).format(Date())
        binding.greeting.text = getString(R.string.home_greeting,
            state.displayName.ifBlank { getString(R.string.app_name) })
        val ready = inventory == DataLoadState.Ready
        val urgent = state.current.ingredients.expiryAlerts(vm.currentMemberId).filter { it.days >= 0 }
        binding.inventoryCount.text = if (ready) state.current.ingredients.size.toString() else "…"
        binding.expiryCount.text = if (ready) urgent.size.toString() else "…"
        binding.inventoryStat.contentDescription = getString(R.string.view_pantry) + ": " + binding.inventoryCount.text
        binding.expiryStat.contentDescription = getString(R.string.notifications) + ": " + binding.expiryCount.text
        binding.loading.isVisible = inventory == DataLoadState.Loading
        binding.retry.isVisible = inventory == DataLoadState.Error
        binding.priorityList.isVisible = ready
        binding.status.isVisible = !ready || urgent.isEmpty()
        binding.status.setText(when (inventory) {
            DataLoadState.Loading -> R.string.loading
            DataLoadState.Error -> R.string.error_title
            DataLoadState.Ready -> R.string.empty_notifications
        })
        priorities.submitList(if (ready) urgent.take(3).map { item ->
            toIngredientRow(vm, item, RowKind.EXPIRING).copy(
                badge = if (item.days == 0) getString(R.string.expiry_today)
                    else resources.getQuantityString(R.plurals.days_left, item.days, item.days)
            )
        } else emptyList())
        binding.recipeHint.text = if (ready && urgent.isNotEmpty())
            getString(R.string.home_recipe_ingredients, urgent.take(2).joinToString(", ") { it.name })
            else getString(R.string.home_recipe_hint)

        val items = state.current.shopping
        val remaining = items.count { !it.purchased }
        binding.shoppingSummary.isVisible = shopping == DataLoadState.Ready && remaining > 0
        binding.shoppingTitle.text = resources.getQuantityString(R.plurals.home_items_to_buy, remaining, remaining)
        binding.shoppingDetail.text = getString(R.string.shopping_summary, items.count { it.purchased }, items.size)
        binding.shoppingProgress.progress = if (items.isEmpty()) 0 else items.count { it.purchased } * 100 / items.size
        val names = state.kitchen.members.values.map { it.name }.filter { it.isNotBlank() }.take(3)
        val count = resources.getQuantityString(R.plurals.home_member_count, state.kitchen.memberCount, state.kitchen.memberCount)
        binding.membersFooter.text = (if (names.isEmpty()) count else names.joinToString(", ") + " · " + count) + "  →"
        binding.membersFooter.contentDescription = getString(R.string.members) + ": " + binding.membersFooter.text
    }

    override fun onDestroyView() {
        binding.priorityList.adapter = null
        super.onDestroyView()
    }
}

private class HomeIngredientAdapter(
    private val click: (UiRow) -> Unit,
    private val menu: (UiRow, View) -> Unit
) : ListAdapter<UiRow, HomeIngredientAdapter.Holder>(object : DiffUtil.ItemCallback<UiRow>() {
    override fun areItemsTheSame(old: UiRow, new: UiRow) = old.id == new.id
    override fun areContentsTheSame(old: UiRow, new: UiRow) = old == new
}) {
    class Holder(val binding: ItemHomeIngredientBinding) : RecyclerView.ViewHolder(binding.root)
    override fun onCreateViewHolder(parent: android.view.ViewGroup, viewType: Int) = Holder(
        ItemHomeIngredientBinding.inflate(android.view.LayoutInflater.from(parent.context), parent, false)
    )
    override fun onBindViewHolder(holder: Holder, position: Int) {
        val row = getItem(position)
        with(holder.binding) {
            title.text = row.title
            subtitle.text = row.subtitle
            badge.text = row.badge
            icon.setImageResource(row.icon)
            val container = when (row.tone) {
                R.color.warning -> R.color.warning_container
                R.color.error -> R.color.error_container
                else -> R.color.primary_container
            }
            val textTone = when (row.tone) {
                R.color.warning -> R.color.warning_text
                R.color.error -> R.color.error_text
                else -> row.tone
            }
            icon.imageTintList = android.content.res.ColorStateList.valueOf(
                androidx.core.content.ContextCompat.getColor(root.context, row.tone))
            val background = android.content.res.ColorStateList.valueOf(
                androidx.core.content.ContextCompat.getColor(root.context, container))
            icon.backgroundTintList = background
            badge.backgroundTintList = background
            badge.setTextColor(androidx.core.content.ContextCompat.getColor(root.context, textTone))
            root.setOnClickListener { click(row) }
            more.isEnabled = row.menuEnabled
            more.contentDescription = root.context.getString(R.string.more) + ": " + row.title
            more.setOnClickListener { menu(row, it) }
        }
    }
}
