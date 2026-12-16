package com.pantrymate.data.repo

import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FieldPath
import com.pantrymate.data.model.*
import kotlinx.coroutines.tasks.await

open class KitchenRepo {
    private val db by lazy { FirebaseFirestore.getInstance() }
    private val kitchens by lazy { db.collection("kitchens") }
    private val profiles by lazy { ProfileRepo() }

    private suspend fun member(uid: String, role: String): KitchenMember {
        val profile = checkNotNull(profiles.getProfile(uid))
        return KitchenMember(uid, profile.displayName.ifBlank { profile.email.substringBefore("@") }, role)
    }

    open suspend fun listKitchens(uid: String): List<Kitchen> =
        kitchens.whereEqualTo(FieldPath.of("members", uid, "id"), uid).get().await().documents.mapNotNull {
            it.toObject(Kitchen::class.java)?.forUser(uid)
        }

    private fun Kitchen.forUser(uid: String): Kitchen? {
        val self = members[uid] ?: return null
        return copy(role = if (self.role == "Owners") "Owner" else self.role)
    }

    open suspend fun createKitchen(uid: String, name: String): Kitchen {
        require(name.isNotBlank())
        val id = newId()
        val kitchen = Kitchen(id, name.trim(), id, members = mapOf(uid to member(uid, "Owner")))

        kitchens.document(id).set(kitchen).await()
        return kitchen
    }

    suspend fun getKitchen(id: String): Kitchen? =
        kitchens.document(id).get().await().toObject(Kitchen::class.java)

    open suspend fun joinKitchen(uid: String, code: String): Kitchen? {
        val id = code.trim().lowercase()

        if (runCatching { java.util.UUID.fromString(id).toString() }.getOrNull() != id) return null

        val ref = kitchens.document(id)
        val candidate = member(uid, "Member")

        return db.runTransaction { transaction ->
            val kitchen = transaction.get(ref).toObject(Kitchen::class.java)
                ?: return@runTransaction null

            if (uid in kitchen.members) return@runTransaction kitchen.forUser(uid)

            transaction.update(ref, FieldPath.of("members", uid), candidate)
            kitchen.copy(members = kitchen.members + (uid to candidate)).forUser(uid)
        }.await()
    }
}
