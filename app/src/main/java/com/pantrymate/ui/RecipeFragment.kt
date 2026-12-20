package com.pantrymate.ui

import android.content.Context
import android.os.Bundle
import android.view.View
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.chip.Chip
import com.pantrymate.R
import com.pantrymate.data.model.RecipeFailure
import com.pantrymate.data.model.assess
import com.pantrymate.data.repo.parseExclusions
import com.pantrymate.data.repo.validExclusions
import com.pantrymate.databinding.FragmentRecipeBinding
import com.pantrymate.viewmodel.DataLoadState
import com.pantrymate.viewmodel.RecipeState

class RecipeFragment : BindingFragment<FragmentRecipeBinding>(FragmentRecipeBinding::inflate) {
    private val b get() = binding
    private val rows = RecipeListAdapter { row ->
        go(R.id.recipeDetailFragment, Bundle().apply { putString("recipeId", row.id) })
    }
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

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        b.list.layoutManager = LinearLayoutManager(requireContext())
        b.list.adapter = rows

        b.feature.isVisible = true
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
        b.featureAction.setText(R.string.generate)
        b.featureAction.setOnClickListener { requestRecipes() }
        b.retry.setOnClickListener { if (vm.showSavedRecipes) vm.retrySavedRecipes() else requestRecipes() }
        b.secondary.setOnClickListener { vm.cancelRecipeGeneration() }
        b.tabs.check(if (vm.showSavedRecipes) R.id.savedTab else R.id.suggestionsTab)
        b.tabs.setOnCheckedChangeListener { _, id ->
            vm.showSavedRecipes = id == R.id.savedTab
            renderRecipes(vm.recipes.value)
        }
        observe { vm.state.collect { render() } }
        observe { vm.savedRecipes.collect { renderRecipes(vm.recipes.value) } }
        observe { vm.savedError.collect { renderRecipes(vm.recipes.value) } }

        observe { vm.recipes.collect {
            renderRecipes(it)
        }}
    }

    private fun render() {
        if (owner != vm.currentMemberId) loadExclusions()
        b.featureBody.text = getString(
            R.string.available_summary,
            vm.recipeIngredients().size)
        b.featureAction.setText(R.string.generate)
        renderRecipes(vm.recipes.value)
    }

    private fun renderRecipes(state: RecipeState) {
        b.heading.setText(if (vm.showSavedRecipes) R.string.recipes_saved_heading else R.string.recipes_heading)
        b.subtitle.setText(if (vm.showSavedRecipes) R.string.recipes_saved_subtitle else R.string.recipes_subtitle)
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

        b.status.isVisible = state !is RecipeState.Success

        b.status.setText(
            when (state) {
                RecipeState.Initial -> R.string.recipes_start_help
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

    override fun onDestroyView() {
        b.list.adapter = null
        super.onDestroyView()
    }
}
