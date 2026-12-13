package com.pantrymate.data.repo

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.pantrymate.data.model.AuthUser
import com.pantrymate.data.model.UserData
import com.pantrymate.data.model.toAuthUser
import kotlinx.coroutines.tasks.await

class AuthRepo {
    private val auth = FirebaseAuth.getInstance()
    private val firestore = FirebaseFirestore.getInstance()

    suspend fun login(email: String, password: String): AuthUser {
        val result = auth.signInWithEmailAndPassword(email, password).await()

        val user = requireNotNull(result.user)
        return user.toAuthUser()
    }

    fun logout() {
        auth.signOut()
    }

    fun getCurrentUser(): AuthUser? {
        return auth.currentUser?.toAuthUser()
    }

    suspend fun getUserProfile(uid: String): UserData? {
        return firestore.collection("users")
            .document(uid)
            .get()
            .await()
            .toObject(UserData::class.java)
    }

    fun observeAuthState(onChanged: (String?) -> Unit): FirebaseAuth.AuthStateListener {
        val listener = FirebaseAuth.AuthStateListener {
            onChanged(it.currentUser?.uid)
        }

        auth.addAuthStateListener(listener)
        return listener
    }

    fun removeAuthListener(listener: FirebaseAuth.AuthStateListener) {
        auth.removeAuthStateListener(listener)
    }
}