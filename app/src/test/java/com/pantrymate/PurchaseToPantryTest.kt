package com.pantrymate

import androidx.lifecycle.ViewModelStore
import com.pantrymate.data.model.*
import com.pantrymate.viewmodel.PantryViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.*
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PurchaseToPantryTest {
    private val item = ShoppingItem("bread", "Bread", 2.0, "pcs", "member")
    private val ingredient = Ingredient("shopping-bread", "Bread", 2.0, "pcs", "Pantry", today() + DAY)
    private fun data(source: ShoppingItem = item) = KitchenData(emptyList(), listOf(source))

    @Test fun transferAddsIngredientAndRemovesShoppingItem() {
        val result = data().addPurchase(item, ingredient)
        assertEquals(listOf(ingredient), result.ingredients)
        assertTrue(result.shopping.isEmpty())
    }

    @Test fun alreadyPurchasedItemsCanBeTransferred() {
        val purchased = item.copy(purchased = true)
        assertEquals(ingredient, data(purchased).addPurchase(purchased, ingredient).ingredients.single())
    }

    @Test fun repeatedOrConcurrentTransferDoesNotDuplicateOrOverwriteIngredient() {
        val first = data().addPurchase(item, ingredient)
        assertEquals(first, first.addPurchase(item, ingredient.copy(quantity = 99.0)))
        val consumed = first.copy(ingredients = emptyList())
        assertThrows(IllegalStateException::class.java) { consumed.addPurchase(item, ingredient) }
    }

    @Test fun deletedShoppingItemCannotBeTransferred() {
        assertThrows(IllegalStateException::class.java) {
            KitchenData(emptyList(), emptyList()).addPurchase(item, ingredient)
        }
    }

    @Test fun staleQuantityCannotBeTransferred() {
        val current = data(item.copy(quantity = 3.0))
        assertThrows(IllegalStateException::class.java) { current.addPurchase(item, ingredient) }
        assertTrue(current.ingredients.isEmpty())
        assertNull(current.shopping.single().pantryIngredientId)
    }

    @Test fun invalidIngredientDoesNotMarkItemPurchased() {
        val current = data()
        assertThrows(IllegalArgumentException::class.java) {
            current.addPurchase(item, ingredient.copy(quantity = Double.NaN))
        }
        assertFalse(current.shopping.single().purchased)
    }

    @Test fun existingIngredientIsNotOverwrittenAndSeparateExpiryLotsAreKept() {
        val other = ingredient.copy(id = "old-lot", expiry = today())
        val result = data().copy(ingredients = listOf(other)).addPurchase(item, ingredient)
        assertEquals(listOf(other, ingredient), result.ingredients)
        assertThrows(IllegalStateException::class.java) {
            data().copy(ingredients = listOf(ingredient)).addPurchase(item, ingredient)
        }
    }

    @Test fun legacyTransferredItemIsRemovedWithoutAddingItAgain() {
        val legacy = item.copy(purchased = true, pantryIngredientId = ingredient.id)
        val result = data(legacy).addPurchase(item, ingredient)
        assertTrue(result.ingredients.isEmpty())
        assertTrue(result.shopping.isEmpty())
    }
    @Test fun pantryOwnershipIsChosenSeparatelyFromShoppingBuyer() {
        val shared = data().addPurchase(item, ingredient)
        assertNull(shared.ingredients.single().assigned)
        val personal = data().addPurchase(item, ingredient.copy(assigned = "owner"))
        assertEquals("owner", personal.ingredients.single().assigned)
        assertTrue(personal.shopping.isEmpty())
    }
    @Test fun demoUsesSameTransferLogicAndBlocksWrongKitchen() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val store = ViewModelStore()
        try {
            val vm = PantryViewModel()
            store.put("pantry", vm)
            vm.demo()
            runCurrent()
            val source = vm.state.value.current.shopping.first()
            val count = vm.state.value.current.ingredients.size
            var success: Boolean? = null
            vm.addPurchase("wrong-kitchen", source, ingredient) { success = it }
            runCurrent()
            assertEquals(false, success)
            assertEquals(count, vm.state.value.current.ingredients.size)
            vm.addPurchase("maple", source, ingredient) { success = it }
            runCurrent()
            assertEquals(true, success)
            assertEquals(count + 1, vm.state.value.current.ingredients.size)
            vm.addPurchase("maple", source, ingredient) { success = it }
            runCurrent()
            assertEquals(count + 1, vm.state.value.current.ingredients.size)
        } finally {
            store.clear()
            Dispatchers.resetMain()
        }
    }
}
