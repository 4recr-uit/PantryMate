package com.pantrymate.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pantrymate.data.repo.SessionStore
import com.pantrymate.data.repo.PantryState
import com.pantrymate.data.model.Ingredient
import com.pantrymate.data.model.searchText
import com.pantrymate.data.model.IngredientWriteResult
import com.pantrymate.data.model.IngredientConflictException
import com.pantrymate.data.model.Inventory
import com.pantrymate.data.repo.InventoryRepo
import kotlinx.coroutines.Job
import com.pantrymate.data.model.Recipe
import com.pantrymate.data.model.suggest
import com.pantrymate.data.model.assess
import com.pantrymate.data.model.RecipeFailure
import com.pantrymate.data.repo.GeminiRecipeRepo
import com.pantrymate.data.repo.RecipeGenerationException
import com.google.firebase.auth.FirebaseAuth
import com.pantrymate.data.model.ShoppingItem
import com.pantrymate.data.model.Shopping
import com.pantrymate.data.repo.ShoppingRepo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlin.coroutines.cancellation.CancellationException

import com.pantrymate.data.repo.KitchenRepo
import com.pantrymate.data.model.Kitchen

enum class InventorySort { EXPIRY, NAME, NEWEST }

class PantryViewModel(
    private val remote: KitchenRepo = KitchenRepo(),
    private val inventories: InventoryRepo = InventoryRepo(),
    private val shoppingRepo: ShoppingRepo = ShoppingRepo(),
    private val recipeRepo: GeminiRecipeRepo = GeminiRecipeRepo()
) : ViewModel() {
    private val _changingMembers = MutableStateFlow<Set<String>>(emptySet())
    val changingMembers = _changingMembers.asStateFlow()

    fun removeMember(kitchenId: String, target: String, deleteIngredients: Boolean, done: (Boolean) -> Unit) =
        changeMembers(kitchenId, target == currentMemberId, done) { uid ->
            remote.removeMember(uid, kitchenId, target, deleteIngredients)
        }

    fun transferOwnership(kitchenId: String, target: String, done: (Boolean) -> Unit) =
        changeMembers(kitchenId, false, done) { uid ->
            remote.transferOwnership(uid, kitchenId, target)
        }

    private fun changeMembers(
        kitchenId: String, leaving: Boolean, done: (Boolean) -> Unit,
        change: suspend (String) -> Unit
    ) {
        if (kitchenId.isBlank() || kitchenId in _changingMembers.value ||
            kitchenId in _deletingKitchens.value) return done(false)
        val started = session
        val uid = currentMemberId
        _changingMembers.value += kitchenId
        viewModelScope.launch {
            val success = try {
                change(uid)
                if (started == session && leaving) {
                    val previous = state.value.selected
                    repository.replaceKitchens(state.value.kitchens.filterNot { it.id == kitchenId })
                    if (previous != state.value.selected) resetKitchenView()
                    if (observedKitchen != state.value.selected) loadKitchenData()
                }
                true
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                false
            } finally {
                if (started == session) _changingMembers.value -= kitchenId
            }
            if (started == session) done(success)
        }
    }

    private val _deletingKitchens = MutableStateFlow<Set<String>>(emptySet())
    val deletingKitchens = _deletingKitchens.asStateFlow()
    fun canDeleteKitchen(id: String) =
        state.value.kitchens.find { it.id == id }?.let { roleIn(it) == "Owner" } == true

    private var shoppingJob: Job? = null
    private val _shoppingState = MutableStateFlow<DataLoadState>(DataLoadState.Ready)
    val shoppingState = _shoppingState.asStateFlow()
    private var inventoryJob: Job? = null
    private var observedKitchen: String? = null
    private var inventory: Inventory? = null
    private val _inventoryState = MutableStateFlow<DataLoadState>(DataLoadState.Ready)
    val inventoryState = _inventoryState.asStateFlow()
    private var refreshJob: kotlinx.coroutines.Job? = null
    private var session = 0
    private val repository = SessionStore()
    val state = repository.state
    fun roleIn(kitchen: Kitchen) = kitchen.members[accountId ?: "me"]?.role.orEmpty()

    val currentMemberId get() = accountId ?: "me"
    val members get() = state.value.kitchen.members.values.toList()
    var inventoryQuery = ""
    var inventoryFilter = "All"
    var inventoryOwnerFilter = "All"
    var inventorySort = InventorySort.EXPIRY
    var shoppingFilter = "All"
    private val savedRepo = com.pantrymate.data.repo.SavedRecipeRepo()
    private var savedJob: Job? = null
    private val _savedRecipes = MutableStateFlow<List<com.pantrymate.data.repo.SavedRecipe>>(emptyList())
    val savedRecipes = _savedRecipes.asStateFlow()
    private val _savedError = MutableStateFlow(false)
    val savedError = _savedError.asStateFlow()
    private fun loadSavedRecipes() {
        savedJob?.cancel()
        _savedRecipes.value = emptyList()
        _savedError.value = false
        val uid = accountId ?: return
        val kitchenId = state.value.selected
        if (kitchenId.isBlank()) return
        val started = session
        savedJob = viewModelScope.launch {
            try {
                savedRepo.observe(uid, kitchenId).collect {
                    if (started == session && kitchenId == state.value.selected) _savedRecipes.value = it
                }
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { if (started == session && kitchenId == state.value.selected) _savedError.value = true }
        }
    }
    fun retrySavedRecipes() = loadSavedRecipes()
    fun isRecipeSaved(id: String) = savedRecipes.value.any { it.recipe.id == id }
    fun allowsExtras(id: String) = savedRecipes.value.find { it.recipe.id == id }?.allowExtras ?: recipeAllowExtras
    fun toggleSavedRecipe(recipe: Recipe, done: (Boolean) -> Unit) {
        val uid = accountId ?: return done(false)
        val kitchenId = state.value.selected
        val started = session
        val remove = isRecipeSaved(recipe.id)
        val extras = allowsExtras(recipe.id)
        viewModelScope.launch {
            val ok = try {
                if (remove) savedRepo.delete(uid, kitchenId, recipe.id)
                else savedRepo.save(uid, kitchenId, recipe, extras)
                true
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { false }
            if (started == session && kitchenId == state.value.selected) done(ok)
        }
    }
    fun canEdit(item: Ingredient) = item.assigned == null || item.assigned == currentMemberId
    private var recipeJob: Job? = null
    val isGeneratingRecipes get() = recipeJob?.isActive == true

    fun cancelRecipeGeneration() {
        recipeJob?.cancel()
        recipeJob = null
        recipeResult.value = RecipeState.Initial
    }
    var showSavedRecipes = false
    var recipeServings = 1
        private set
    var recipeAllowExtras = true
        private set
    private val recipeResult = MutableStateFlow<RecipeState>(RecipeState.Initial)
    val recipes: StateFlow<RecipeState> = combine(state, inventoryState, recipeResult) { current, load, result ->
        when {
            load == DataLoadState.Loading -> RecipeState.Loading
            load == DataLoadState.Error -> RecipeState.Error(RecipeFailure.INVENTORY)
            result is RecipeState.Success -> {
                val stock = recipeIngredients(current)
                val suggestions = result.suggestions.map { it.recipe }.suggest(stock)
                    .filter { result.allowExtras || it.readyToCook }
                when {
                    stock.isEmpty() -> RecipeState.Empty
                    suggestions.isEmpty() -> RecipeState.NoMatches
                    else -> result.copy(suggestions = suggestions)
                }
            }
            else -> result
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RecipeState.Initial)
    private val _loadState = MutableStateFlow<DataLoadState>(DataLoadState.Loading)
    val loadState = _loadState.asStateFlow()

    init {
        refresh()
    }

    fun refresh() {
        refreshJob?.cancel()
        val uid = accountId
        val started = session
        refreshJob = viewModelScope.launch {
            if (uid == null) {
                _loadState.value = DataLoadState.Ready
                return@launch
            }
            _loadState.value = DataLoadState.Loading
            try {
                remote.observeKitchens(uid).collect { kitchens ->
                    if (session != started || accountId != uid) return@collect
                    val previousKitchen = state.value.selected
                    repository.replaceKitchens(kitchens)
                    if (previousKitchen != state.value.selected) resetKitchenView()
                    if (observedKitchen != state.value.selected) loadKitchenData()
                    _loadState.value = DataLoadState.Ready
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                if (session == started && accountId == uid) {
                    _loadState.value = DataLoadState.Error
                }
            }
        }
    }
    private var accountId: String? = null


    private fun clearSession() {
        session++
        recipeServings = 1
        recipeAllowExtras = true
        _changingMembers.value = emptySet()
        _deletingKitchens.value = emptySet()
        refreshJob?.cancel()
        inventoryJob?.cancel()
        shoppingJob?.cancel()
        _shoppingState.value = DataLoadState.Ready
        observedKitchen = null
        inventory = null
        _inventoryState.value = DataLoadState.Ready
        _loadState.value = DataLoadState.Ready
        accountId = null
        repository.reset()
        resetKitchenView()
    }

    fun clearAccount() { clearSession() }

    fun authenticated(name: String, email: String, uid: String) {
        val changed = accountId != uid
        if (changed) {
            clearSession()
            repository.replaceKitchens(emptyList())
        }
        accountId = uid
        repository.profile(name, email)
        if (changed) refresh()
    }
    fun selectKitchen(id: String) {
        repository.select(id)
        resetKitchenView()
        loadKitchenData()
    }

    private fun loadKitchenData() {
        observedKitchen = state.value.selected
        loadInventory()
        loadShopping()
    }

    fun loadShopping() {
        shoppingJob?.cancel()
        val kitchenId = state.value.selected
        if (accountId == null || kitchenId.isBlank()) {
            _shoppingState.value = DataLoadState.Ready
            return
        }
        _shoppingState.value = DataLoadState.Loading
        shoppingJob = viewModelScope.launch {
            try {
                shoppingRepo.observe(kitchenId).collect { list ->
                    if (state.value.selected != kitchenId) return@collect
                    repository.replaceShopping(list.items)
                    _shoppingState.value = DataLoadState.Ready
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _shoppingState.value = DataLoadState.Error
            }
        }
    }

    fun loadInventory() {
        inventoryJob?.cancel()
        inventory = null
        val kitchenId = state.value.selected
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
        loadSavedRecipes()
        recipeJob?.cancel()
        recipeJob = null
        recipeResult.value = RecipeState.Initial
        showSavedRecipes = false
        inventoryQuery = ""
        inventoryFilter = "All"
        inventoryOwnerFilter = "All"
        inventorySort = InventorySort.EXPIRY
        shoppingFilter = "All"
    }

    fun createKitchen(name: String, done: (Boolean?) -> Unit = {}) {
        changeKitchen(done) { remote.createKitchen(it, name) }
    }

    fun joinKitchen(code: String, done: (Boolean?) -> Unit) {
        changeKitchen(done) { remote.joinKitchen(it, code) }
    }

    fun deleteKitchen(id: String, done: (Boolean) -> Unit) {
        if (!canDeleteKitchen(id) || id in _deletingKitchens.value || id in _changingMembers.value) return done(false)
        val started = session
        val uid = accountId
        _deletingKitchens.value = _deletingKitchens.value + id
        viewModelScope.launch {
            val success = try {
                remote.deleteKitchen(checkNotNull(uid), id)
                if (session == started) {
                    val previous = state.value.selected
                    repository.replaceKitchens(state.value.kitchens.filterNot { it.id == id })
                    if (previous != state.value.selected) resetKitchenView()
                    if (observedKitchen != state.value.selected) loadKitchenData()
                }
                true
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                false
            } finally {
                if (session == started) _deletingKitchens.value = _deletingKitchens.value - id
            }
            if (session == started) done(success)
        }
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
                // A listener may already have received a newer version of this kitchen.
                val current = state.value.kitchens
                val updated = if (current.any { it.id == kitchen.id }) current else current + kitchen
                repository.replaceKitchens(updated, kitchen.id)
                resetKitchenView()
                if (observedKitchen != state.value.selected) loadKitchenData()
                if (refreshJob?.isActive != true) refresh()
            }
            done(kitchen != null)
        }
    }

    fun inventory(): List<Ingredient> {
        val query = inventoryQuery.searchText()
        val items = state.value.current.ingredients
        .filter {
            (inventoryFilter == "All" || it.location == inventoryFilter) &&
                when (inventoryOwnerFilter) {
                    "Shared" -> it.assigned == null
                    "Mine" -> it.assigned == currentMemberId
                    "Others" -> it.assigned != null && it.assigned != currentMemberId
                    else -> true
                } &&
                it.name.searchText().contains(query)
        }
        return when (inventorySort) {
            InventorySort.EXPIRY -> items.sortedBy { it.expiry }
            InventorySort.NAME -> items.sortedWith(compareBy<Ingredient> { it.name.searchText() }.thenBy { it.name })
            // New ingredients are appended; editing and recording usage keep their position.
            InventorySort.NEWEST -> items.reversed()
        }
    }

    fun shopping(): List<ShoppingItem> = state.value.current.shopping
        .filter {
            when (shoppingFilter) {
                "To Buy" -> !it.purchased
                "My Items" -> it.assigned == currentMemberId
                "Purchased" -> it.purchased
                else -> true
            }
        }
        .sortedBy { it.purchased }

    fun addPurchase(kitchenId: String, original: ShoppingItem, ingredient: Ingredient, done: (Boolean) -> Unit) {
        if (kitchenId != state.value.selected || inventoryState.value != DataLoadState.Ready
            || shoppingState.value != DataLoadState.Ready) return done(false)
        val started = session
        val target = inventory
        if (target?.kitchen_id != kitchenId) return done(false)
        viewModelScope.launch {
            val success = try {
                shoppingRepo.addToPantry(checkNotNull(target), original, ingredient)
                true
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                false
            }
            if (started == session && kitchenId == state.value.selected) done(success)
        }
    }
    fun save(item: Ingredient, original: Ingredient?, done: (IngredientWriteResult) -> Unit) {
        writeInventory(done) {
            inventories.addIngredient(it, item, original)
        }
    }

    fun deleteIngredient(original: Ingredient, done: (IngredientWriteResult) -> Unit) {
        writeInventory(done) {
            inventories.deleteIngredient(it, original)
        }
    }

    fun consumeIngredient(kitchenId: String, original: Ingredient, amount: Double, done: (IngredientWriteResult) -> Unit) {
        if (kitchenId != state.value.selected) return done(IngredientWriteResult.Error)
        writeInventory(done) {
            inventories.consumeIngredient(it, original, amount)
        }
    }

    private fun writeInventory(done: (IngredientWriteResult) -> Unit, write: suspend (Inventory) -> Unit) {
        val kitchenId = state.value.selected
        val target = inventory
        if (kitchenId.isBlank() || target?.kitchen_id != kitchenId
            || inventoryState.value != DataLoadState.Ready) return done(IngredientWriteResult.Error)
        val started = session
        viewModelScope.launch {
            if (started != session || kitchenId != state.value.selected) return@launch
            val result = try {
                write(checkNotNull(target))
                IngredientWriteResult.Success
            } catch (e: CancellationException) {
                throw e
            } catch (e: IngredientConflictException) {
                IngredientWriteResult.Conflict(e.latest)
            } catch (_: Exception) {
                IngredientWriteResult.Error
            }
            if (started == session && kitchenId == state.value.selected) done(result)
        }
    }
    private fun writeShopping(done: (Boolean) -> Unit, change: (Shopping) -> Shopping) {
        val kitchenId = state.value.selected
        if (kitchenId.isBlank() || shoppingState.value != DataLoadState.Ready) return done(false)
        val started = session
        viewModelScope.launch {
            val success = try {
                checkNotNull(accountId)
                shoppingRepo.update(kitchenId, change)
                true
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                false
            }
            if (started == session && state.value.selected == kitchenId) done(success)
        }
    }

    fun save(item: ShoppingItem, original: ShoppingItem?, done: (Boolean) -> Unit) =
        writeShopping(done) { it.save(item, original) }

    fun deleteShopping(id: String, done: (Boolean) -> Unit) =
        writeShopping(done) { it.remove(id) }

    fun togglePurchased(id: String, done: (Boolean) -> Unit) =
        writeShopping(done) { list -> list.edit(id) { it.copy(purchased = !it.purchased) } }

    fun claim(id: String, done: (Boolean) -> Unit) {
        val uid = currentMemberId
        writeShopping(done) { list ->
            list.edit(id) {
                check(it.assigned == null || it.assigned == uid)
                it.copy(assigned = if (it.assigned == uid) null else uid)
            }
        }
    }
    fun recipe(id: String?) = (recipeResult.value as? RecipeState.Success)?.suggestions?.find { it.recipe.id == id }?.recipe ?: savedRecipes.value.find { it.recipe.id == id }?.recipe

    fun setRecipeOptions(servings: Int, allowExtras: Boolean) {
        require(servings in 1..12)
        if (recipeServings == servings && recipeAllowExtras == allowExtras) return
        recipeServings = servings
        recipeAllowExtras = allowExtras
        recipeJob?.cancel()
        recipeJob = null
        recipeResult.value = RecipeState.Initial
    }

    fun refreshRecipeMatches() {
        val result = recipeResult.value as? RecipeState.Success ?: return
        recipeResult.value = result.copy(suggestions = result.suggestions.map { it.recipe.assess(recipeIngredients()) })
    }
    private fun recipeIngredients(current: PantryState) = current.current.ingredients.filter {
        (it.assigned == null || it.assigned == currentMemberId) &&
            it.name.isNotBlank() && it.unit.isNotBlank() &&
            it.quantity.isFinite() && it.quantity > 0 && it.expiry > 0 && it.days >= 0
    }
    fun recipeIngredients() = recipeIngredients(state.value)
    fun missing(recipe: Recipe) = recipe.assess(recipeIngredients()).missing
    fun addMissing(recipe: Recipe, done: (Boolean) -> Unit) {
        if (!allowsExtras(recipe.id) || this.recipe(recipe.id) != recipe || inventoryState.value != DataLoadState.Ready ||
            shoppingState.value != DataLoadState.Ready) return done(false)
        val kitchenId = state.value.selected
        val started = session
        val target = inventory
        val uid = accountId
        if (target?.kitchen_id != kitchenId || uid == null) return done(false)
        viewModelScope.launch {
            val success = try {
                shoppingRepo.addRecipeMissing(checkNotNull(target), recipe, checkNotNull(uid))
                true
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                false
            }
            if (started == session && kitchenId == state.value.selected) done(success)
        }
    }

    fun generate() {
        if (recipeJob?.isActive == true) return
        if (inventoryState.value == DataLoadState.Error) { loadInventory(); return }
        if (inventoryState.value != DataLoadState.Ready) return
        val stock = recipeIngredients()
        if (stock.isEmpty()) { recipeResult.value = RecipeState.Empty; return }
        if (FirebaseAuth.getInstance().currentUser?.let { it.uid == accountId && it.isEmailVerified } != true) {
            recipeResult.value = RecipeState.Error(RecipeFailure.AUTH)
            return
        }
        val started = session
        val kitchenId = state.value.selected
        val servings = recipeServings
        val allowExtras = recipeAllowExtras
        recipeResult.value = RecipeState.Loading
        recipeJob = viewModelScope.launch {
            try {
                val generated = recipeRepo.generate(stock, servings, allowExtras)
                if (started == session && kitchenId == state.value.selected && recipeServings == servings && recipeAllowExtras == allowExtras) {
                    recipeResult.value = if (generated.isEmpty()) RecipeState.NoMatches
                        else RecipeState.Success(generated.map { it.assess(stock) }, allowExtras, servings)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (started == session && kitchenId == state.value.selected) {
                    recipeResult.value = RecipeState.Error((e as? RecipeGenerationException)?.reason ?: RecipeFailure.GENERAL,
                        (e as? RecipeGenerationException)?.diagnostic)
                }
            }
        }
    }
}
