package com.pantrymate.data.repo

import com.google.firebase.firestore.Source
import com.google.firebase.firestore.FirebaseFirestore
import com.pantrymate.data.model.UserData
import kotlinx.coroutines.tasks.await

class ProfileRepo(private val db: FirebaseFirestore = FirebaseFirestore.getInstance()) : ProfileDataSource {
    private val usersCollection = db.collection("users")

    override suspend fun createProfile(user: UserData){
        require(user.uid.isNotBlank()) { "UID người dùng không thể rỗng" }

        usersCollection.document(user.uid).set(user).await()
    }

    override suspend fun ensureProfile(user: UserData): UserData {
        val ref = usersCollection.document(user.uid)
        return db.runTransaction { tx ->
            val existing = tx.get(ref).toObject(UserData::class.java)
            if (existing != null) existing else {
                tx.set(ref, user)
                user
            }
        }.await()
    }

    override suspend fun getProfile(uid: String): UserData? {
        return usersCollection.document(uid).get(Source.SERVER)
            .await().toObject(UserData::class.java)
    }

    override suspend fun updateName(uid: String, name: String) {
        require(name.isNotBlank() && name.length <= 80)
        val kitchens = db.collection("kitchens")
            .whereEqualTo(com.google.firebase.firestore.FieldPath.of("members", uid, "id"), uid)
            .get(Source.SERVER).await().documents.map { it.reference }
        // One atomic change keeps the profile and the membership names consistent.
        db.runTransaction { tx ->
            val profileRef = usersCollection.document(uid)
            check(tx.get(profileRef).exists())
            val current = kitchens.map { it to tx.get(it) }
            val activities = kitchens.associateWith { ActivityRepo.writer(tx, it.id) }
            val oldName = tx.get(profileRef).getString("displayName").orEmpty()
            tx.update(profileRef, "displayName", name)
            current.forEach { (ref, snapshot) ->
                val kitchen = snapshot.toObject(com.pantrymate.data.model.Kitchen::class.java)
                if (kitchen?.members?.containsKey(uid) == true) {
                    tx.update(ref, com.google.firebase.firestore.FieldPath.of("members", uid, "name"), name)
                    if (oldName != name) activities.getValue(ref).append(tx, "Changed account name", "$oldName → $name")
                }
            }
            Unit
        }.await()
    }

    override suspend fun deleteUser(uid: String) {
        usersCollection.document(uid).delete().await()
    }
}
