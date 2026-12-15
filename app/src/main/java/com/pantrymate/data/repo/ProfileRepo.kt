package com.pantrymate.data.repo

import com.google.firebase.firestore.FirebaseFirestore
import com.pantrymate.data.model.UserData
import kotlinx.coroutines.tasks.await

class ProfileRepo {
    private val db = FirebaseFirestore.getInstance()
    private val usersCollection = db.collection("users")

    suspend fun createProfile(user: UserData){
        require(user.uid.isNotBlank()) { "UID người dùng không thể rỗng" }

        usersCollection.document(user.uid).set(user).await()
    }

    suspend fun getProfile(uid: String): UserData? {
        return usersCollection.document(uid).get()
            .await().toObject(UserData::class.java)
    }

    suspend fun deleteUser(uid: String) {
        usersCollection.document(uid).delete().await()
    }

    suspend fun exists(uid: String): Boolean {
        return usersCollection.document(uid).get()
            .await().exists()
    }
}