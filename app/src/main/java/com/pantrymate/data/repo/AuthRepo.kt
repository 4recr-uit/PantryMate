package com.pantrymate.data.repo

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.pantrymate.data.model.AuthErrorMapper
import com.pantrymate.data.model.AuthUser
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

    override suspend fun login(email: String, password: String) = authenticate {
        auth.signInWithEmailAndPassword(email, password).await().user
    }

    override suspend fun loginFacebook(accessToken: String) = authenticate {
        require(accessToken.isNotBlank())
        auth.signInWithCredential(com.google.firebase.auth.FacebookAuthProvider.getCredential(accessToken)).await().user
    }

    override suspend fun loginGoogle(idToken: String) = authenticate {
        require(idToken.isNotBlank())
        auth.signInWithCredential(com.google.firebase.auth.GoogleAuthProvider.getCredential(idToken, null)).await().user
    }

    override suspend fun clearCredentialState() {
        androidx.credentials.CredentialManager.create(com.google.firebase.FirebaseApp.getInstance().applicationContext)
            .clearCredentialState(androidx.credentials.ClearCredentialStateRequest())
    }

    override suspend fun signup(email: String, password: String) = authenticate {
        auth.createUserWithEmailAndPassword(email, password).await().user
    }

    private suspend fun authenticate(request: suspend () -> com.google.firebase.auth.FirebaseUser?): AuthUser =
        try {
            requireNotNull(request()).toAuthUser()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            throw AuthErrorMapper.map(e)
        }

    override fun logout() {
        auth.signOut()
        if (com.facebook.FacebookSdk.isInitialized()) runCatching { com.facebook.login.LoginManager.getInstance().logOut() }
    }

    private suspend fun emailAction(action: suspend () -> Unit) {
        try {
            action()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            throw AuthErrorMapper.map(e)
        }
    }

    override suspend fun sendEmailVerification() = emailAction {
        checkNotNull(auth.currentUser).sendEmailVerification().await()
    }

    override suspend fun sendPasswordResetEmail(email: String) = emailAction {
        try {
            auth.sendPasswordResetEmail(email).await()
        } catch (e: FirebaseAuthInvalidUserException) {
            // Keep the same response whether an email is registered or not.
            if (e.errorCode != "ERROR_USER_NOT_FOUND") throw e
        }
    }

    override suspend fun changePassword(currentPassword: String, newPassword: String) = emailAction {
        val user = checkNotNull(auth.currentUser)
        check(user.providerData.any { it.providerId == "password" })
        val credential = com.google.firebase.auth.EmailAuthProvider.getCredential(checkNotNull(user.email), currentPassword)
        user.reauthenticate(credential).await()
        check(auth.currentUser?.uid == user.uid)
        user.updatePassword(newPassword).await()
    }

    override suspend fun reloadCurrentUser(): AuthUser {
        return authenticate {
            val user = checkNotNull(auth.currentUser)
            user.reload().await()
            // Refresh the email_verified claim used by Firestore Rules as well.
            user.getIdToken(true).await()
            user
        }
    }

    override suspend fun rollbackSignup() {
        auth.currentUser?.delete()?.await()
    }

    override fun getCurrentUser(): AuthUser? {
        return auth.currentUser?.toAuthUser()
    }
}
