package com.pantrymate.data.repo

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.pantrymate.data.model.AuthErrorMapper
import com.pantrymate.data.model.AuthUser
import com.pantrymate.data.model.UserData
import com.pantrymate.data.model.toAuthUser
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import kotlin.coroutines.cancellation.CancellationException

class AuthRepo(private val auth: FirebaseAuth = FirebaseAuth.getInstance()) : AuthDataSource {

    override fun observeAuthState(): Flow<String?> = callbackFlow {
        val listener = FirebaseAuth.AuthStateListener {
            trySend(it.currentUser?.uid)
        }

        auth.addAuthStateListener(listener)

        awaitClose {
            auth.removeAuthStateListener(listener)
        }
    }

    override suspend fun login(email: String, password: String): AuthUser {
        try {
            val result = auth
                .signInWithEmailAndPassword(email, password)
                .await()

            val user = requireNotNull(result.user)

            return user.toAuthUser()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            throw AuthErrorMapper.map(e)
        }
    }

    override fun logout() {
        auth.signOut()
    }

    override suspend fun signup(email: String, password: String): AuthUser {
        try {
            val result = auth
                .createUserWithEmailAndPassword(email, password)
                .await()

            return requireNotNull(result.user).toAuthUser()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            throw AuthErrorMapper.map(e)
        }
    }

    override suspend fun sendEmailVerification(){
        auth.currentUser?.sendEmailVerification()?.await()
    }

    override suspend fun rollbackSignup() {
        auth.currentUser?.delete()?.await()
    }

    override fun getCurrentUser(): AuthUser? {
        return auth.currentUser?.toAuthUser()
    }
}
