package com.pantrymate.data.demo

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID

const val DAY = 86_400_000L
fun today(): Long {
    val local = java.util.Calendar.getInstance()
    return java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply {
        clear(); set(
        local.get(java.util.Calendar.YEAR),
        local.get(java.util.Calendar.MONTH),
        local.get(java.util.Calendar.DAY_OF_MONTH)
    )
    }.timeInMillis
}

fun newId(): String = UUID.randomUUID().toString()
data class Kitchen(
    val id: String,
    val name: String,
    val code: String,
    val role: String = "Owner",
    val memberCount: Int = 3
)

data class Member(val id: String, val name: String, val role: String)
data class Ingredient(
    val id: String = newId(),
    val name: String,
    val quantity: Double,
    val unit: String,
    val location: String,
    val expiry: Long
) {
    val days: Int get() = ((expiry - today()) / DAY).toInt()
}

data class ShoppingItem(
    val id: String = newId(),
    val name: String,
    val quantity: Double,
    val unit: String,
    val assigned: String? = null,
    val purchased: Boolean = false
)

data class RecipeIngredient(val name: String, val quantity: Double, val unit: String)
data class Recipe(
    val id: String,
    val name: String,
    val description: String,
    val minutes: Int,
    val servings: Int,
    val ingredients: List<RecipeIngredient>,
    val steps: List<String>
)

data class KitchenData(val ingredients: List<Ingredient>, val shopping: List<ShoppingItem>)
data class DemoState(
    val kitchens: List<Kitchen>,
    val selected: String,
    val data: Map<String, KitchenData>,
    val demo: Boolean = false,
    val displayName: String = "Alex Morgan",
    val email: String = "alex@example.com"
) {
    val kitchen: Kitchen get() = kitchens.first { it.id == selected }
    val current: KitchenData get() = data.getValue(selected)
}

/** Session-scoped mock store. Never writes to Firebase or production repositories. */
class DemoRepository {
    val members = listOf(
        Member("me", "Alex Morgan", "Owner"),
        Member("sam", "Sam Rivera", "Member"),
        Member("mia", "Mia Chen", "Member")
    )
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

    fun select(id: String) {
        if (_state.value.data.containsKey(id)) _state.value = _state.value.copy(selected = id)
    }

    fun create(name: String) {
        val kitchen = Kitchen(newId(), name.trim(), newId().take(6).uppercase(), memberCount = 1)
        _state.value = _state.value.copy(
            kitchens = _state.value.kitchens + kitchen,
            selected = kitchen.id,
            data = _state.value.data + (kitchen.id to KitchenData(emptyList(), emptyList()))
        )
    }

    fun join(code: String): Boolean {
        val kitchen = _state.value.kitchens.find { it.code.equals(code.trim(), true) }
            ?: return false; select(kitchen.id); return true
    }

    private fun update(transform: (KitchenData) -> KitchenData) {
        val s = _state.value; _state.value =
            s.copy(data = s.data + (s.selected to transform(s.current)))
    }

    fun saveIngredient(item: Ingredient) =
        update { it.copy(ingredients = it.ingredients.filterNot { old -> old.id == item.id } + item) }

    fun deleteIngredient(id: String) =
        update { it.copy(ingredients = it.ingredients.filterNot { old -> old.id == id }) }

    fun saveShopping(item: ShoppingItem) =
        update { it.copy(shopping = it.shopping.filterNot { old -> old.id == item.id } + item) }

    fun deleteShopping(id: String) =
        update { it.copy(shopping = it.shopping.filterNot { old -> old.id == id }) }

    fun addMissing(recipe: Recipe) = update { data ->
        val missing = missing(
            recipe,
            data.ingredients
        ).filterNot { ingredient ->
            data.shopping.any {
                it.name.equals(
                    ingredient.name,
                    true
                ) && !it.purchased
            }
        }
        data.copy(shopping = data.shopping + missing.map {
            ShoppingItem(
                name = it.name,
                quantity = it.quantity,
                unit = it.unit
            )
        })
    }

    fun missing(recipe: Recipe, stock: List<Ingredient>): List<RecipeIngredient> =
        recipe.ingredients.filter { required ->
            stock.none {
                it.name.equals(
                    required.name,
                    true
                ) && it.days >= 0 && it.unit == required.unit && it.quantity >= required.quantity
            }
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
                Kitchen("maple", "Maple Street Kitchen", "MAPLE6"),
                Kitchen("loft", "The Sunday Loft", "LOFT24", "Member")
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
