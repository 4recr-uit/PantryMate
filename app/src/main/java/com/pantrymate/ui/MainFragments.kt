package com.pantrymate.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import android.os.Bundle
import android.view.View
import androidx.appcompat.widget.PopupMenu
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
import com.pantrymate.data.model.Ingredient
import com.pantrymate.data.model.assess
import com.pantrymate.data.model.RecipeIngredient
import com.pantrymate.data.model.RecipeFailure
import com.pantrymate.data.model.expiryAlerts
import com.pantrymate.notifications.ExpiryNotifications
import com.pantrymate.MainActivity
import com.pantrymate.databinding.ContentScreenBinding
import com.pantrymate.viewmodel.PantryViewModel
import com.pantrymate.viewmodel.RecipeState

internal fun String.foodTitle() = trim().replaceFirstChar { it.titlecase() }

internal fun recipeSummary(recipe: com.pantrymate.data.model.Recipe) =
    listOfNotNull(
        recipe.cardDescription.takeIf { it.isNotBlank() },
        recipe.aiReason
    ).joinToString("\n\n")

abstract class ScreenFragment(layout: Int) : Fragment(layout) {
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
        b.toolbar.menu.findItem(R.id.notifications).isVisible = false

        b.toolbar.setOnMenuItemClickListener {
            when (it.itemId) {
                R.id.account -> AccountBottomSheet().show(
                    parentFragmentManager,
                    "account"
                )

                R.id.notifications -> go(R.id.notificationFragment)
                R.id.kitchenListFragment -> resetTo(R.id.kitchenListFragment)
            }

            true
        }

        configure()
        b.toolbar.isVisible = false
        b.eyebrow.isVisible = false
        observe {
            vm.state.collect {
                b.eyebrow.setText(R.string.shared_kitchen_label)
                render(it)
                b.toolbar.title = it.kitchen.name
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
    protected open fun onMenu(row: UiRow, anchor: View) = showIngredientMenu(vm, row)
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

    protected fun ingredientRow(item: Ingredient, kind: RowKind = RowKind.INGREDIENT) =
        toIngredientRow(vm, item, kind)

    protected fun editIngredient(id: String) = openIngredient(vm, id)

    override fun onDestroyView() {
        b.list.adapter = null
        reference = null
        super.onDestroyView()
    }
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
                com.pantrymate.Language.role(it.role),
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
