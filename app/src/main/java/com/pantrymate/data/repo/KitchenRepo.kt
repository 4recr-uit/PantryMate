package com.pantrymate.data.repo

import com.google.firebase.firestore.Source
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FieldPath
import com.pantrymate.data.model.*
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

open class KitchenRepo {
    private val db by lazy { FirebaseFirestore.getInstance() }
    private val kitchens by lazy { db.collection("kitchens") }
    private val profiles by lazy { ProfileRepo() }

    private suspend fun member(uid: String, role: String): KitchenMember {
        val profile = checkNotNull(profiles.getProfile(uid))
        return KitchenMember(uid, profile.displayName.ifBlank { profile.email.substringBefore("@") }, role, profile.avatarId)
    }

    open fun observeKitchens(uid: String): Flow<List<Kitchen>> = callbackFlow {
        require(uid.isNotBlank())
        val listener = kitchens
            .whereEqualTo(FieldPath.of("members", uid, "id"), uid)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    close(error)
                    return@addSnapshotListener
                }
                try {
                    trySend(checkNotNull(snapshot).toObjects(Kitchen::class.java))
                } catch (e: Exception) {
                    close(e)
                }
            }
        awaitClose { listener.remove() }
    }

    open suspend fun listKitchens(uid: String): List<Kitchen> =
        kitchens.whereEqualTo(FieldPath.of("members", uid, "id"), uid)
            .get(Source.SERVER).await().toObjects(Kitchen::class.java)

    open suspend fun createKitchen(uid: String, name: String): Kitchen {
        require(name.isNotBlank())
        val id = newId()
        val kitchen = Kitchen(id, name.trim(), id, members = mapOf(uid to member(uid, "Owner")), ownerId = uid)

        db.runTransaction { tx ->
            val activity = ActivityRepo.writer(tx, id)
            tx.set(kitchens.document(id), kitchen)
            activity.append(tx, "Created kitchen", kitchen.name)
            Unit
        }.await()
        return kitchen
    }

    open suspend fun deleteKitchen(uid: String, kitchenId: String) {
        require(uid.isNotBlank() && kitchenId.isNotBlank())
        val kitchenRef = kitchens.document(kitchenId)
        val inventoryRefs = (
            db.collection("inventories").whereEqualTo("kitchen_id", kitchenId)
                .get(Source.SERVER).await().documents.map { it.reference }
                + db.collection("inventories").document(kitchenId)
            ).distinctBy { it.path }
        check(inventoryRefs.size <= 450) { "Too many inventory documents" }
        val shoppingRef = db.collection("shopping").document(kitchenId)

        db.runTransaction { tx ->
            val kitchen = checkNotNull(tx.get(kitchenRef).toObject(Kitchen::class.java))
            check(kitchen.members[uid]?.id == uid && kitchen.members[uid]?.role == "Owner") {
                "Only the kitchen owner can delete it"
            }
            // Read everything before writing; delete related documents atomically.
            val inventorySnapshots = inventoryRefs.map { tx.get(it) }
            val shoppingSnapshot = tx.get(shoppingRef)
            inventorySnapshots.filter { it.exists() }.forEach {
                check(it.getString("kitchen_id") == kitchenId)
            }
            if (shoppingSnapshot.exists()) check(shoppingSnapshot.getString("kitchen_id") == kitchenId)
            inventorySnapshots.filter { it.exists() }.forEach { tx.delete(it.reference) }
            if (shoppingSnapshot.exists()) tx.delete(shoppingRef)
            tx.delete(kitchenRef)
            Unit
        }.await()
    }

    open suspend fun transferOwnership(uid: String, kitchenId: String, target: String) {
        val ref = kitchens.document(kitchenId)
        db.runTransaction { tx ->
            val activity = ActivityRepo.writer(tx, kitchenId)
            val kitchen = checkNotNull(tx.get(ref).toObject(Kitchen::class.java))
            val updated = kitchen.transferOwnership(uid, target)
            tx.update(ref,
                FieldPath.of("ownerId"), updated.ownerId,
                FieldPath.of("members", uid, "role"), "Member",
                FieldPath.of("members", target, "role"), "Owner")
            activity.append(tx, "Transferred kitchen ownership", "New owner: ${kitchen.members[target]?.name}")
            Unit
        }.await()
    }

    open suspend fun removeMember(uid: String, kitchenId: String, target: String, deleteIngredients: Boolean) {
        val kitchenRef = kitchens.document(kitchenId)
        // Include the canonical ID and any legacy inventory document.
        val inventoryRefs = (
            db.collection("inventories").whereEqualTo("kitchen_id", kitchenId)
                .get(Source.SERVER).await().documents.map { it.reference } +
                db.collection("inventories").document(kitchenId)
            ).distinctBy { it.path }
        check(inventoryRefs.size <= 450) { "Too many inventory documents" }
        val shoppingRef = db.collection("shopping").document(kitchenId)
        db.runTransaction { tx ->
            val activity = ActivityRepo.writer(tx, kitchenId)
            val kitchen = checkNotNull(tx.get(kitchenRef).toObject(Kitchen::class.java))
            kitchen.removeMember(uid, target)
            val inventories = inventoryRefs.map { tx.get(it) }
            val shoppingSnapshot = tx.get(shoppingRef)
            // All reads precede writes. Membership and belongings change together.
            inventories.filter { it.exists() }.forEach { snapshot ->
                val inventory = checkNotNull(snapshot.toObject(Inventory::class.java))
                check(inventory.kitchen_id == kitchenId)
                val items = KitchenData(inventory.ingredients, emptyList())
                    .removeMemberItems(target, deleteIngredients).ingredients
                if (items != inventory.ingredients) tx.update(snapshot.reference, "ingredients", items)
            }
            if (shoppingSnapshot.exists()) {
                val shopping = checkNotNull(shoppingSnapshot.toObject(Shopping::class.java))
                check(shopping.kitchen_id == kitchenId)
                val items = KitchenData(emptyList(), shopping.items).removeMemberItems(target, deleteIngredients).shopping
                if (items != shopping.items) tx.update(shoppingRef, "items", items)
            }
            tx.update(kitchenRef, FieldPath.of("members", target), com.google.firebase.firestore.FieldValue.delete())
            activity.append(tx, if (uid == target) "Left kitchen" else "Removed kitchen member",
                "Member: ${kitchen.members[target]?.name}\nPersonal ingredients: ${if (deleteIngredients) "Deleted" else "Kept as shared"}\nShopping assignments: Released")
            Unit
        }.await()
    }
    open suspend fun joinKitchen(uid: String, code: String): Kitchen? {
        val id = code.trim().lowercase()

        if (runCatching { java.util.UUID.fromString(id).toString() }.getOrNull() != id) return null

        val ref = kitchens.document(id)
        val candidate = member(uid, "Member")

        return db.runTransaction { transaction ->
            val activity = ActivityRepo.writer(transaction, id)
            val kitchen = transaction.get(ref).toObject(Kitchen::class.java)
                ?: return@runTransaction null

            if (uid in kitchen.members) return@runTransaction kitchen

            transaction.update(ref, FieldPath.of("members", uid), candidate)
            activity.append(transaction, "Joined kitchen", kitchen.name)
            kitchen.copy(members = kitchen.members + (uid to candidate))
        }.await()
    }
}
