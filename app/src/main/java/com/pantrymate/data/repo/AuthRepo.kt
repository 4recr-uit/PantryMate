package com.pantrymate.data.repo

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.pantrymate.data.model.AuthUser
import com.pantrymate.data.model.UserData
import com.pantrymate.data.model.toAuthUser
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

class AuthRepo {
    private val auth = FirebaseAuth.getInstance()
    private val firestore = FirebaseFirestore.getInstance()

    fun observeAuthState(): Flow<String?> = callbackFlow {

        val listener = FirebaseAuth.AuthStateListener {
            trySend(it.currentUser?.uid)
        }

        auth.addAuthStateListener(listener)

        awaitClose {
            auth.removeAuthStateListener(listener)
        }
    }

    suspend fun login(email: String, password: String): AuthUser {
        val result = auth.signInWithEmailAndPassword(email, password).await()

        val user = requireNotNull(result.user)
        return user.toAuthUser()
    }

    fun logout() {
        auth.signOut()
    }

    suspend fun signup(email: String, password: String): AuthUser {
        val result = auth
            .createUserWithEmailAndPassword(email, password)
            .await()

        val authUser = requireNotNull(result.user).toAuthUser()

        try {
            auth.currentUser?.sendEmailVerification()?.await()
        } finally {
            auth.signOut()
        }
        return authUser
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
}