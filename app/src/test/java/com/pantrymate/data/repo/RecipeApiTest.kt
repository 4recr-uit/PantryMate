package com.pantrymate.data.repo

import com.google.gson.JsonParser
import com.pantrymate.data.model.*
import com.pantrymate.ui.foodTitle
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.*
import org.junit.Test

class RecipeApiTest {
    @Test fun unknownQuantityWithUsableStockIsAvailable() {
        val stock = listOf(Ingredient(name = "Lemon", quantity = 1.0, unit = "pcs", expiry = today() + DAY))
        val item = IngredientDto("Juice of 1 lemon", null, "unknown", null, "unknown_quantity", null, "lemon")
        val dto = RecipeDto("lemon", "Salad", null, listOf(item), listOf("Mix"), null, null, null)
        val recipe = SuggestResponse(true, listOf(dto)).toRecipes(stock).single()
        val result = recipe.assess(stock)
        assertTrue(result.readyToCook)
        assertEquals(100, result.matchPercent)
        assertTrue(result.toReview.isEmpty())
        assertEquals("Juice of 1 lemon", result.availableForRecipe().single().name)
        val expired = stock.map { it.copy(expiry = today() - DAY) }
        assertFalse(recipe.copy(snapshot = expired.recipeSnapshot()).assess(expired).readyToCook)
    }

    @Test fun saltMassCanSatisfyVolumeButInsufficientSaltStaysMissing() {
        fun assess(grams: Double): RecipeSuggestion {
            val stock = listOf(Ingredient(name = "Salt", quantity = grams, unit = "g", expiry = today() + DAY))
            val item = IngredientDto("Salt", 2.5, "ml", null, "incompatible_unit", null)
            val dto = RecipeDto("salt", "Salad", null, listOf(item), listOf("Mix"), null, null, null)
            return SuggestResponse(true, listOf(dto)).toRecipes(stock).single().assess(stock)
        }
        assertTrue(assess(200.0).readyToCook)
        val short = assess(1.2)
        assertFalse(short.readyToCook)
        assertFalse(short.needsReview)
        assertEquals(1.5, short.missing.single().quantity, 1e-9)
    }

    @Test fun saltInSpoonsOverridesBackendMissingUsingStock() {
        fun assess(grams: Double, unit: String, amount: Double): RecipeSuggestion {
            val stock = listOf(Ingredient(name = "Salt", quantity = grams, unit = "g", expiry = today() + DAY))
            val item = IngredientDto("Salt", amount, unit, amount, "missing", 0.0)
            val dto = RecipeDto("spoons", "Soup", null, listOf(item), listOf("Mix"), null, null, null)
            return SuggestResponse(true, listOf(dto)).toRecipes(stock).single().assess(stock)
        }
        assertTrue(assess(200.0, "tsp", 3.0).readyToCook)
        assertTrue(assess(200.0, "tablespoon", 3.0).readyToCook)
        assertEquals(2.0, assess(6.0, "tsp", 3.0).missing.single().quantity, 1e-9)
        assertTrue(assess(200.0, "pinch", 1.0).readyToCook)
        assertFalse(assess(0.0, "pinch", 1.0).readyToCook)
        assertFalse(assess(0.0, "tsp", 3.0).readyToCook)
    }

    @Test fun keepsAllValidUniqueRecipesBeyondThree() {
        val item = IngredientDto("Egg", 1.0, "piece", 0.0, "sufficient", 6.0)
        val recipes = (1..12).map { id ->
            RecipeDto("recipe$id", "Dish $id", null, listOf(item), listOf("Cook"), null, null, null)
        }
        val invalid = recipes.first().copy(sourceRecipeId = "invalid", steps = emptyList())
        val result = SuggestResponse(true, recipes + recipes.first() + invalid).toRecipes(emptyList())
        assertEquals(12, result.size)
        assertEquals((1..12).map { "api_recipe$it" }, result.map { it.id })
    }

    @Test fun sendsVietnameseLanguageToBackend() {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setBody("""{"success":true,"recipes":[]}"""))
            val stock = listOf(Ingredient(name = "Trứng", quantity = 1.0, unit = "pcs", expiry = today() + DAY))
            runBlocking { AiRecipeRepo(server.url("/").toString()).generate(stock, emptyList(), "vi") }
            val body = JsonParser.parseString(server.takeRequest().body.readUtf8()).asJsonObject
            assertEquals("vi", body["language"].asString)
        }
    }

    @Test fun exclusionListRespectsBackendLimits() {
        assertTrue(parseExclusions(" , ; ").isEmpty())
        assertTrue(List(100) { "item$it" }.validExclusions())
        assertFalse(List(101) { "item$it" }.validExclusions())
        assertFalse(listOf("a".repeat(101)).validExclusions())
    }

    @Test fun potatoCountCannotConfirmWeightAndDoesNotHideAvailableItems() {
        val stock = listOf(Ingredient(name = "Potato", quantity = 5.0, unit = "pcs", expiry = today() + DAY * 11))
        val potato = IngredientDto("khoai tây", 1000.0, "g", null, "incompatible_unit", null, "potato")
        val eggs = IngredientDto("trứng", 8.0, "piece", 8.0, "missing", 0.0)
        val dto = RecipeDto("omelette", "Omelette", null, listOf(potato, eggs), listOf("Mix"), null, null, null)
        fun assess(recipe: RecipeDto) = SuggestResponse(true, listOf(recipe)).toRecipes(stock).single().assess(stock)
        val result = assess(dto)
        assertEquals("potato", result.toReview.single().stockName)
        assertEquals(1000.0, result.toReview.single().quantity, 0.0)
        assertEquals(8.0, result.missing.single().quantity, 0.0)
        assertTrue(result.availableForRecipe().isEmpty())
        val enough = eggs.copy(status = "sufficient", missingQuantity = 0.0, availableQuantity = 8.0)
        assertEquals("trứng", assess(dto.copy(ingredients = listOf(potato, enough))).availableForRecipe().single().name)
    }

    @Test fun reviewKeepsMatchAndCardOmitsAttribution() {
        val ready = IngredientDto("Potato", 1.0, "piece", 0.0, "sufficient", 1.0)
        val unknown = IngredientDto("Salt", null, null, null, "unknown_quantity", null)
        val dto = RecipeDto("r4", "Beans", "Summary", listOf(ready) + List(5) { unknown },
            listOf("Mix"), "Reason", "https://en.wikibooks.org/wiki/Cookbook:Beans", "CC-BY-SA-4.0")
        val recipe = SuggestResponse(true, listOf(dto)).toRecipes(emptyList()).single()
        val match = recipe.assess(emptyList())
        assertTrue(match.needsReview)
        assertFalse(match.stale)
        assertEquals(17, match.matchPercent)
        assertEquals("Summary", recipe.cardDescription)
        assertEquals("Reason", recipe.aiReason)
        val fallback = SuggestResponse(true, listOf(dto.copy(aiReason = " Summary ")))
            .toRecipes(emptyList()).single()
        assertNull(fallback.aiReason)
        assertEquals("Đậu Hà Lan", " đậu Hà Lan".foodTitle())
        assertTrue(recipe.description.contains("CC-BY-SA-4.0"))
    }

    @Test fun sendsInventoryAndKeepsServerShortage() {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setBody("""
                {"success":true,"recipes":[{"sourceRecipeId":"r1","name":"Bánh",
                "steps":["Trộn"],"ingredients":[{"name":"Trứng gà","unit":"piece",
                "requiredQuantity":5,"availableQuantity":3,"missingQuantity":2,"status":"insufficient"}]}]}
            """.trimIndent()))
            val repo = AiRecipeRepo(server.url("/").toString())
            val stock = listOf(Ingredient(name = "Trứng", quantity = 3.0, unit = "pcs", expiry = today() + DAY * 2))
            val exclusions = parseExclusions(" Milk, milk; Peanuts, ,\nsoy sauce ")
            val recipe = runBlocking { repo.generate(stock, exclusions, "en").single() }
            val request = server.takeRequest()
            assertEquals("POST", request.method)
            assertEquals("/api/recipes/suggest", request.path)
            val body = JsonParser.parseString(request.body.readUtf8()).asJsonObject
            assertTrue(body["useAI"].asBoolean)
            assertEquals(12, body["limit"].asInt)
            assertEquals("en", body["language"].asString)
            assertEquals(listOf("Milk", "Peanuts", "soy sauce"),
                body["excludedIngredients"].asJsonArray.map { it.asString })
            val item = body["ingredients"].asJsonArray.single().asJsonObject
            assertEquals("Trứng", item["name"].asString)
            assertEquals("piece", item["unit"].asString)
            assertEquals(2, item["daysUntilExpiry"].asInt)

            assertEquals(2.0, recipe.assess(stock).missing.single().quantity, 0.0)
            assertTrue(recipe.assess(emptyList()).needsReview)
        }
    }

    @Test fun incompatibleUnitsKeepServerMatchWithoutInventingShortages() {
        val stock = listOf(Ingredient(name = "Cà chua", quantity = 3.0, unit = "pcs", expiry = today() + DAY * 12))
        val tomato = IngredientDto("cà chua", 300.0, "g", null, "incompatible_unit", null)
        val oil = IngredientDto("dầu ô liu", 30.0, "ml", 30.0, "missing", 0.0)
        val dto = RecipeDto("r3", "Tortilla", null, listOf(tomato, oil), listOf("Mix"), null, null, null)
        val recipes = SuggestResponse(true, listOf(dto)).toRecipes(stock)
        val result = recipes.suggest(stock).single()
        assertTrue(result.needsReview)
        assertFalse(result.readyToCook)
        assertEquals("dầu ô liu", result.missing.single().name)
        assertTrue(recipes.suggest(emptyList()).isEmpty())
    }

    @Test fun unknownQuantityCannotBeAddedOrMarkedReady() {
        val item = IngredientDto("Muối", null, null, null, "unknown_quantity", null)
        val dto = RecipeDto("r2", "Soup", null, listOf(item), listOf("Mix"), null, null, null)
        val result = SuggestResponse(true, listOf(dto)).toRecipes(emptyList()).single().assess(emptyList())
        assertTrue(result.needsReview)
        assertFalse(result.readyToCook)
        assertTrue(result.missing.isEmpty())
    }
}
