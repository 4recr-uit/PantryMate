package com.pantrymate.ui

import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.core.view.isVisible
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import com.pantrymate.R
import com.pantrymate.data.model.assess
import com.pantrymate.data.model.RecipeIngredient
import com.pantrymate.databinding.FragmentRecipeDetailBinding
import com.pantrymate.databinding.ItemRecipeStepBinding
import com.pantrymate.viewmodel.DataLoadState
import kotlinx.coroutines.flow.combine

class RecipeDetailFragment : BindingFragment<FragmentRecipeDetailBinding>(FragmentRecipeDetailBinding::inflate) {
    private val b get() = binding
    private val rows = RecipeDetailAdapter()
    private var shownSteps: List<String>? = null
    private var confirmation: AlertDialog? = null
    private var saving = false
    private var adding = false

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        b.list.layoutManager = LinearLayoutManager(requireContext())
        b.list.adapter = rows
        b.retry.setOnClickListener { vm.loadInventory() }
        b.jump.setOnClickListener {
            val rect = android.graphics.Rect()
            b.details.getDrawingRect(rect)
            b.scroll.offsetDescendantRectToMyCoords(b.details, rect)
            b.scroll.smoothScrollTo(0, rect.top)
        }
        observe {
            combine(vm.state, vm.inventoryState, vm.shoppingState, vm.savedRecipes) { _, _, _, _ -> Unit }
                .collect { render() }
        }
    }

    private fun render() {
        val recipe = vm.recipe(arguments?.getString("recipeId"))

        if (recipe == null) {
            rows.submitList(emptyList())
            b.primary.isVisible = false
            b.details.isVisible = false
            b.secondary.isVisible = false
            b.loading.isVisible = false
            b.retry.isVisible = false
            b.heading.setText(R.string.recipe_title)
            b.subtitle.isVisible = false
            b.meta.isVisible = false
            b.match.isVisible = false
            b.jump.isVisible = false
            b.attribution.isVisible = false
            empty(true, R.string.recipe_not_available)
            return
        }

        b.secondary.isVisible = true
        b.secondary.setText(if (vm.isRecipeSaved(recipe.id)) R.string.unsave_recipe else R.string.save_recipe)
        b.secondary.isEnabled = !saving
        b.secondary.setOnClickListener {
            saving = true
            b.secondary.isEnabled = false
            vm.toggleSavedRecipe(recipe) { success ->
                saving = false
                if (view != null) {
                    b.secondary.isEnabled = true
                    if (!success) Toast.makeText(requireContext(), R.string.error_title, Toast.LENGTH_LONG).show()
                    render()
                }
            }
        }
        b.heading.text = recipe.name.foodTitle()
        b.subtitle.text = if (recipe.snapshot != null) recipeSummary(recipe) else recipe.description
        b.subtitle.isVisible = b.subtitle.text.isNotBlank()
        b.match.isVisible = true
        b.jump.isVisible = true

        val stock = vm.recipeIngredients()
        val assessment = recipe.assess(stock)
        val missing = assessment.missing
        val available = assessment.availableForRecipe()

        fun row(it: RecipeIngredient, available: Boolean) = UiRow(
            "${if (available) "available" else "missing"}-${it.stockName}-${it.unit}",
            if (it.pantryName != null && !it.pantryName.equals(it.name, true)) "${it.name.foodTitle()} (${it.pantryName.foodTitle()})" else it.name.foodTitle(),
            if (it.quantity > 0) recipeAmount(it.quantity, it.unit)
            else getString(R.string.available_mark),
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
                    getString(R.string.recipe_required, recipeAmountNumber(item.quantity, item.unit), recipeAmountUnit(item.quantity, item.unit))
                else getString(R.string.recipe_unknown_amount)
                val inStock = stock.filter {
                    it.name.trim().equals(item.stockName, true) || it.name.trim().equals(item.name, true)
                }.joinToString(" + ") { recipeAmount(it.quantity, it.unit) }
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
        showSteps(recipe.steps)
        b.meta.isVisible = recipe.minutes > 0 && recipe.servings > 0
        b.meta.text = getString(R.string.recipe_meta, recipe.minutes, recipe.servings)
        b.match.text = when {
            assessment.stale -> getString(R.string.refresh_recipe)
            assessment.needsReview -> getString(R.string.review_recipe)
            assessment.readyToCook -> getString(R.string.recipe_ready)
            else -> getString(R.string.recipe_match, assessment.matchPercent, missing.size)
        }
        b.match.setTextColor(androidx.core.content.ContextCompat.getColor(requireContext(),
            if (assessment.readyToCook) R.color.primary else R.color.warning_text))
        b.attribution.text = if (recipe.snapshot != null) recipe.description.lineSequence().filter {
            val line = it.trim()
            line.startsWith("https://") || line.startsWith("http://") || line.startsWith("CC-BY")
        }.joinToString("\n") else ""
        b.attribution.isVisible = b.attribution.text.isNotBlank()

        fun addConfirmed() {
            if (adding) return
            adding = true
            b.primary.isEnabled = false
            vm.addMissing(recipe) { success ->
                adding = false
                if (view == null) return@addMissing
                render()
                if (!success) {
                    Snackbar.make(b.root, R.string.error_title, Snackbar.LENGTH_LONG).show()
                    return@addMissing
                }
                Snackbar.make(b.root, R.string.added_missing, Snackbar.LENGTH_LONG)
                    .setAction(R.string.shopping) { mainTab(R.id.shoppingFragment) }.show()
            }
        }
        b.primary.setOnClickListener {
            if (recipe.requiresConfirmation || assessment.needsReview) {
                if (confirmation?.isShowing == true) return@setOnClickListener
                confirmation = MaterialAlertDialogBuilder(requireContext())
                    .setMessage(R.string.confirm_recipe)
                    .setNegativeButton(android.R.string.cancel, null)
                    .setPositiveButton(android.R.string.ok) { _, _ -> addConfirmed() }.show()
            } else addConfirmed()
        }
        b.primary.isVisible = vm.allowsExtras(recipe.id)
        b.primary.isEnabled = !adding && missing.isNotEmpty() && vm.inventoryState.value == DataLoadState.Ready &&
            vm.shoppingState.value == DataLoadState.Ready
        if (!vm.allowsExtras(recipe.id) && missing.isNotEmpty()) empty(true, R.string.recipe_pantry_changed)
        else b.status.isVisible = false
        val load = vm.inventoryState.value
        b.loading.isVisible = load == DataLoadState.Loading
        b.retry.isVisible = load == DataLoadState.Error
        b.list.isVisible = load == DataLoadState.Ready
        if (load != DataLoadState.Ready) empty(true, if (load == DataLoadState.Loading) R.string.loading else R.string.recipe_inventory_error)
    }

    // Small metric volumes are easier to read as kitchen spoon measures.
    private fun usesTeaspoon(quantity: Double, unit: String) =
        unit.trim().equals("ml", true) && quantity > 0 && quantity <= 15

    private fun recipeAmountNumber(quantity: Double, unit: String) =
        number(if (usesTeaspoon(quantity, unit)) quantity / 5 else quantity)

    private fun recipeAmountUnit(quantity: Double, unit: String) =
        recipeUnit(if (usesTeaspoon(quantity, unit)) "tsp" else unit)

    private fun recipeAmount(quantity: Double, unit: String) =
        getString(R.string.recipe_quantity, recipeAmountNumber(quantity, unit), recipeAmountUnit(quantity, unit))

    private fun recipeUnit(unit: String): String = when (unit.trim().lowercase()) {
        "pinch", "pinches" -> getString(R.string.recipe_unit_pinch)
        "bunch", "bunches" -> getString(R.string.recipe_unit_bunch)
        "piece", "pieces", "pc", "pcs" -> getString(R.string.recipe_unit_piece)
        "tsp", "teaspoon", "teaspoons" -> getString(R.string.recipe_unit_teaspoon)
        "tbsp", "tablespoon", "tablespoons" -> getString(R.string.recipe_unit_tablespoon)
        else -> unit
    }

    private fun showSteps(steps: List<String>) {
        if (shownSteps == steps) return
        shownSteps = steps
        b.steps.removeAllViews()
        steps.forEachIndexed { index, text ->
            val step = ItemRecipeStepBinding.inflate(layoutInflater, b.steps, false)
            step.number.text = (index + 1).toString()
            step.instruction.text = text
            b.steps.addView(step.root)
        }
    }

    private fun empty(show: Boolean, label: Int) {
        b.status.isVisible = show
        b.status.setText(label)
    }

    override fun dismissTransientUi() {
        confirmation?.dismiss()
        confirmation = null
    }

    override fun onDestroyView() {
        dismissTransientUi()
        shownSteps = null
        b.list.adapter = null
        super.onDestroyView()
    }

}
