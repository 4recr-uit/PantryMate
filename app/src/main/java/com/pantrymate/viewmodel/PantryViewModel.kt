package com.pantrymate.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pantrymate.data.demo.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.yield
import kotlin.coroutines.cancellation.CancellationException

sealed interface RecipeState {
    data object Initial : RecipeState
    data object Loading : RecipeState
    data class Success(val recipes: List<Recipe>) : RecipeState
    data object Empty : RecipeState
    data object Error : RecipeState
}
sealed interface DataLoadState {
    data object Loading : DataLoadState
    data object Ready : DataLoadState
    data object Error : DataLoadState
}
class PantryViewModel : ViewModel() {
    private val repository = DemoRepository()
    val state = repository.state
    val members get() = repository.members.take(state.value.kitchen.memberCount).map { member ->
        member.copy(role = when {
            member.id=="me" -> state.value.kitchen.role
            member.id=="sam" && state.value.kitchen.role=="Member" -> "Owner"
            else -> "Member"
        })
    }
    var inventoryQuery = ""
    var inventoryFilter = "All"
    var shoppingFilter = "All"
    private val _recipes = MutableStateFlow<RecipeState>(RecipeState.Initial)
    val recipes = _recipes.asStateFlow()
    private val _loadState = MutableStateFlow<DataLoadState>(DataLoadState.Loading)
    val loadState = _loadState.asStateFlow()

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            _loadState.value=DataLoadState.Loading
            try {
                yield()
                state.value.current
                _loadState.value = DataLoadState.Ready
            }
            catch(e: CancellationException) {
                throw e
            }
            catch(_: Exception) {
                _loadState.value=DataLoadState.Error
            }
        }
    }

    private var accountId: String? = null

    fun demo(name: String = "Alex Morgan", email: String = "alex@example.com") {
        if (!state.value.demo) clearSession()
        repository.demo(true)
        repository.profile(name,email)
    }

    private fun clearSession() {
        accountId = null
        repository.reset()
        inventoryQuery = ""
        inventoryFilter = "All"
        shoppingFilter = "All"
        _recipes.value = RecipeState.Initial
    }

    fun endDemo() { clearSession() }

    fun authenticated(name: String, email: String, uid: String = email) {
        if (accountId != uid || state.value.demo) clearSession()
        accountId = uid
        repository.demo(false)
        repository.profile(name, email)
    }
    fun selectKitchen(id: String) {
        repository.select(id)
        _recipes.value = RecipeState.Initial
        inventoryQuery = ""
        inventoryFilter = "All"
        shoppingFilter = "All"
    }

    fun createKitchen(name: String) {
        repository.create(name)
        _recipes.value = RecipeState.Initial
    }

    fun joinKitchen(code: String): Boolean = repository.join(code).also {
        if(it) _recipes.value=RecipeState.Initial
    }

    fun inventory(): List<Ingredient> = state.value.current.ingredients.filter {
        (inventoryFilter == "All" || it.location == inventoryFilter) &&
                it.name.contains(inventoryQuery,true) }.sortedBy { it.expiry }
    fun shopping(): List<ShoppingItem> = state.value.current.shopping.filter {
        when(shoppingFilter) {
            "To Buy" -> !it.purchased
            "My Items" -> it.assigned == "me"
            "Purchased" -> it.purchased
            else -> true
        }}.sortedBy { it.purchased }
    fun save(item: Ingredient) = repository.saveIngredient(item)
    fun save(item: ShoppingItem) = repository.saveShopping(item)
    fun deleteIngredient(id: String) = repository.deleteIngredient(id)
    fun deleteShopping(id: String) = repository.deleteShopping(id)
    fun togglePurchased(id: String) {
        state.value.current.shopping.find { it.id==id }?.let { save(it.copy(purchased = !it.purchased)) }
    }

    fun claim(id: String) {
        state.value.current.shopping.find { it.id==id }?.let { save(it.copy(assigned = if(it.assigned == "me") null else "me")) } }
    fun recipe(id: String?) = DemoRepository.recipes.find { it.id == id }
    fun missing(recipe: Recipe) = repository.missing(recipe,state.value.current.ingredients)
    fun addMissing(recipe: Recipe) = repository.addMissing(recipe)
    fun generate() {
        if(_recipes.value is RecipeState.Loading) return
        viewModelScope.launch {
            _recipes.value = RecipeState.Loading
            try { yield(); _recipes.value = if(state.value.current.ingredients.none { it.days>=0 }) RecipeState.Empty else RecipeState.Success(DemoRepository.recipes) }
            catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (_: Exception) { _recipes.value = RecipeState.Error }
        }
    }
}
