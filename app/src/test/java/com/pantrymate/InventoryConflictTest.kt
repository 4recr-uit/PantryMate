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
class InventoryConflictTest {
    private val milk = Ingredient("milk", "Milk", 1.0, "L", "Fridge", today() + DAY)
    private val eggs = Ingredient("eggs", "Eggs", 6.0, "pcs", "Fridge", today() + DAY)
    private val inventory = Inventory("inventory", "kitchen", listOf(milk, eggs))

    @Test fun editingIncrementsOnlyThatIngredientsRevision() {
        val result = inventory.save(milk.copy(quantity = 2.0), milk)
        assertEquals(1L, result.ingredients.first().revision)
        assertEquals(eggs, result.ingredients.last())
    }

    @Test fun staleSaveFailsAndCarriesLatestServerSnapshot() {
        val updated = inventory.save(milk.copy(quantity = 2.0), milk)
        val conflict = assertThrows(IngredientConflictException::class.java) {
            updated.save(milk.copy(name = "My edit"), milk)
        }
        assertEquals(updated.ingredients.first(), conflict.latest)
    }

    @Test fun editingDifferentIngredientsDoesNotConflict() {
        val result = inventory.save(milk.copy(quantity = 2.0), milk)
            .save(eggs.copy(quantity = 12.0), eggs)
        assertEquals(listOf(1L, 1L), result.ingredients.map { it.revision })
    }

    @Test fun deletedIngredientCannotBeResurrectedByOldForm() {
        val deleted = inventory.remove(milk)
        val conflict = assertThrows(IngredientConflictException::class.java) {
            deleted.save(milk.copy(quantity = 2.0), milk)
        }
        assertNull(conflict.latest)
        val created = deleted.save(milk.copy(id = "new-milk"))
        assertEquals(0L, created.ingredients.last().revision)
    }

    @Test fun staleDeleteCannotRemoveAnotherMembersEdit() {
        val updated = inventory.save(milk.copy(quantity = 2.0), milk)
        assertThrows(IngredientConflictException::class.java) { updated.remove(milk) }
        val latest = updated.ingredients.first()
        assertEquals(listOf(eggs), updated.remove(latest).ingredients)
    }

    @Test fun createCannotOverwriteAnExistingId() {
        assertThrows(IngredientConflictException::class.java) {
            inventory.save(milk.copy(quantity = 99.0))
        }
    }

    @Test fun legacyWriterChangesAreDetectedEvenWithoutRevisionIncrement() {
        val legacyChanged = inventory.copy(ingredients = listOf(milk.copy(quantity = 2.0), eggs))
        assertThrows(IngredientConflictException::class.java) {
            legacyChanged.save(milk.copy(name = "My edit"), milk)
        }
        assertThrows(IngredientConflictException::class.java) { legacyChanged.remove(milk) }
    }

    @Test fun loadingLatestAllowsEditingAgain() {
        val changed = inventory.save(milk.copy(quantity = 2.0), milk)
        val latest = changed.ingredients.first()
        val result = changed.save(latest.copy(name = "My edit"), latest).ingredients.first()
        assertEquals(2L, result.revision)
        assertEquals("My edit", result.name)
        assertEquals(2.0, result.quantity, 0.0)
    }

    @Test fun ownershipChangesIncrementRevisionAndRejectStaleSaveOrDelete() {
        val changed = inventory.save(milk.copy(assigned = "member"), milk)
        val latest = changed.ingredients.first()
        assertEquals("member", latest.assigned)
        assertEquals(1L, latest.revision)
        assertThrows(IngredientConflictException::class.java) {
            changed.save(milk.copy(quantity = 2.0), milk)
        }
        assertThrows(IngredientConflictException::class.java) { changed.remove(milk) }
        val shared = changed.save(latest.copy(assigned = null), latest).ingredients.first()
        assertNull(shared.assigned)
        assertEquals(2L, shared.revision)
    }
    @Test fun demoViewModelReportsConflictAndKeepsStoredData() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val store = ViewModelStore()
        try {
            val vm = PantryViewModel()
            store.put("pantry", vm)
            vm.demo()
            runCurrent()
            val original = vm.state.value.current.ingredients.first()
            var result: IngredientWriteResult? = null
            vm.save(original.copy(quantity = 999.0), original) { result = it }
            runCurrent()
            assertEquals(IngredientWriteResult.Success, result)
            vm.save(original.copy(name = "stale"), original) { result = it }
            runCurrent()
            assertTrue(result is IngredientWriteResult.Conflict)
            vm.deleteIngredient(original) { result = it }
            runCurrent()
            assertTrue(result is IngredientWriteResult.Conflict)
            assertEquals(999.0, vm.state.value.current.ingredients.first().quantity, 0.0)
            vm.deleteIngredient(vm.state.value.current.ingredients.first()) { result = it }
            runCurrent()
            assertEquals(IngredientWriteResult.Success, result)
            assertFalse(vm.state.value.current.ingredients.any { it.id == original.id })
        } finally {
            store.clear()
            Dispatchers.resetMain()
        }
    }
}
