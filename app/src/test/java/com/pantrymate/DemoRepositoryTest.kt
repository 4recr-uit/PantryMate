package com.pantrymate

import com.pantrymate.data.demo.*
import com.pantrymate.data.model.Recipe
import com.pantrymate.data.model.RecipeIngredient
import org.junit.Assert.*
import org.junit.Test

class DemoRepositoryTest {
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
