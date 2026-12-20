package com.pantrymate.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import android.os.Bundle
import android.view.View
import androidx.appcompat.widget.PopupMenu
import androidx.core.view.MenuItemCompat
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import com.pantrymate.R
import com.pantrymate.data.repo.PantryState
import com.pantrymate.data.repo.parseExclusions
import com.pantrymate.data.repo.validExclusions
import com.pantrymate.data.model.Ingredient
import com.pantrymate.data.model.assess
import com.pantrymate.data.model.RecipeIngredient
import com.pantrymate.data.model.RecipeFailure
import com.pantrymate.data.model.expiryAlerts
import com.pantrymate.notifications.ExpiryNotifications
import com.pantrymate.MainActivity
import com.pantrymate.databinding.ContentScreenBinding
import com.pantrymate.databinding.FragmentInventoryBinding
import com.pantrymate.databinding.FragmentShoppingBinding
import com.pantrymate.viewmodel.PantryViewModel
import com.pantrymate.viewmodel.RecipeState
import com.pantrymate.viewmodel.DataLoadState
import kotlinx.coroutines.flow.combine

internal fun String.foodTitle() = trim().replaceFirstChar { it.titlecase() }

private fun recipeSummary(recipe: com.pantrymate.data.model.Recipe) =
    listOfNotNull(
        recipe.cardDescription.takeIf { it.isNotBlank() },
        recipe.aiReason
    ).joinToString("\n\n")

abstract class ScreenFragment(
    layout: Int,
    private val showNotifications: Boolean = false
) : Fragment(layout) {
    protected val vm: PantryViewModel by activityViewModels()
    private var reference: ContentScreenBinding? = null
    protected val b get() = requireNotNull(reference)
    protected lateinit var rows: PantryListAdapter

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        reference = ContentScreenBinding.bind(view.findViewById(R.id.content))
        rows = PantryListAdapter(::onRow, ::onMenu, ::onToggle)

        b.list.layoutManager = LinearLayoutManager(requireContext())
        b.list.adapter = rows
        b.searchLayout.isVisible = false
        b.filters.isVisible = false
        b.section.isVisible = false
        b.primary.isVisible = false
        b.secondary.isVisible = false
        val notifications = b.toolbar.menu.findItem(R.id.notifications)
        notifications.isVisible = showNotifications
        if (showNotifications) {
            observe {
                combine(vm.state, vm.inventoryState) { state, inventory ->
                    inventory == DataLoadState.Ready &&
                        state.current.ingredients.expiryAlerts(vm.currentMemberId).isNotEmpty()
                }.collect { hasAlerts ->
                    notifications.setIcon(
                        if (hasAlerts) R.drawable.ic_notification_alert else R.drawable.ic_notification
                    )
                    MenuItemCompat.setContentDescription(
                        notifications,
                        getString(if (hasAlerts) R.string.notifications_with_alerts else R.string.notifications)
                    )
                }
            }
        }

        b.toolbar.setOnMenuItemClickListener {
            when (it.itemId) {
                R.id.account -> AccountBottomSheet().show(
                    parentFragmentManager,
                    "account"
                )

                R.id.notifications -> go(R.id.notificationFragment)
            }

            true
        }

        if (this is InventoryFragment || this is ShoppingFragment) {
            // Scroll the FAB clearance with the content instead of clipping the viewport.
            val content = b.root.getChildAt(0)
            content.setPadding(
                content.paddingLeft, content.paddingTop, content.paddingRight,
                content.paddingBottom + resources.getDimensionPixelSize(R.dimen.touch) +
                    resources.getDimensionPixelSize(R.dimen.space_32)
            )
        }
        configure()

        observe {
            vm.state.collect {
                b.eyebrow.setText(R.string.shared_kitchen_label)
                render(it)
            }
        }
        if (this is KitchenListFragment || this is InventoryFragment || this is ShoppingFragment || this is NotificationFragment || this is HomeFragment || this is RecipeDetailFragment) {
            val loadingState = when (this) {
                is ShoppingFragment -> vm.shoppingState
                is InventoryFragment, is NotificationFragment, is HomeFragment, is RecipeDetailFragment -> vm.inventoryState
                else -> vm.loadState
            }
            b.retry.setOnClickListener {
                when (this) {
                    is ShoppingFragment -> vm.loadShopping()
                    is InventoryFragment, is NotificationFragment, is HomeFragment, is RecipeDetailFragment -> vm.loadInventory()
                    else -> vm.refresh()
                }
            }
            val fab = when (this) {
                is ShoppingFragment -> FragmentShoppingBinding.bind(view).fab
                is InventoryFragment -> FragmentInventoryBinding.bind(view).fab
                else -> null
            }
            observe {
                loadingState.collect { state ->
                    if (fab != null) {
                        b.primary.isEnabled = state is DataLoadState.Ready
                        fab.isEnabled = b.primary.isEnabled
                    }
                    b.loading.isVisible = state is DataLoadState.Loading
                    b.retry.isVisible = state is DataLoadState.Error
                    b.list.isVisible = state is DataLoadState.Ready
                    when (state) {
                        DataLoadState.Ready -> render(vm.state.value)
                        DataLoadState.Loading -> {
                            b.status.isVisible = true
                            b.status.setText(R.string.loading)
                        }

                        DataLoadState.Error -> {
                            b.status.isVisible = true
                            b.status.setText(R.string.error_title)
                        }
                    }
                }
            }
        }
    }

    protected fun shoppingResult(success: Boolean) {
        if (!success && view != null) {
            Snackbar.make(b.root, R.string.error_title, Snackbar.LENGTH_LONG).show()
        }
    }

    protected open fun configure() {}
    protected abstract fun render(state: PantryState)
    protected open fun onToggle(row: UiRow) { vm.togglePurchased(row.id, ::shoppingResult) }
    protected open fun onRow(row: UiRow) {}
    protected open fun onMenu(row: UiRow, anchor: View) {
        if (row.kind !in setOf(RowKind.INGREDIENT, RowKind.EXPIRING, RowKind.NOTIFICATION) ||
            vm.inventoryState.value != DataLoadState.Ready) return
        val item = vm.state.value.current.ingredients.find { it.id == row.id } ?: return
        if (!vm.canEdit(item)) return
        val kitchenId = vm.state.value.selected
        PopupMenu(requireContext(), anchor).apply {
            menu.add(0, 1, 0, R.string.record_usage)
            menu.add(0, 2, 1, R.string.edit)
            setOnMenuItemClickListener {
                if (it.itemId == 1) {
                    if (parentFragmentManager.findFragmentByTag("consumeIngredient") == null) {
                        ConsumeIngredientBottomSheet().apply {
                            arguments = Bundle().apply {
                                putString("kitchenId", kitchenId)
                                putBundle("original", item.snapshot())
                            }
                        }.show(parentFragmentManager, "consumeIngredient")
                    }
                } else editIngredient(item.id)
                true
            }
            show()
        }
    }
    protected fun back() {
        b.toolbar.setNavigationIcon(R.drawable.ic_back)
        b.toolbar.setNavigationContentDescription(R.string.back)
        b.toolbar.setNavigationOnClickListener {
            findNavController().navigateUp()
        }
    }

    protected fun title(value: Int, description: Int) {
        b.heading.setText(value)
        b.subtitle.setText(description)
    }

    protected fun action(label: Int, click: () -> Unit) {
        b.primary.isVisible = true
        b.primary.setText(label)
        b.primary.setOnClickListener { click() }
    }

    protected fun secondary(label: Int, click: () -> Unit) {
        b.secondary.isVisible = true
        b.secondary.setText(label)
        b.secondary.setOnClickListener { click() }
    }

    protected fun empty(empty: Boolean, label: Int) {
        b.status.isVisible = empty
        b.status.setText(label)
    }

    protected fun filters(
        labels: List<Pair<String, Int>>,
        selected: String,
        group: ChipGroup = b.filters,
        changed: (String) -> Unit
    ) {
        group.isVisible = true
        labels.forEach { (key, label) ->
            val chip = Chip(requireContext()).apply {
                id = View.generateViewId()
                setText(label)
                isCheckable = true
                isChecked =
                key == selected
                minHeight = resources.getDimensionPixelSize(R.dimen.touch)
            }
            group.addView(chip)
            chip.setOnCheckedChangeListener { _, checked -> if (checked) changed(key) }
        }
    }

    protected fun ingredientRow(item: Ingredient, kind: RowKind = RowKind.INGREDIENT): UiRow {
        val (status, tone) = when {
            item.days < 0 -> resources.getQuantityString(
                R.plurals.days_expired,
                -item.days,
                -item.days
            ) to R.color.error
            item.days == 0 -> getString(R.string.expiry_today) to R.color.warning
            item.days <= 3 -> resources.getQuantityString(
                R.plurals.days_left,
                item.days,
                item.days
            ) to R.color.warning
            else -> resources.getQuantityString(
                R.plurals.days_left,
                item.days,
                item.days
            ) to R.color.primary
        }
        val owner = item.assigned?.let { uid ->
            val name = if (uid == vm.currentMemberId) vm.state.value.displayName
                else vm.state.value.kitchen.members[uid]?.name ?: getString(R.string.former_member)
            getString(R.string.personal_ingredient, name)
        } ?: getString(R.string.shared_ingredient)
        val badge =  if (item.days < 0) status else getString(if (item.days <= 3) R.string.soon else R.string.fresh) + " · " + status

        return UiRow(
            item.id,
            item.name.foodTitle(),
            getString(R.string.ingredient_summary, number(item.quantity), item.unit, item.location) + " · " + owner,
            badge,
            kind,
            if (item.days < 0 || kind == RowKind.NOTIFICATION) R.drawable.ic_warning else R.drawable.ic_leaf,
            tone,
            hasMenu = true,
            menuEnabled = vm.inventoryState.value == DataLoadState.Ready && vm.canEdit(item)
        )
    }

    protected fun editIngredient(id: String) {
        val item = vm.state.value.current.ingredients.find { it.id == id } ?: return
        if (!vm.canEdit(item)) {
            Toast.makeText(requireContext(), R.string.ingredient_owner_only, Toast.LENGTH_SHORT).show()
            return
        }
        go(R.id.ingredientFormFragment, Bundle().apply { putString("ingredientId", id) })
    }

    override fun onDestroyView() {
        b.list.adapter = null
        reference = null
        super.onDestroyView()
    }
}

class KitchenListFragment : ScreenFragment(R.layout.fragment_kitchen_list) {
    override fun configure() {
        title(R.string.kitchens, R.string.kitchens_desc)
        observe { vm.deletingKitchens.collect { render(vm.state.value) } }
        action(R.string.create_kitchen) {
            CreateKitchenBottomSheet().show(
                parentFragmentManager,
                "createKitchen"
            )
        }
        secondary(R.string.join_kitchen) {
            JoinKitchenBottomSheet().show(
                parentFragmentManager,
                "joinKitchen"
            )
        }
    }

    override fun render(state: PantryState) {
        rows.submitList(state.kitchens.map {
            UiRow(
                it.id,
                it.name,
                resources.getQuantityString(
                    R.plurals.kitchen_members,
                    it.memberCount,
                    it.memberCount,
                    vm.roleIn(it)
                ),
                kind = RowKind.KITCHEN,
                icon = R.drawable.ic_home,
                hasMenu = vm.canDeleteKitchen(it.id),
                menuEnabled = it.id !in vm.deletingKitchens.value
            )
        })

        empty(state.kitchens.isEmpty(), R.string.empty_kitchens)
    }

    override fun onMenu(row: UiRow, anchor: View) {
        if (!vm.canDeleteKitchen(row.id) || row.id in vm.deletingKitchens.value) return
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.delete_kitchen)
            .setMessage(getString(R.string.delete_kitchen_message, row.title))
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.delete) { _, _ ->
                vm.deleteKitchen(row.id) { success ->
                    if (view != null) Snackbar.make(
                        b.root,
                        if (success) R.string.kitchen_deleted else R.string.delete_kitchen_failed,
                        Snackbar.LENGTH_LONG
                    ).show()
                }
            }.show()
    }
    override fun onRow(row: UiRow) {
        if (row.id in vm.deletingKitchens.value) return
        vm.selectKitchen(row.id)
        resetTo(R.id.homeFragment)
    }
}

class HomeFragment : ScreenFragment(R.layout.fragment_home, showNotifications = true) {
    override fun configure() {
        b.toolbar.setNavigationIcon(R.drawable.ic_switch)
        b.toolbar.setNavigationContentDescription(R.string.switch_kitchen)
        b.toolbar.setNavigationOnClickListener { resetTo(R.id.kitchenListFragment) }
        b.toolbar.setOnClickListener { resetTo(R.id.kitchenListFragment) }
        b.toolbar.contentDescription = getString(R.string.switch_kitchen)

        b.stats.isVisible = true
        b.statOne.setOnClickListener { mainTab(R.id.inventoryFragment) }
        b.statTwo.setOnClickListener { go(R.id.notificationFragment) }
        b.feature.isVisible = true
        b.featureAction.setOnClickListener { mainTab(R.id.recipeFragment) }

        b.section.isVisible = true
        action(R.string.shopping_title) { mainTab(R.id.shoppingFragment) }
        secondary(R.string.members) { go(R.id.kitchenMembersFragment) }
        (b.progress.parent as android.view.ViewGroup).let { container ->
            container.removeView(b.progress)
            container.addView(b.progress, container.indexOfChild(b.primary))
        }
    }

    override fun render(state: PantryState) {
        b.toolbar.title = state.kitchen.name
        b.heading.text = getString(R.string.greeting, state.displayName)
        b.statOne.text = getString(R.string.total_count, state.current.ingredients.size)
        b.statTwo.text = getString(R.string.soon_count,
                state.current.ingredients.expiryAlerts(vm.currentMemberId).count { it.days >= 0 })

        val urgent = state.current.ingredients.expiryAlerts(vm.currentMemberId)
            .filter { it.days >= 0 }.take(3)

        rows.submitList(urgent.map { ingredientRow(it, RowKind.EXPIRING) })

        empty(
            urgent.isEmpty(),
            R.string.empty_notifications
        )

        val shopping = state.current.shopping
        b.progress.isVisible = true
        b.progress.progress = if (shopping.isEmpty()) 0 else shopping.count { it.purchased } * 100 / shopping.size
        b.primary.text = getString(R.string.shopping_title) + " · " + getString(
            R.string.shopping_summary,
            shopping.count { it.purchased },
            shopping.size
        )
        b.secondary.text = resources.getQuantityString(R.plurals.member_summary, state.kitchen.memberCount, state.kitchen.memberCount)
    }

    override fun onRow(row: UiRow) = editIngredient(row.id)
}

class KitchenMembersFragment : ScreenFragment(R.layout.fragment_kitchen_members) {
    private var kitchenId = ""

    override fun configure() {
        kitchenId = vm.state.value.selected
        back()
        title(R.string.members, R.string.members_help)

        b.feature.isVisible = true
        b.featureTitle.setText(R.string.invite)
        b.featureAction.setText(R.string.copy)
        b.featureAction.setIconResource(R.drawable.ic_copy)

        b.featureAction.setOnClickListener {
            val clipboard =
                requireContext().getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            clipboard.setPrimaryClip(
                ClipData.newPlainText(
                    getString(R.string.invite),
                    vm.state.value.kitchen.code
                )
            )
            Snackbar.make(b.root, R.string.copied, Snackbar.LENGTH_SHORT).show()
        }

        action(R.string.leave_kitchen) {
            if (vm.canDeleteKitchen(kitchenId)) {
                MaterialAlertDialogBuilder(requireContext())
                    .setTitle(R.string.leave_kitchen)
                    .setMessage(R.string.owner_leave_help)
                    .setPositiveButton(android.R.string.ok, null)
                    .show()
            } else confirmRemoval(vm.currentMemberId, vm.state.value.displayName)
        }
        observe { vm.changingMembers.collect { render(vm.state.value) } }
    }

    override fun render(state: PantryState) {
        b.toolbar.title = state.kitchen.name
        b.subtitle.text = resources.getQuantityString(R.plurals.member_summary, state.kitchen.memberCount, state.kitchen.memberCount)
        b.featureBody.text = state.kitchen.code
        val busy = kitchenId in vm.changingMembers.value
        b.primary.isEnabled = !busy

        rows.submitList(vm.members.map {
            UiRow(
                it.id,
                if (it.id == vm.currentMemberId) state.displayName else it.name,
                it.role,
                kind = RowKind.MEMBER,
                icon = R.drawable.ic_account,
                hasMenu = vm.canDeleteKitchen(kitchenId) && it.id != vm.currentMemberId && it.role == "Member",
                menuEnabled = !busy
            )
        })
    }

    private fun memberResult(success: Boolean) {
        if (view == null) return
        Snackbar.make(b.root, if (success) R.string.member_updated else R.string.member_change_failed,
            Snackbar.LENGTH_LONG).show()
    }

    private fun confirmRemoval(uid: String, name: String) {
        var deleteIngredients = false
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(getString(if (uid == vm.currentMemberId) R.string.leave_kitchen_confirm else R.string.kick_member_confirm, name))
            .setSingleChoiceItems(arrayOf(getString(R.string.keep_member_items), getString(R.string.delete_member_items)), 0) { _, which ->
                deleteIngredients = which == 1
            }
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.confirm) { _, _ ->
                vm.removeMember(kitchenId, uid, deleteIngredients, ::memberResult)
            }
            .show()
    }

    override fun onMenu(row: UiRow, anchor: View) {
        if (!vm.canDeleteKitchen(kitchenId) || kitchenId in vm.changingMembers.value) return
        val member = vm.members.find { it.id == row.id && it.role == "Member" } ?: return
        PopupMenu(requireContext(), anchor).apply {
            menu.add(0, 1, 0, R.string.kick_member)
            menu.add(0, 2, 1, R.string.transfer_ownership)
            setOnMenuItemClickListener {
                if (it.itemId == 1) confirmRemoval(member.id, member.name)
                else MaterialAlertDialogBuilder(requireContext())
                    .setTitle(R.string.transfer_ownership)
                    .setMessage(getString(R.string.transfer_ownership_message, member.name))
                    .setNegativeButton(R.string.cancel, null)
                    .setPositiveButton(R.string.confirm) { _, _ ->
                        vm.transferOwnership(kitchenId, member.id, ::memberResult)
                    }.show()
                true
            }
            show()
        }
    }
}

class InventoryFragment : ScreenFragment(R.layout.fragment_inventory, showNotifications = true) {
    override fun configure() {
        title(R.string.pantry, R.string.kitchens_desc)
        b.heading.setText(R.string.my_pantry)
        b.searchLayout.isVisible = true
        b.search.setText(vm.inventoryQuery)

        b.search.doAfterTextChanged {
            vm.inventoryQuery = it.toString()
            render(vm.state.value)
        }

        filters(
            listOf(
                "All" to R.string.all,
                "Fridge" to R.string.fridge,
                "Freezer" to R.string.freezer,
                "Pantry" to R.string.storage_pantry
            ), vm.inventoryFilter
        ) {
            vm.inventoryFilter = it
            render(vm.state.value)
        }

        b.ownerFilterScroll.isVisible = true
        filters(
            listOf(
                "All" to R.string.all_owners,
                "Shared" to R.string.shared_ingredient,
                "Mine" to R.string.my_items,
                "Others" to R.string.other_members_items
            ), vm.inventoryOwnerFilter, b.ownerFilters
        ) {
            vm.inventoryOwnerFilter = it
            render(vm.state.value)
        }

        action(R.string.add_ingredient) {
            go(R.id.ingredientFormFragment)
        }

        FragmentInventoryBinding.bind(requireView()).fab.setOnClickListener {
            go(R.id.ingredientFormFragment)
        }
    }

    override fun render(state: PantryState) {
        val list = vm.inventory()
        rows.submitList(list.map { ingredientRow(it) })

        empty(
            list.isEmpty(),
            if (state.current.ingredients.isEmpty()) R.string.empty_pantry else R.string.empty_search
        )
    }

    override fun onRow(row: UiRow) = editIngredient(row.id)
}

class RecipeFragment : ScreenFragment(R.layout.fragment_recipe, showNotifications = true) {
    private val preferences get() = requireContext().getSharedPreferences("recipe_exclusions", Context.MODE_PRIVATE)
    private var owner: String? = null
    private var exclusions = emptyList<String>()

    private fun loadExclusions() {
        owner = vm.currentMemberId
        exclusions = parseExclusions(preferences.getString(owner, "").orEmpty())
        b.exclusionInput.text?.clear()
        showExclusions()
    }

    private fun showExclusions() {
        b.exclusionChips.removeAllViews()
        exclusions.forEach { name ->
            b.exclusionChips.addView(Chip(requireContext()).apply {
                text = name
                isCloseIconVisible = true
                closeIconContentDescription = getString(R.string.remove_exclusion, name)
                setOnCloseIconClickListener { saveExclusions(exclusions - name) }
            })
        }
    }

    private fun saveExclusions(names: List<String>) {
        if (owner != vm.currentMemberId) return loadExclusions()
        if (names == exclusions) return
        exclusions = names
        preferences.edit().putString(owner, names.joinToString("\n")).apply()
        vm.resetSuggestions()
        showExclusions()
    }

    private fun applyExclusions(): Boolean {
        if (owner != vm.currentMemberId) {
            loadExclusions()
            return false
        }
        val names = parseExclusions(exclusions.joinToString("\n") + "\n" + b.exclusionInput.text)
        if (!names.validExclusions()) {
            b.exclusionLayout.error = getString(R.string.exclusion_limit)
            return false
        }
        saveExclusions(names)
        b.exclusionInput.text?.clear()
        return true
    }

    private fun requestRecipes() {
        if (applyExclusions()) vm.generate(exclusions)
    }

    override fun onResume() {
        super.onResume()
        vm.refreshRecipeMatches()
    }

    override fun configure() {
        title(R.string.recipe_title, R.string.recipe_desc)

        b.feature.isVisible = true
        b.recipeOptions.isVisible = true
        loadExclusions()
        b.exclusionLayout.setEndIconOnClickListener { applyExclusions() }
        b.exclusionInput.doAfterTextChanged { b.exclusionLayout.error = null }
        b.exclusionInput.setOnEditorActionListener { _, action, _ ->
            if (action != android.view.inputmethod.EditorInfo.IME_ACTION_DONE) false
            else !applyExclusions()
        }
        b.allowExtraIngredients.isSaveEnabled = false
        b.allowExtraIngredients.isChecked = vm.recipeAllowExtras
        b.allowExtraIngredients.setOnCheckedChangeListener { _, checked ->
            vm.setRecipeOptions(checked)
        }
        b.featureTitle.setText(R.string.recipe_intro)
        b.featureAction.setText(R.string.generate)
        b.featureAction.setOnClickListener { requestRecipes() }
        b.retry.setOnClickListener { if (vm.showSavedRecipes) vm.retrySavedRecipes() else requestRecipes() }
        secondary(R.string.cancel_recipe_generation) { vm.cancelRecipeGeneration() }
        filters(listOf("Suggestions" to R.string.recipe_suggestions, "Saved" to R.string.saved_recipes),
            if (vm.showSavedRecipes) "Saved" else "Suggestions") {
            vm.showSavedRecipes = it == "Saved"
            renderRecipes(vm.recipes.value)
        }
        observe { vm.savedRecipes.collect { renderRecipes(vm.recipes.value) } }
        observe { vm.savedError.collect { renderRecipes(vm.recipes.value) } }

        observe { vm.recipes.collect {
            renderRecipes(it)
        }}
    }

    override fun render(state: PantryState) {
        if (owner != vm.currentMemberId) loadExclusions()
        b.featureBody.text = getString(
            R.string.available_summary,
            vm.recipeIngredients().size)
        b.featureAction.setText(R.string.generate)
        renderRecipes(vm.recipes.value)
    }

    private fun renderRecipes(state: RecipeState) {
        b.primary.isVisible = false
        b.feature.isVisible = !vm.showSavedRecipes
        b.section.isVisible = true
        b.section.setText(if (vm.showSavedRecipes) R.string.saved_recipes else R.string.recipe_suggestions)
        if (vm.showSavedRecipes) {
            b.loading.isVisible = false
            b.secondary.isVisible = false
            b.retry.isVisible = vm.savedError.value
            val saved = vm.savedRecipes.value
            b.status.isVisible = vm.savedError.value || saved.isEmpty()
            b.status.setText(if (vm.savedError.value) R.string.saved_recipes_error else R.string.no_saved_recipes)
            rows.submitList(saved.map { recipeRow(it.recipe.assess(vm.recipeIngredients())) })
            return
        }
        b.loading.isVisible = state is RecipeState.Loading
        b.secondary.isVisible = state is RecipeState.Loading && vm.isGeneratingRecipes
        val busy = state is RecipeState.Loading || vm.inventoryState.value != DataLoadState.Ready
        b.featureAction.isEnabled = !busy
        b.allowExtraIngredients.isEnabled = !busy
        b.exclusionLayout.isEnabled = !busy
        for (i in 0 until b.exclusionChips.childCount) b.exclusionChips.getChildAt(i).isEnabled = !busy

        b.retry.isVisible = state is RecipeState.Error

        b.status.isVisible = state !is RecipeState.Success && state !is RecipeState.Initial

        b.status.setText(
            when (state) {
                RecipeState.Initial -> R.string.recipe_desc
                RecipeState.Loading -> if (vm.inventoryState.value == DataLoadState.Loading) R.string.loading else R.string.generating
                RecipeState.Empty -> R.string.empty_recipe
                RecipeState.NoMatches -> R.string.no_matching_recipes
                is RecipeState.Error -> when (state.reason) {
                    RecipeFailure.SETUP -> R.string.recipe_setup_error
                    RecipeFailure.QUOTA -> R.string.recipe_quota_error
                    RecipeFailure.NETWORK -> R.string.recipe_network_error
                    RecipeFailure.TIMEOUT -> R.string.recipe_timeout_error
                    RecipeFailure.RESPONSE -> R.string.recipe_response_error
                    RecipeFailure.AUTH -> R.string.recipe_auth_error
                    RecipeFailure.INVENTORY -> R.string.recipe_inventory_error
                    RecipeFailure.GENERAL -> R.string.recipe_error
                }
                else -> R.string.done
            }
        )

        if (state is RecipeState.Error && !state.diagnostic.isNullOrBlank()) {
            b.status.append("\n\n${state.diagnostic}")
        }
        if (state is RecipeState.Success && state.suggestions.size < 3) {
            b.status.isVisible = true
            b.status.setText(R.string.recipe_fewer_results)
        }
        rows.submitList(if (state is RecipeState.Success) state.suggestions.map(::recipeRow) else emptyList())
    }

    private fun recipeRow(suggestion: com.pantrymate.data.model.RecipeSuggestion): UiRow {
        val recipe = suggestion.recipe
        return UiRow(recipe.id, recipe.name.foodTitle(),
            if (recipe.snapshot != null) recipeSummary(recipe) else getString(R.string.recipe_meta, recipe.minutes, recipe.servings) + "\n" + recipe.description,
            when {
                suggestion.stale -> getString(R.string.recipe_pantry_changed)
                suggestion.readyToCook -> getString(R.string.recipe_match_ready, suggestion.matchPercent)
                suggestion.needsReview -> getString(R.string.recipe_match_review, suggestion.matchPercent,
                    suggestion.missing.size, suggestion.toReview.size)
                else -> getString(R.string.recipe_match, suggestion.matchPercent, suggestion.missing.size)
            },
            RowKind.RECIPE, R.drawable.ic_meal,
            if (suggestion.readyToCook) R.color.primary else R.color.warning)
    }

    override fun onRow(row: UiRow) =
        go(R.id.recipeDetailFragment, Bundle().apply {
            putString("recipeId", row.id)
        })
}

class RecipeDetailFragment : ScreenFragment(R.layout.fragment_recipe_detail) {
    override fun configure() {
        back()
        b.hero.isVisible = true
        observe { vm.shoppingState.collect { render(vm.state.value) } }
        observe { vm.savedRecipes.collect { render(vm.state.value) } }
    }

    override fun render(state: PantryState) {
        val recipe = vm.recipe(arguments?.getString("recipeId"))

        if (recipe == null) {
            rows.submitList(emptyList())
            b.primary.isVisible = false
            b.details.isVisible = false
            b.secondary.isVisible = false
            empty(true, R.string.recipe_not_available)
            return
        }

        secondary(if (vm.isRecipeSaved(recipe.id)) R.string.unsave_recipe else R.string.save_recipe) {
            b.secondary.isEnabled = false
            vm.toggleSavedRecipe(recipe) { success ->
                if (view != null) {
                    b.secondary.isEnabled = true
                    if (!success) Toast.makeText(requireContext(), R.string.error_title, Toast.LENGTH_LONG).show()
                    render(vm.state.value)
                }
            }
        }
        b.heading.text = recipe.name.foodTitle()
        b.subtitle.text = if (recipe.snapshot != null) recipeSummary(recipe) else recipe.description + "\n" + getString(
            R.string.recipe_meta,
            recipe.minutes,
            recipe.servings
        )

        val stock = vm.recipeIngredients()
        val assessment = recipe.assess(stock)
        val missing = assessment.missing
        val available = assessment.availableForRecipe()

        fun row(it: RecipeIngredient, available: Boolean) = UiRow(
            "${if (available) "available" else "missing"}-${it.stockName}-${it.unit}",
            if (it.pantryName != null && !it.pantryName.equals(it.name, true)) "${it.name.foodTitle()} (${it.pantryName.foodTitle()})" else it.name.foodTitle(),
            getString(R.string.recipe_quantity, number(it.quantity), it.unit),
            getString(if (available) R.string.available_mark else R.string.missing_mark),
            RowKind.RECIPE_INGREDIENT,
            if (available) R.drawable.ic_check else R.drawable.ic_shopping,
            if (available) R.color.primary else R.color.warning
        )

        val result = mutableListOf<UiRow>()
        recipe.wasteReductionTip?.let { tip ->
            result += UiRow("waste-tip", getString(R.string.waste_reduction_tip), tip, kind = RowKind.HEADER)
        }
        if (assessment.stale) {
            result += UiRow("stale", getString(R.string.refresh_recipe),
                recipe.ingredients.joinToString(", ") { it.name.foodTitle() }, kind = RowKind.HEADER)
        }
        val toReview = assessment.toReview
        if (toReview.isNotEmpty()) {
            result += UiRow("review", getString(R.string.review_recipe), kind = RowKind.HEADER)
            result += toReview.mapIndexed { index, item ->
                val required = if (item.quantity > 0 && item.unit.isNotBlank() && item.unit != "unknown")
                    getString(R.string.recipe_required, number(item.quantity), item.unit)
                else getString(R.string.recipe_unknown_amount)
                val inStock = stock.filter {
                    it.name.trim().equals(item.stockName, true) || it.name.trim().equals(item.name, true)
                }.joinToString(" + ") { getString(R.string.recipe_quantity, number(it.quantity), it.unit) }
                UiRow(
                    "review-$index-${item.name}", item.name.foodTitle(), required,
                    if (inStock.isBlank()) getString(R.string.recipe_check_amount)
                    else getString(R.string.recipe_in_stock, inStock),
                    RowKind.RECIPE_INGREDIENT, R.drawable.ic_warning, R.color.warning
                )
            }
        }
        if (available.isNotEmpty()) result += UiRow("available", getString(R.string.available), kind = RowKind.HEADER)
        result += available.map { row(it, true) }
        if (missing.isNotEmpty()) result += UiRow(
            "missing",
            getString(R.string.missing),
            kind = RowKind.HEADER
        )
        result += missing.map { row(it, false) }

        rows.submitList(result)
        b.details.isVisible = true
        b.details.text =
            getString(R.string.instructions) + "\n\n" + recipe.steps.mapIndexed { i, step -> "${i + 1}. $step" }
                .joinToString("\n\n")

        fun addConfirmed() {
            vm.addMissing(recipe) { success ->
                if (view == null) return@addMissing
                if (!success) return@addMissing shoppingResult(false)
                Snackbar.make(b.root, R.string.added_missing, Snackbar.LENGTH_LONG)
                    .setAction(R.string.shopping) { mainTab(R.id.shoppingFragment) }.show()
            }
        }
        action(R.string.add_missing) {
            if (recipe.requiresConfirmation || assessment.needsReview) {
                MaterialAlertDialogBuilder(requireContext())
                    .setMessage(R.string.confirm_recipe)
                    .setNegativeButton(android.R.string.cancel, null)
                    .setPositiveButton(android.R.string.ok) { _, _ -> addConfirmed() }.show()
            } else addConfirmed()
        }
        b.primary.isVisible = vm.allowsExtras(recipe.id)
        b.primary.isEnabled = missing.isNotEmpty() && vm.inventoryState.value == DataLoadState.Ready &&
            vm.shoppingState.value == DataLoadState.Ready
        if (!vm.allowsExtras(recipe.id) && missing.isNotEmpty()) empty(true, R.string.recipe_pantry_changed)
        else b.status.isVisible = false
    }
}

class ShoppingFragment : ScreenFragment(R.layout.fragment_shopping, showNotifications = true) {
    override fun configure() {
        title(R.string.shopping_title, R.string.shopping_help)
        b.feature.isVisible = true
        b.featureTitle.setText(R.string.progress_title)
        b.featureAction.isVisible = false
        b.progress.isVisible = true

        filters(
            listOf(
                "All" to R.string.all,
                "To Buy" to R.string.to_buy,
                "My Items" to R.string.my_items,
                "Purchased" to R.string.purchased
            ), vm.shoppingFilter
        ) {
            vm.shoppingFilter = it
            render(vm.state.value)
        }

        action(R.string.add) {
            ShoppingItemBottomSheet().show(
                parentFragmentManager,
                "shoppingItem"
            )
        }

        FragmentShoppingBinding.bind(requireView()).fab.setOnClickListener {
            ShoppingItemBottomSheet().show(
                parentFragmentManager,
                "shoppingItem"
            )
        }
    }

    override fun render(state: PantryState) {
        val all = state.current.shopping
        val purchased = all.count { it.purchased }

        b.featureBody.text = getString(R.string.shopping_summary, purchased, all.size)
        b.progress.progress = if (all.isEmpty()) 0 else purchased * 100 / all.size

        val list = vm.shopping()
        empty(list.isEmpty(), R.string.empty_shopping)

        rows.submitList(list.map { item ->
            val assigned =
                item.assigned?.let { id -> if (id == vm.currentMemberId) state.displayName else state.kitchen.members[id]?.name }

            val assignment = assigned?.let {
                getString(R.string.assigned_to, it)
            } ?: getString(R.string.unassigned)

            UiRow(
                item.id,
                item.name.foodTitle(),
                getString(
                    R.string.recipe_quantity,
                    number(item.quantity),
                    item.unit
                ) + " · " + assignment,
                getString(if (item.purchased) R.string.purchased else R.string.to_buy) +
                    if (item.pantryIngredientId != null) " · " + getString(R.string.added_to_pantry) else "",
                RowKind.SHOPPING,
                R.drawable.ic_shopping,
                purchased = item.purchased
            )
        })
    }

    private fun addToPantry(item: com.pantrymate.data.model.ShoppingItem) {
        go(R.id.ingredientFormFragment, Bundle().apply {
            putString("kitchenId", vm.state.value.selected)
            putString("shoppingId", item.id)
            putString("shoppingName", item.name)
            putDouble("shoppingQuantity", item.quantity)
            putString("shoppingUnit", item.unit)
        })
    }

    override fun onToggle(row: UiRow) {
        val item = vm.state.value.current.shopping.find { it.id == row.id } ?: return
        if (item.purchased) vm.togglePurchased(row.id) { success ->
            shoppingResult(success)
            if (!success && view != null) rows.notifyDataSetChanged()
        }
        else addToPantry(item)
    }
    override fun onRow(row: UiRow) {
        ShoppingItemBottomSheet().apply {
            arguments = Bundle().apply { putString("shoppingId", row.id) }
        }.show(parentFragmentManager, "shoppingItem")
    }

    override fun onMenu(row: UiRow, anchor: View) {
        val item = vm.state.value.current.shopping.find { it.id == row.id } ?: return
        val popup = PopupMenu(requireContext(), anchor)

        if (item.assigned == null || item.assigned == vm.currentMemberId) popup.menu.add(
            0,
            1,
            0,
            if (item.assigned == vm.currentMemberId) R.string.unclaim else R.string.claim
        )

        if (item.pantryIngredientId == null) popup.menu.add(0, 5, 0, R.string.add_to_pantry)
        popup.menu.add(0, 2, 1,
            if (item.purchased) R.string.undo_purchased else R.string.mark_purchased
        )
        popup.menu.add(0, 3, 2, R.string.edit)
        popup.menu.add(0, 4, 3, R.string.delete)

        popup.setOnMenuItemClickListener {
            when (it.itemId) {
                1 -> vm.claim(row.id, ::shoppingResult)
                2 -> onToggle(row)
                5 -> addToPantry(item)
                3 -> onRow(row)
                4 -> MaterialAlertDialogBuilder(requireContext())
                    .setTitle(R.string.delete_title).setMessage(item.name)
                    .setNegativeButton(R.string.cancel, null)
                    .setPositiveButton(R.string.delete) { _, _ ->
                        vm.deleteShopping(row.id, ::shoppingResult)
                    }.show()
            }

            true
        }

        popup.show()
    }
}

class NotificationFragment : ScreenFragment(R.layout.fragment_notification) {
    override fun configure() {
        back()
        title(R.string.notifications, R.string.alert_sections)
        secondary(R.string.enable_expiry_reminders) {
            (requireActivity() as MainActivity).enableExpiryReminders()
        }
    }

    override fun onResume() {
        super.onResume()
        if (vm.inventoryState.value == DataLoadState.Ready) render(vm.state.value)
    }

    override fun render(state: PantryState) {
        b.secondary.isVisible = !ExpiryNotifications.canNotify(requireContext())
        val alerts = state.current.ingredients.expiryAlerts(vm.currentMemberId)
        val list = mutableListOf<UiRow>()
        val expired = alerts.filter { it.days < 0 }
        val soon = alerts.filter { it.days >= 0 }
        if (expired.isNotEmpty()) {
            list += UiRow(
                "expired",
                getString(R.string.expired),
                kind = RowKind.HEADER
            )

            list += expired.map {
                ingredientRow(it, RowKind.NOTIFICATION)
            }
        }
        if (soon.isNotEmpty()) {
            list += UiRow(
                "soon",
                getString(R.string.soon),
                kind = RowKind.HEADER
            )

            list += soon.map { ingredientRow(it, RowKind.NOTIFICATION) }
        }
        rows.submitList(list)
        empty(alerts.isEmpty(), R.string.empty_notifications)
    }

    override fun onRow(row: UiRow) {
        if (row.kind != RowKind.HEADER) editIngredient(row.id)
    }
}
