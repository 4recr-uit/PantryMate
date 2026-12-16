package com.pantrymate.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pantrymate.data.demo.*
import com.pantrymate.data.model.Ingredient
import com.pantrymate.data.model.Recipe
import com.pantrymate.data.model.ShoppingItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.yield
import kotlin.coroutines.cancellation.CancellationException

import com.pantrymate.data.repo.KitchenRepo
import com.pantrymate.data.model.Kitchen

class PantryViewModel(private val remote: KitchenRepo = KitchenRepo()) : ViewModel() {
    private var refreshJob: kotlinx.coroutines.Job? = null
    private var session = 0
    private val repository = DemoRepository()
    val state = repository.state
    val members get() = if (!state.value.demo) state.value.kitchen.members.values.map {
        if (it.id == accountId) it.copy(id = "me", role = state.value.kitchen.role) else it
    } else repository.members.take(state.value.kitchen.memberCount).map { member ->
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
        refreshJob?.cancel()
        refreshJob = viewModelScope.launch {
            _loadState.value=DataLoadState.Loading
            try {
                yield()
                accountId?.let { repository.replaceKitchens(remote.listKitchens(it)) }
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
        session++
        refreshJob?.cancel()
        _loadState.value = DataLoadState.Ready
        accountId = null
        repository.reset()
        inventoryQuery = ""
        inventoryFilter = "All"
        shoppingFilter = "All"
        _recipes.value = RecipeState.Initial
    }

    fun endDemo() { clearSession() }

    fun authenticated(name: String, email: String, uid: String = email) {
        val changed = accountId != uid || state.value.demo
        if (changed) {
            clearSession()
            repository.replaceKitchens(emptyList())
        }
        accountId = uid
        repository.demo(false)
        repository.profile(name, email)
        if (changed) refresh()
    }
    fun selectKitchen(id: String) {
        repository.select(id)
        _recipes.value = RecipeState.Initial
        inventoryQuery = ""
        inventoryFilter = "All"
        shoppingFilter = "All"
    }

    fun createKitchen(name: String, done: (Boolean?) -> Unit = {}) {
        if (state.value.demo) {
            repository.create(name)
            selectKitchen(state.value.selected)
            done(true)
        } else changeKitchen(done) { remote.createKitchen(it, name) }
    }

    fun joinKitchen(code: String, done: (Boolean?) -> Unit) {
        if (state.value.demo) {
            val joined = repository.join(code)
            if (joined) selectKitchen(state.value.selected)
            done(joined)
        } else changeKitchen(done) { remote.joinKitchen(it, code) }
    }

    // false indicates an invalid code, null a failed request.
    private fun changeKitchen(done: (Boolean?) -> Unit, request: suspend (String) -> Kitchen?) {
        val uid = accountId ?: return done(null)
        val started = session
        viewModelScope.launch {
            val kitchen = try {
                request(uid)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                if (session == started) done(null)
                return@launch
            }
            if (session != started) return@launch
            if (kitchen != null) {
                refreshJob?.cancel()
                repository.replaceKitchens(state.value.kitchens.filterNot { it.id == kitchen.id } + kitchen, kitchen.id)
                selectKitchen(kitchen.id)
                refresh()
            }
            done(kitchen != null)
        }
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
