package com.pantrymate.data.repo

import com.google.firebase.firestore.FirebaseFirestore
import com.pantrymate.data.model.*
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

data class SavedRecipe(val recipe: Recipe, val allowExtras: Boolean)

class SavedRecipeRepo {
    private fun collection(uid: String, kitchenId: String) = FirebaseFirestore.getInstance()
        .collection("users").document(uid).collection("recipeKitchens").document(kitchenId).collection("recipes")

    fun observe(uid: String, kitchenId: String) = callbackFlow {
        val listener = collection(uid, kitchenId).addSnapshotListener { snapshot, error ->
            if (error != null) { close(error); return@addSnapshotListener }
            try {
                trySend(snapshot!!.documents.map { doc ->
                    val raw = doc.get("ingredients") as List<*>
                    val metadata = raw.firstOrNull() as? Map<*, *>
                    val items = raw.map { value ->
                        val item = value as Map<*, *>
                        RecipeIngredient(item["name"] as String, (item["quantity"] as Number).toDouble(),
                            item["unit"] as String, item["pantryName"] as? String,
                            (item["apiMissing"] as? Number)?.toDouble(), item["review"] == true)
                    }
                    SavedRecipe(Recipe(doc.id, doc.getString("name")!!, doc.getString("description")!!,
                        doc.getLong("minutes")!!.toInt(), doc.getLong("servings")!!.toInt(), items,
                        (doc.get("steps") as List<*>).map { it as String }, metadata?.get("snapshot") as? String,
                        metadata?.get("requiresConfirmation") == true, metadata?.get("aiReason") as? String),
                        doc.getBoolean("allowExtras") ?: true)
                })
            } catch (e: Exception) { close(e) }
        }
        awaitClose { listener.remove() }
    }

    suspend fun save(uid: String, kitchenId: String, recipe: Recipe, allowExtras: Boolean) {
        collection(uid, kitchenId).document(recipe.id).set(mapOf(
            "name" to recipe.name, "description" to recipe.description, "minutes" to recipe.minutes,
            "servings" to recipe.servings,
            "steps" to recipe.steps, "allowExtras" to allowExtras,
            "ingredients" to recipe.ingredients.mapIndexed { index, it -> mapOf("name" to it.name, "quantity" to it.quantity,
                "unit" to it.unit, "pantryName" to it.pantryName, "apiMissing" to it.apiMissing, "review" to it.review) +
                if (index == 0 && recipe.snapshot != null) mapOf("snapshot" to recipe.snapshot,
                    "requiresConfirmation" to recipe.requiresConfirmation, "aiReason" to recipe.aiReason) else emptyMap() }
        )).await()
    }

    suspend fun delete(uid: String, kitchenId: String, id: String) {
        collection(uid, kitchenId).document(id).delete().await()
    }
}
