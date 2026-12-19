package com.pantrymate.data.repo

import com.google.firebase.firestore.Source
import com.google.firebase.firestore.FirebaseFirestore
import com.pantrymate.data.model.Ingredient
import com.pantrymate.data.model.Inventory
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

open class InventoryRepo {
    private val db by lazy { FirebaseFirestore.getInstance() }
    private val inventories by lazy { db.collection("inventories") }

    open fun observe(kitchenId: String): Flow<Inventory> = callbackFlow {
        require(kitchenId.isNotBlank())

        val matches = inventories.whereEqualTo("kitchen_id", kitchenId).limit(2).get(Source.SERVER).await()
        check(matches.size() <= 1) { "Multiple inventories for the same kitchen" }

        val ref = matches.documents.firstOrNull()?.reference ?: inventories.document(kitchenId)

        if (matches.isEmpty) {
            db.runTransaction { tx ->
                if (!tx.get(ref).exists()) {
                    tx.set(ref, Inventory(id = ref.id, kitchen_id = kitchenId))
                }
            }.await()
        }

        val listener = ref.addSnapshotListener { snapshot, error ->
            if (error != null) {
                close(error)
                return@addSnapshotListener
            }
            try {
                val inventory = checkNotNull(snapshot?.toObject(Inventory::class.java))
                check(inventory.kitchen_id == kitchenId)
                trySend(inventory.copy(id = ref.id))
            } catch (e: Exception) {
                close(e)
            }
        }

        awaitClose { listener.remove() }
    }

    open suspend fun addIngredient(inventory: Inventory, item: Ingredient, original: Ingredient?) =
        update(inventory, "Updated ingredient", item.assigned) { it.save(item, original) }

    open suspend fun deleteIngredient(inventory: Inventory, original: Ingredient) =
        update(inventory, "Deleted ingredient") { it.remove(original) }

    open suspend fun consumeIngredient(inventory: Inventory, original: Ingredient, amount: Double) =
        update(inventory, "Used ingredient (${java.math.BigDecimal.valueOf(amount).stripTrailingZeros().toPlainString()} ${original.unit})") { it.consume(original, amount) }

    private suspend fun update(target: Inventory, action: String, assignedTo: String? = null, change: (Inventory) -> Inventory) {
        val ref = inventories.document(target.id)
        db.runTransaction { tx ->
            val activity = ActivityRepo.writer(tx, target.kitchen_id)
            val current = checkNotNull(tx.get(ref).toObject(Inventory::class.java))
            check(current.kitchen_id == target.kitchen_id)
            val updated = change(current)
            val uid = checkNotNull(com.google.firebase.auth.FirebaseAuth.getInstance().currentUser).uid
            check(current.ingredients.filter { it.assigned != null && it.assigned != uid }
                .all { old -> updated.ingredients.find { it.id == old.id } == old }) { "Only the ingredient owner can change this item" }
            if (assignedTo != null) {
                val kitchen = checkNotNull(tx.get(db.collection("kitchens").document(target.kitchen_id))
                    .toObject(com.pantrymate.data.model.Kitchen::class.java))
                check(assignedTo in kitchen.members) { "This member left the kitchen" }
            }
            val before = current.ingredients.firstOrNull { it !in updated.ingredients }
            val after = updated.ingredients.firstOrNull { it !in current.ingredients }
            tx.update(ref, mapOf("ingredients" to updated.ingredients,
                "ingredientChange" to mapOf("beforeIndex" to current.ingredients.indexOf(before), "afterIndex" to updated.ingredients.indexOf(after))))
            activity.append(tx, if (before == null) "Added ingredient" else action,
                "Before: ${activity.ingredient(before)}\nAfter: ${activity.ingredient(after)}")
            Unit
        }.await()
    }
}
