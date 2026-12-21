package com.pantrymate.data.repo

import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.*
import com.pantrymate.data.model.*
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.callbackFlow
import java.text.DateFormat
import java.util.Date
import java.util.TimeZone

data class KitchenActivity(
    val id: String = "", val actorId: String = "", val actorName: String = "",
    val title: String = "", val details: String = "", val createdAt: Timestamp? = null
)

class ActivityRepo {
    fun observe(kitchenId: String, limit: Long, fromMillis: Long? = null, untilMillis: Long? = null) = callbackFlow {
        var query: Query = FirebaseFirestore.getInstance().collection("kitchens").document(kitchenId)
            .collection("activity")
        if (fromMillis != null) query = query.whereGreaterThanOrEqualTo("createdAt", Timestamp(Date(fromMillis)))
        if (untilMillis != null) query = query.whereLessThan("createdAt", Timestamp(Date(untilMillis)))
        val listener = query.orderBy("createdAt", Query.Direction.DESCENDING).limit(limit)
            .addSnapshotListener { snapshot, error ->
                if (error != null) { close(error); return@addSnapshotListener }
                try { trySend(snapshot!!.documents.map { it.toObject(KitchenActivity::class.java)!!.copy(id = it.id) }) }
                catch (e: Exception) { close(e) }
            }
        awaitClose { listener.remove() }
    }

    companion object {
        // Call before any transaction writes. Each event commits with its associated change.
        fun writer(tx: Transaction, kitchenId: String): ActivityWriter {
            val db = FirebaseFirestore.getInstance()
            val uid = checkNotNull(FirebaseAuth.getInstance().currentUser).uid
            val profile = checkNotNull(tx.get(db.collection("users").document(uid)).toObject(UserData::class.java))
            val kitchen = tx.get(db.collection("kitchens").document(kitchenId)).toObject(Kitchen::class.java)
            return ActivityWriter(db.collection("kitchens").document(kitchenId).collection("activity").document(),
                uid, profile.displayName, kitchen?.members.orEmpty())
        }
    }
}

class ActivityWriter(private val ref: DocumentReference, private val uid: String,
    private val name: String, private val members: Map<String, KitchenMember>) {
    fun append(tx: Transaction, title: String, details: String = "") {
        tx.set(ref, mapOf("actorId" to uid, "actorName" to name,
            "title" to title.take(250), "details" to if (details.length > 16000) details.take(16000) + "…" else details,
            "createdAt" to FieldValue.serverTimestamp()))
    }
    private fun owner(id: String?) = if (id == null) "Shared" else members[id]?.name ?: if (id == uid) name else "Former member"
    fun ingredient(item: Ingredient?): String {
        if (item == null) return "None"
        val date = DateFormat.getDateInstance(DateFormat.MEDIUM).apply { timeZone = TimeZone.getTimeZone("UTC") }
        return "${item.name}: ${number(item.quantity)} ${item.unit}, ${item.location}, expires ${date.format(Date(item.expiry))}, ${owner(item.assigned)}"
    }
    fun shopping(item: ShoppingItem?) = item?.let {
        "${it.name}: ${number(it.quantity)} ${it.unit}, ${if (it.purchased) "Purchased" else "To buy"}, buyer: ${if (it.assigned == null) "Unassigned" else owner(it.assigned)}"
    } ?: "None"
    private fun number(value: Double) = java.math.BigDecimal.valueOf(value).stripTrailingZeros().toPlainString()
    fun shoppingChanges(before: List<ShoppingItem>, after: List<ShoppingItem>) =
        (before.map { it.id } + after.map { it.id }).distinct().mapNotNull { id ->
            val old = before.find { it.id == id }
            val next = after.find { it.id == id }
            if (old == next) null else "Before: ${shopping(old)}\nAfter: ${shopping(next)}"
        }.joinToString("\n\n")
}
