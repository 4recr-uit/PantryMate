package com.pantrymate.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pantrymate.data.demo.*
import com.pantrymate.data.model.Ingredient
import com.pantrymate.data.model.Inventory
import com.pantrymate.data.repo.InventoryRepo
import kotlinx.coroutines.Job
import com.pantrymate.data.model.Recipe
import com.pantrymate.data.model.ShoppingItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.yield
import kotlin.coroutines.cancellation.CancellationException

import com.pantrymate.data.repo.KitchenRepo
import com.pantrymate.data.model.Kitchen

class PantryViewModel(
    private val remote: KitchenRepo = KitchenRepo(),
    private val inventories: InventoryRepo = InventoryRepo()
) : ViewModel() {
    private var inventoryJob: Job? = null
    private var observedKitchen: String? = null
    private var inventory: Inventory? = null
    private val _inventoryState = MutableStateFlow<DataLoadState>(DataLoadState.Ready)
    val inventoryState = _inventoryState.asStateFlow()
    private var refreshJob: kotlinx.coroutines.Job? = null
    private var session = 0
    private val repository = DemoRepository()
    val state = repository.state
    fun roleIn(kitchen: Kitchen) = kitchen.members[accountId ?: "me"]?.role.orEmpty()

    val members get() = state.value.kitchen.members.values.map {
        if (it.id == accountId) it.copy(id = "me") else it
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
                accountId?.let {
                    repository.replaceKitchens(remote.listKitchens(it))
                    if (observedKitchen != state.value.selected) loadInventory()
                }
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
        repository.profile(name, email)
    }

    private fun clearSession() {
        session++
        refreshJob?.cancel()
        inventoryJob?.cancel()
        observedKitchen = null
        inventory = null
        _inventoryState.value = DataLoadState.Ready
        _loadState.value = DataLoadState.Ready
        accountId = null
        repository.reset()
        resetKitchenView()
    }

    fun endDemo() { clearSession() }

    fun authenticated(name: String, email: String, uid: String) {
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
        resetKitchenView()
        loadInventory()
    }

    fun loadInventory() {
        inventoryJob?.cancel()
        inventory = null
        val kitchenId = state.value.selected
        observedKitchen = kitchenId
        if (accountId == null || kitchenId.isBlank()) {
            _inventoryState.value = DataLoadState.Ready
            return
        }
        _inventoryState.value = DataLoadState.Loading
        inventoryJob = viewModelScope.launch {
            try {
                inventories.observe(kitchenId).collect { current ->
                    if (state.value.selected != kitchenId) return@collect
                    inventory = current
                    repository.replaceIngredients(current.ingredients)
                    _inventoryState.value = DataLoadState.Ready
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                inventory = null
                _inventoryState.value = DataLoadState.Error
            }
        }
    }

    private fun resetKitchenView() {
        _recipes.value = RecipeState.Initial
        inventoryQuery = ""
        inventoryFilter = "All"
        shoppingFilter = "All"
    }

    fun createKitchen(name: String, done: (Boolean?) -> Unit = {}) {
        if (state.value.demo) {
            repository.create(name)
            resetKitchenView()
            done(true)
        } else changeKitchen(done) { remote.createKitchen(it, name) }
    }

    fun joinKitchen(code: String, done: (Boolean?) -> Unit) {
        if (state.value.demo) {
            val joined = repository.join(code)
            if (joined) resetKitchenView()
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
                repository.replaceKitchens(state.value.kitchens.filterNot { it.id == kitchen.id } + kitchen, kitchen.id)
                resetKitchenView()
                loadInventory()
                refresh()
            }
            done(kitchen != null)
        }
    }

    fun inventory(): List<Ingredient> = state.value.current.ingredients
        .filter {
            (inventoryFilter == "All" || it.location == inventoryFilter) &&
                it.name.contains(inventoryQuery, ignoreCase = true)
        }
        .sortedBy { it.expiry }

    fun shopping(): List<ShoppingItem> = state.value.current.shopping
        .filter {
            when (shoppingFilter) {
                "To Buy" -> !it.purchased
                "My Items" -> it.assigned == "me"
                "Purchased" -> it.purchased
                else -> true
            }
        }
        .sortedBy { it.purchased }

    fun save(item: Ingredient, done: (Boolean) -> Unit) {
        if (state.value.demo) {
            repository.saveIngredient(item)
            done(true)
        } else writeInventory(done) { inventories.addIngredient(it, item) }
    }

    fun deleteIngredient(id: String, done: (Boolean) -> Unit) {
        if (state.value.demo) {
            repository.deleteIngredient(id)
            done(true)
        } else writeInventory(done) { inventories.deleteIngredient(it, id) }
    }

    private fun writeInventory(done: (Boolean) -> Unit, write: suspend (Inventory) -> Unit) {
        val target = inventory?.takeIf { it.kitchen_id == state.value.selected } ?: return done(false)
        val started = session
        viewModelScope.launch {
            val success = try {
                write(target)
                true
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                false
            }
            if (started == session && target.kitchen_id == state.value.selected) done(success)
        }
    }
    fun save(item: ShoppingItem) = repository.saveShopping(item)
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
            try {
                yield()
                _recipes.value = if (state.value.current.ingredients.any { it.days >= 0 }) {
                    RecipeState.Success(DemoRepository.recipes)
                } else RecipeState.Empty
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _recipes.value = RecipeState.Error
            }
        }
    }
}
