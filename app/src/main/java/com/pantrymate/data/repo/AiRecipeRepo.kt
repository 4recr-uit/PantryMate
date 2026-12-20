package com.pantrymate.data.repo

import com.google.gson.JsonParseException
import com.pantrymate.BuildConfig
import com.pantrymate.data.model.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import retrofit2.HttpException
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.Body
import retrofit2.http.POST
import java.io.IOException
import java.net.SocketTimeoutException
import java.util.concurrent.TimeUnit


class RecipeGenerationException(val reason: RecipeFailure, val diagnostic: String? = null) : Exception()

internal data class StockDto(val name: String, val quantity: Double, val unit: String, val daysUntilExpiry: Int)
internal data class SuggestRequest(
    val ingredients: List<StockDto>,
    val useAI: Boolean,
    val language: String
)
internal data class SuggestResponse(val success: Boolean, val recipes: List<RecipeDto?>?)
internal data class IngredientDto(
    val name: String?, val requiredQuantity: Double?, val unit: String?,
    val missingQuantity: Double?, val status: String?, val availableQuantity: Double?,
    val canonicalName: String? = null
)
internal data class RecipeDto(
    val sourceRecipeId: String?, val name: String?, val description: String?,
    val ingredients: List<IngredientDto?>?, val steps: List<String?>?,
    val aiReason: String?, val sourceUrl: String?, val license: String?, val requiresConfirmation: Boolean = false
)

internal interface RecipeApi {
    @POST("api/recipes/suggest")
    suspend fun suggest(@Body request: SuggestRequest): SuggestResponse
}

internal fun recipeApi(url: String): RecipeApi = Retrofit.Builder()
    .baseUrl(url)
    .client(OkHttpClient.Builder()
        .followRedirects(false)
        .readTimeout(120, TimeUnit.SECONDS)
        .build())
    .addConverterFactory(GsonConverterFactory.create())
    .build().create(RecipeApi::class.java)

class AiRecipeRepo(private val baseUrl: String = BuildConfig.PANTRY_API_URL) {
    private val api by lazy {
        try {
            recipeApi(baseUrl)
        } catch (e: IllegalArgumentException) {
            throw RecipeGenerationException(RecipeFailure.SETUP, "Check PANTRY_API_URL")
        }
    }

    suspend fun generate(stock: List<Ingredient>) = withContext(Dispatchers.IO) {
        if (stock.size !in 1..100) throw RecipeGenerationException(RecipeFailure.INVENTORY, "Expected 1–100 ingredients.")
        // Android enforces the per-host HTTP policy for each build variant.
        val request = SuggestRequest(stock.map {
            val unit = it.unit.trim()
            val apiUnit = when (unit.lowercase()) {
                "pcs", "pc" -> "piece"
                else -> unit
            }
            StockDto(it.name.trim(), it.quantity, apiUnit, it.days)
        }, useAI = true, language = "en")
        try {
            api.suggest(request).toRecipes(stock)
        } catch (e: HttpException) {
            val reason = when (e.code()) {
                401, 403 -> RecipeFailure.AUTH
                404, 503 -> RecipeFailure.SETUP
                408, 504 -> RecipeFailure.TIMEOUT
                422 -> RecipeFailure.INVENTORY
                429 -> RecipeFailure.QUOTA
                else -> RecipeFailure.GENERAL
            }
            throw RecipeGenerationException(reason, "HTTP ${e.code()}")
        } catch (e: SocketTimeoutException) {
            throw RecipeGenerationException(RecipeFailure.TIMEOUT)
        } catch (e: JsonParseException) {
            throw RecipeGenerationException(RecipeFailure.RESPONSE)
        } catch (e: IOException) {
            throw RecipeGenerationException(RecipeFailure.NETWORK)
        }
    }
}

internal fun SuggestResponse.toRecipes(stock: List<Ingredient>): List<Recipe> {
    if (!success || recipes == null) throw RecipeGenerationException(RecipeFailure.RESPONSE)
    val snapshot = stock.recipeSnapshot()
    val valid = recipes.filterNotNull().mapNotNull { dto ->
        val id = dto.sourceRecipeId?.takeIf { it.isNotBlank() && '/' !in it } ?: return@mapNotNull null
        val steps = dto.steps.orEmpty().filterNotNull().filter { it.isNotBlank() }
        if (dto.name.isNullOrBlank() || steps.isEmpty() || dto.ingredients.isNullOrEmpty()) return@mapNotNull null
        val items = dto.ingredients.map { item ->
            if (item == null || item.name.isNullOrBlank()) return@mapNotNull null
            val required = item.requiredQuantity?.takeIf { it.isFinite() && it > 0 }
            val missing = item.missingQuantity?.takeIf { required != null && it in 0.0..required }
            val review = required == null || missing == null || item.unit.isNullOrBlank() ||
                item.status !in setOf("sufficient", "missing", "insufficient") ||
                (item.status == "sufficient") != (missing == 0.0)
            RecipeIngredient(item.name, required ?: 0.0, item.unit.orEmpty(),
                pantryName = if (review) item.canonicalName else null,
                apiMissing = missing, review = review)
        }
        val reason = dto.aiReason?.trim()?.takeIf { it.isNotEmpty() && it != dto.description?.trim() }
        val description = listOfNotNull(dto.description, dto.sourceUrl, dto.license)
            .filter { it.isNotBlank() }.joinToString("\n")
        Recipe("api_$id", dto.name, description, 0, 0, items, steps, snapshot, dto.requiresConfirmation, reason)
    }.distinctBy { it.id }.take(3)
    if (recipes.isNotEmpty() && valid.isEmpty()) throw RecipeGenerationException(RecipeFailure.RESPONSE)
    return valid
}
