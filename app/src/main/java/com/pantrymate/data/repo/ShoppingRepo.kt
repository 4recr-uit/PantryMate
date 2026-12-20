package com.pantrymate.data.repo

import com.google.firebase.firestore.FirebaseFirestore
import com.pantrymate.data.model.*
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

open class ShoppingRepo {
    private val db by lazy { FirebaseFirestore.getInstance() }
    private val shopping by lazy { db.collection("shopping") }

    open fun observe(kitchenId: String): Flow<Shopping> = callbackFlow {
        require(kitchenId.isNotBlank())
        val ref = shopping.document(kitchenId)
        db.runTransaction { tx ->
            if (!tx.get(ref).exists()) {
                tx.set(ref, Shopping(id = ref.id, kitchen_id = kitchenId))
            }
        }.await()

        val listener = ref.addSnapshotListener { snapshot, error ->
            if (error != null) {
                close(error)
                return@addSnapshotListener
            }
            try {
                val current = checkNotNull(snapshot?.toObject(Shopping::class.java))
                check(current.kitchen_id == kitchenId)
                trySend(current.copy(id = ref.id))
            } catch (e: Exception) {
                close(e)
            }
        }
        awaitClose { listener.remove() }
    }

    open suspend fun addToPantry(target: Inventory, original: ShoppingItem, ingredient: Ingredient) {
        val inventoryRef = db.collection("inventories").document(target.id)
        val shoppingRef = shopping.document(target.kitchen_id)
        db.runTransaction { tx ->
            val activity = ActivityRepo.writer(tx, target.kitchen_id)
            val inventory = checkNotNull(tx.get(inventoryRef).toObject(Inventory::class.java))
            val list = checkNotNull(tx.get(shoppingRef).toObject(Shopping::class.java))
            check(inventory.kitchen_id == target.kitchen_id && list.kitchen_id == target.kitchen_id)
            val current = KitchenData(inventory.ingredients, list.items)
            val updated = current.addPurchase(original, ingredient)
            if (updated != current) {
                val added = updated.ingredients.firstOrNull { item -> inventory.ingredients.none { it.id == item.id } }
                if (added?.assigned != null) {
                    val kitchen = checkNotNull(tx.get(db.collection("kitchens").document(target.kitchen_id))
                        .toObject(Kitchen::class.java))
                    check(added.assigned in kitchen.members) { "This member left the kitchen" }
                }
                if (added != null) {
                    tx.update(inventoryRef, mapOf("ingredients" to updated.ingredients,
                        "ingredientChange" to mapOf("beforeIndex" to -1,
                            "afterIndex" to updated.ingredients.indexOfFirst { it.id == added.id })))
                }
                tx.update(shoppingRef, "items", updated.shopping)
                if (added != null) activity.append(tx, "Moved purchase to pantry",
                    "Shopping: ${activity.shopping(original)}\nPantry: ${activity.ingredient(added)}")
                else activity.append(tx, "Updated shopping item", activity.shoppingChanges(list.items, updated.shopping))
            }
            Unit
        }.await()
    }
    open suspend fun update(kitchenId: String, change: (Shopping) -> Shopping) {
        val ref = shopping.document(kitchenId)
        db.runTransaction { tx ->
            val activity = ActivityRepo.writer(tx, kitchenId)
            val current = checkNotNull(tx.get(ref).toObject(Shopping::class.java))
            check(current.kitchen_id == kitchenId)
            val updated = change(current)
            val assigned = updated.items.filter { item ->
                item.assigned != null && current.items.find { it.id == item.id }?.assigned != item.assigned
            }
            if (assigned.isNotEmpty()) {
                val kitchen = checkNotNull(tx.get(db.collection("kitchens").document(kitchenId))
                    .toObject(Kitchen::class.java))
                check(assigned.all { it.assigned in kitchen.members }) { "This member left the kitchen" }
            }
            if (updated.items != current.items) {
                tx.update(ref, "items", updated.items)
                val title = when {
                    updated.items.size > current.items.size -> "Added shopping item"
                    updated.items.size < current.items.size -> "Deleted shopping item"
                    else -> "Updated shopping item"
                }
                activity.append(tx, title, activity.shoppingChanges(current.items, updated.items))
            }
            Unit
        }.await()
    }

    open suspend fun addRecipeMissing(target: Inventory, recipe: Recipe, uid: String) {
        val inventoryRef = db.collection("inventories").document(target.id)
        val shoppingRef = shopping.document(target.kitchen_id)
        db.runTransaction { tx ->
            val activity = ActivityRepo.writer(tx, target.kitchen_id)
            val current = checkNotNull(tx.get(inventoryRef).toObject(Inventory::class.java))
            val list = checkNotNull(tx.get(shoppingRef).toObject(Shopping::class.java))
            check(current.kitchen_id == target.kitchen_id && list.kitchen_id == target.kitchen_id)
            val stock = current.ingredients.filter { it.assigned == null || it.assigned == uid }
            val updated = list.addMissing(recipe.assess(stock).missing)
            check(com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.let { it.uid == uid && it.isEmailVerified } == true)
            if (updated.items != list.items) {
                tx.update(shoppingRef, "items", updated.items)
                activity.append(tx, "Added missing recipe ingredients", recipe.name + "\n\n" + activity.shoppingChanges(list.items, updated.items))
            }
            Unit
        }.await()
    }
}
