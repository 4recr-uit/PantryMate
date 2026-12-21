package com.pantrymate.ui

import android.os.Bundle
import android.view.View
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.google.android.material.snackbar.Snackbar
import com.pantrymate.R
import com.pantrymate.data.repo.PantryState
import com.pantrymate.data.model.Ingredient
import com.pantrymate.databinding.ContentScreenBinding
import com.pantrymate.viewmodel.PantryViewModel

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
