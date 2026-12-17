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
        return KitchenMember(uid, profile.displayName.ifBlank { profile.email.substringBefore("@") }, role)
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
        val kitchen = Kitchen(id, name.trim(), id, members = mapOf(uid to member(uid, "Owner")))

        kitchens.document(id).set(kitchen).await()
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
    open suspend fun joinKitchen(uid: String, code: String): Kitchen? {
        val id = code.trim().lowercase()

        if (runCatching { java.util.UUID.fromString(id).toString() }.getOrNull() != id) return null

        val ref = kitchens.document(id)
        val candidate = member(uid, "Member")

        return db.runTransaction { transaction ->
            val kitchen = transaction.get(ref).toObject(Kitchen::class.java)
                ?: return@runTransaction null

            if (uid in kitchen.members) return@runTransaction kitchen

            transaction.update(ref, FieldPath.of("members", uid), candidate)
            kitchen.copy(members = kitchen.members + (uid to candidate))
        }.await()
    }
}
