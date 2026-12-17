package com.pantrymate.data.demo

import com.pantrymate.data.model.DAY
import com.pantrymate.data.model.Inventory
import com.pantrymate.data.model.Ingredient
import com.pantrymate.data.model.Kitchen
import com.pantrymate.data.model.KitchenData
import com.pantrymate.data.model.KitchenMember
import com.pantrymate.data.model.Recipe
import com.pantrymate.data.model.RecipeIngredient
import com.pantrymate.data.model.ShoppingItem
import com.pantrymate.data.model.Shopping
import com.pantrymate.data.model.newId
import com.pantrymate.data.model.today
import com.pantrymate.data.model.quantityIn
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

data class DemoState(
    val kitchens: List<Kitchen>,
    val selected: String,
    val data: Map<String, KitchenData>,
    val demo: Boolean = false,
    val displayName: String = "Alex Morgan",
    val email: String = "alex@example.com"
) {
    val kitchen: Kitchen get() = kitchens.firstOrNull { it.id == selected } ?: Kitchen()
    val current: KitchenData get() = data[selected] ?: KitchenData(emptyList(), emptyList())
}

/** Session-scoped mock store. Never writes to Firebase or production repositories. */
class DemoRepository {
    private val members = listOf(
        KitchenMember("me", "Alex Morgan", "Owner"),
        KitchenMember("sam", "Sam Rivera", "Member"),
        KitchenMember("mia", "Mia Chen", "Member")
    ).associateBy { it.id }
    private val _state = MutableStateFlow(seed())
    val state = _state.asStateFlow()
    fun reset() { _state.value = seed() }
    fun profile(name: String, email: String) {
        _state.value =
            _state.value.copy(displayName = name.trim().ifBlank { email.substringBefore("@").ifBlank { "PantryMate" } }, email = email)
    }

    fun demo(enabled: Boolean) {
        _state.value = _state.value.copy(demo = enabled)
    }

    fun replaceKitchens(kitchens: List<Kitchen>, preferred: String = state.value.selected) {
        val old = state.value
        _state.value = old.copy(
            kitchens = kitchens,
            selected = kitchens.find { it.id == preferred }?.id ?: kitchens.firstOrNull()?.id.orEmpty(),
            data = kitchens.associate { it.id to (old.data[it.id] ?: KitchenData(emptyList(), emptyList())) }
        )
    }

    fun select(id: String) {
        if (_state.value.data.containsKey(id)) _state.value = _state.value.copy(selected = id)
    }

    fun removeMember(kitchenId: String, target: String, deleteIngredients: Boolean) {
        val s = state.value
        val kitchen = s.kitchens.first { it.id == kitchenId }.removeMember("me", target)
        _state.value = s.copy(
            kitchens = s.kitchens.map { if (it.id == kitchenId) kitchen else it },
            data = s.data + (kitchenId to s.data.getValue(kitchenId).removeMemberItems(target, deleteIngredients))
        )
    }

    fun transferOwnership(kitchenId: String, target: String) {
        val s = state.value
        val kitchen = s.kitchens.first { it.id == kitchenId }.transferOwnership("me", target)
        _state.value = s.copy(kitchens = s.kitchens.map { if (it.id == kitchenId) kitchen else it })
    }

    fun create(name: String) {
        val kitchen = Kitchen(newId(), name.trim(), newId().take(6).uppercase(), members = members.filterKeys { it == "me" })
        replaceKitchens(state.value.kitchens + kitchen, kitchen.id)
    }

    fun join(code: String): Boolean {
        val kitchen = _state.value.kitchens.find { it.code.equals(code.trim(), true) }
            ?: return false
        select(kitchen.id)
        return true
    }

    private fun update(transform: (KitchenData) -> KitchenData) {
        val s = _state.value; _state.value =
            s.copy(data = s.data + (s.selected to transform(s.current)))
    }

    fun addPurchase(original: ShoppingItem, ingredient: Ingredient) =
        update { it.addPurchase(original, ingredient) }

    fun replaceIngredients(items: List<Ingredient>) = update { it.copy(ingredients = items) }

    fun saveIngredient(item: Ingredient, original: Ingredient? = null) =
        update { it.copy(ingredients = Inventory(ingredients = it.ingredients).save(item, original).ingredients) }

    fun deleteIngredient(original: Ingredient) =
        update { it.copy(ingredients = Inventory(ingredients = it.ingredients).remove(original).ingredients) }

    fun consumeIngredient(original: Ingredient, amount: Double) =
        update { it.copy(ingredients = Inventory(ingredients = it.ingredients).consume(original, amount).ingredients) }
    fun replaceShopping(items: List<ShoppingItem>) = update { it.copy(shopping = items) }

    fun saveShopping(item: ShoppingItem) =
        update { it.copy(shopping = it.shopping.filterNot { old -> old.id == item.id } + item) }

    fun deleteShopping(id: String) =
        update { it.copy(shopping = it.shopping.filterNot { old -> old.id == id }) }

    fun addMissing(recipe: Recipe) = update { data ->
        val list = Shopping(items = data.shopping)
        val stock = data.ingredients.filter { it.assigned == null || it.assigned == "me" }
        data.copy(shopping = list.addMissing(missing(recipe, stock)).items)
    }

    fun missing(recipe: Recipe, stock: List<Ingredient>): List<RecipeIngredient> =
        recipe.ingredients.mapNotNull { required ->
            val available = stock.filter {
                it.name.trim().equals(required.name.trim(), true) && it.days >= 0
            }.sumOf { quantityIn(it.quantity, it.unit, required.unit) }
            val shortage = required.quantity - available
            if (shortage > 1e-9) required.copy(quantity = shortage) else null
        }

    private fun seed(): DemoState {
        fun ingredient(name: String, quantity: Double, unit: String, location: String, days: Int) =
            Ingredient(
                name = name,
                quantity = quantity,
                unit = unit,
                location = location,
                expiry = today() + days * DAY
            )

        val ingredients = listOf(
            ingredient("Baby spinach", 150.0, "g", "Fridge", 1),
            ingredient("Cherry tomatoes", 300.0, "g", "Fridge", 2),
            ingredient("Milk", 1.0, "L", "Fridge", -1),
            ingredient("Eggs", 6.0, "pcs", "Fridge", 5),
            ingredient("Greek yogurt", 400.0, "g", "Fridge", 3),
            ingredient("Chicken breast", 500.0, "g", "Freezer", 21),
            ingredient("Brown rice", 1.0, "kg", "Pantry", 90),
            ingredient("Pasta", 500.0, "g", "Pantry", 120),
            ingredient("Olive oil", 500.0, "ml", "Pantry", 180),
            ingredient("Garlic", 3.0, "pcs", "Pantry", 14),
            ingredient("Bananas", 4.0, "pcs", "Pantry", 2),
            ingredient("Frozen peas", 300.0, "g", "Freezer", 60)
        )
        val shopping = listOf(
            ShoppingItem(name = "Sourdough bread", quantity = 1.0, unit = "pcs"),
            ShoppingItem(name = "Avocados", quantity = 2.0, unit = "pcs", assigned = "me"),
            ShoppingItem(name = "Oat milk", quantity = 1.0, unit = "L", assigned = "sam"),
            ShoppingItem(
                name = "Lemons",
                quantity = 3.0,
                unit = "pcs",
                assigned = "mia",
                purchased = true
            ),
            ShoppingItem(
                name = "Parmesan",
                quantity = 100.0,
                unit = "g",
                assigned = "me",
                purchased = true
            )
        )
        return DemoState(
            listOf(
                Kitchen("maple", "Maple Street Kitchen", "MAPLE6", members),
                Kitchen("loft", "The Sunday Loft", "LOFT24", members.mapValues { (id, member) ->
                    member.copy(role = if (id == "sam") "Owner" else "Member")
                })
            ),
            "maple",
            mapOf(
                "maple" to KitchenData(ingredients, shopping),
                "loft" to KitchenData(
                    ingredients.takeLast(5).map { it.copy(id = newId()) },
                    shopping.take(2).map { it.copy(id = newId()) })
            )
        )
    }

    companion object {
        val recipes = listOf(
            Recipe(
                "pasta",
                "Garden spinach pasta",
                "A bright, comforting bowl with sweet tomatoes and tender greens.",
                20,
                2,
                listOf(
                    RecipeIngredient("Pasta", 200.0, "g"),
                    RecipeIngredient("Baby spinach", 100.0, "g"),
                    RecipeIngredient("Cherry tomatoes", 200.0, "g"),
                    RecipeIngredient("Garlic", 2.0, "pcs"),
                    RecipeIngredient("Parmesan", 40.0, "g")
                ),
                listOf(
                    "Bring a pan of salted water to a boil. Cook pasta until tender, reserving a cup of cooking water.",
                    "Warm olive oil in a skillet. Add sliced garlic and tomatoes; cook until softened.",
                    "Fold in spinach until wilted. Toss with pasta and a splash of cooking water.",
                    "Divide between bowls and finish with grated Parmesan."
                )
            ),
            Recipe(
                "rice",
                "Chicken and pea rice bowl",
                "A simple, satisfying meal with golden chicken and sweet green peas.",
                30,
                2,
                listOf(
                    RecipeIngredient("Chicken breast", 300.0, "g"),
                    RecipeIngredient("Brown rice", 0.2, "kg"),
                    RecipeIngredient("Frozen peas", 150.0, "g"),
                    RecipeIngredient("Soy sauce", 20.0, "ml")
                ),
                listOf(
                    "Thaw chicken safely in the refrigerator. Rinse rice and cook according to the package.",
                    "Dice chicken. Heat a little oil and cook until fully cooked through.",
                    "Add peas and soy sauce; stir until the peas are hot.",
                    "Serve over warm brown rice."
                )
            ),
            Recipe(
                "eggs",
                "Tomato and spinach eggs",
                "A cozy skillet breakfast that gives your greens a delicious second act.",
                15,
                2,
                listOf(
                    RecipeIngredient("Eggs", 4.0, "pcs"),
                    RecipeIngredient("Baby spinach", 80.0, "g"),
                    RecipeIngredient("Cherry tomatoes", 100.0, "g"),
                    RecipeIngredient("Sourdough bread", 2.0, "pcs")
                ),
                listOf(
                    "Halve tomatoes and warm in an oiled skillet for 3 minutes.",
                    "Add spinach and stir until just wilted.",
                    "Make four small wells and crack an egg into each. Cover and cook until whites and yolks are firm.",
                    "Season to taste and serve with toasted bread."
                )
            )
        )
    }
}
