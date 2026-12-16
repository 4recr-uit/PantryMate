package com.pantrymate.data.repo

import com.google.firebase.firestore.FirebaseFirestore
import com.pantrymate.data.model.Shopping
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

    open suspend fun update(kitchenId: String, change: (Shopping) -> Shopping) {
        val ref = shopping.document(kitchenId)
        db.runTransaction { tx ->
            val current = checkNotNull(tx.get(ref).toObject(Shopping::class.java))
            check(current.kitchen_id == kitchenId)
            val updated = change(current)
            if (updated.items != current.items) tx.update(ref, "items", updated.items)
            Unit
        }.await()
    }
}
