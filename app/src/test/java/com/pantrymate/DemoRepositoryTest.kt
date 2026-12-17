package com.pantrymate

import com.pantrymate.data.demo.*
import com.pantrymate.data.model.Recipe
import com.pantrymate.data.model.RecipeIngredient
import com.pantrymate.data.model.Ingredient
import com.pantrymate.data.model.Shopping
import com.pantrymate.data.model.ShoppingItem
import com.pantrymate.data.model.today
import com.pantrymate.data.model.DAY
import org.junit.Assert.*
import org.junit.Test

class DemoRepositoryTest {
    @Test fun recipePurchaseSumsSharedAndOwnStockAndOnlyAddsShortage() {
        val repo = DemoRepository()
        val recipe = Recipe("meat", "Meat", "", 10, 1,
            listOf(RecipeIngredient("Meat", 500.0, "g")), emptyList())
        repo.replaceIngredients(listOf(
            Ingredient(name = " meat ", quantity = 0.2, unit = "kg", expiry = today()),
            Ingredient(name = "Meat", quantity = 100.0, unit = "g", expiry = today(), assigned = "me"),
            Ingredient(name = "Meat", quantity = 600.0, unit = "g", expiry = today(), assigned = "sam"),
            Ingredient(name = "Meat", quantity = 900.0, unit = "g", expiry = today() - DAY),
            Ingredient(name = "Meat", quantity = 10.0, unit = "packs", expiry = today())
        ))
        repo.replaceShopping(emptyList())
        repo.addMissing(recipe)
        val result = repo.state.value.current.shopping.single()
        assertEquals("g", result.unit)
        assertEquals(200.0, result.quantity, 1e-9)
        repo.addMissing(recipe)
        assertEquals(listOf(result), repo.state.value.current.shopping)
    }

    @Test fun missingSumsCompatibleLotsAndHandlesEnoughOrExcessStock() {
        val repo = DemoRepository()
        val recipe = Recipe("milk", "Milk", "", 10, 1,
            listOf(RecipeIngredient("Milk", 1.0, "L")), emptyList())
        val stock = listOf(
            Ingredient(name = "Milk", quantity = 0.2, unit = "L", expiry = today()),
            Ingredient(name = "MILK", quantity = 300.0, unit = "ml", expiry = today())
        )
        assertEquals(0.5, repo.missing(recipe, stock).single().quantity, 1e-9)
        assertTrue(repo.missing(recipe, stock + stock).isEmpty())
        assertTrue(repo.missing(recipe, stock + stock + stock).isEmpty())
    }

    @Test fun shoppingTopsUpPendingAmountsWithoutChangingBuyerOrPurchasedItems() {
        val first = ShoppingItem(name = "Meat", quantity = 0.05, unit = "kg", assigned = "sam")
        val second = ShoppingItem(name = " meat ", quantity = 50.0, unit = "g")
        val purchased = ShoppingItem(name = "Meat", quantity = 500.0, unit = "g", purchased = true)
        val packs = ShoppingItem(name = "Meat", quantity = 2.0, unit = "packs")
        val list = Shopping(items = listOf(first, second, purchased, packs))
        val required = listOf(RecipeIngredient("Meat", 200.0, "g"))
        val updated = list.addMissing(required)
        assertEquals(0.15, updated.items.first().quantity, 1e-9)
        assertEquals(first, updated.items.first().copy(quantity = first.quantity))
        assertEquals(listOf(second, purchased, packs), updated.items.drop(1))
        assertEquals(updated, updated.addMissing(required))
        assertEquals(updated, updated.addMissing(listOf(RecipeIngredient("Meat", 100.0, "g"))))
    }

    @Test fun editsStayInTheirKitchenAndSurviveSwitching() {
        val repo=DemoRepository()
        val original=repo.state.value.current.ingredients.first()
        repo.saveIngredient(original.copy(name="Updated spinach"), original)
        repo.select("loft")
        assertFalse(repo.state.value.current.ingredients.any { it.id==original.id })
        repo.select("maple")
        assertEquals("Updated spinach",repo.state.value.current.ingredients.first { it.id==original.id }.name)
    }
    @Test fun missingIngredientsExcludeExpiredAndInsufficientStock() {
        val repo=DemoRepository()
        val recipe=Recipe("test","Test","",10,1,listOf(RecipeIngredient("Milk",1.0,"L"),RecipeIngredient("Eggs",10.0,"pcs"),RecipeIngredient("Garlic",1.0,"pcs")),emptyList())
        assertEquals(listOf("Milk","Eggs"),repo.missing(recipe,repo.state.value.current.ingredients).map { it.name })
    }
    @Test fun recipeAdditionsAreIdempotentForUnpurchasedItems() {
        val repo=DemoRepository(); val recipe=DemoRepository.recipes.first()
        repo.addMissing(recipe)
        val first=repo.state.value.current.shopping
        repo.addMissing(recipe)
        assertEquals(first,repo.state.value.current.shopping)
        assertEquals(1,first.count { it.name=="Parmesan" && !it.purchased })
    }
    @Test fun purchaseAndAssignmentChangesPublishNewSharedState() {
        val repo=DemoRepository(); val previous=repo.state.value
        val item=previous.current.shopping.first()
        repo.saveShopping(item.copy(purchased=true,assigned="me"))
        assertEquals(previous.current.shopping.count { it.purchased }+1,repo.state.value.current.shopping.count { it.purchased })
        assertEquals("me",repo.state.value.current.shopping.first { it.id==item.id }.assigned)
        assertFalse(previous.current.shopping.first { it.id==item.id }.purchased)
    }
    @Test fun newKitchensStartEmptyAndJoinValidatesCode() {
        val repo=DemoRepository()
        assertFalse(repo.join("NOPE")); assertEquals("maple",repo.state.value.selected)
        assertTrue(repo.join(" loft24 ")); assertEquals("loft",repo.state.value.selected)
        repo.create("Weekend kitchen")
        assertEquals("Weekend kitchen",repo.state.value.kitchen.name)
        assertTrue(repo.state.value.current.ingredients.isEmpty())
        assertTrue(repo.state.value.current.shopping.isEmpty())
    }
}
