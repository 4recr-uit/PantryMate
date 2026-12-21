package com.pantrymate.data.repo

import com.pantrymate.data.model.AuthUser
import com.pantrymate.data.model.UserData
import kotlinx.coroutines.flow.Flow

interface AuthDataSource {
    fun observeAuthState(): Flow<String?>
    suspend fun login(email: String, password: String): AuthUser
    suspend fun loginFacebook(accessToken: String): AuthUser
    suspend fun loginGoogle(idToken: String): AuthUser
    suspend fun clearCredentialState()
    suspend fun signup(email: String, password: String): AuthUser
    suspend fun sendEmailVerification()
    suspend fun sendPasswordResetEmail(email: String)
    suspend fun changePassword(currentPassword: String, newPassword: String)
    suspend fun reloadCurrentUser(): AuthUser
    suspend fun rollbackSignup()
    fun logout()
    fun getCurrentUser(): AuthUser?
}

interface ProfileDataSource {
    fun observeProfile(uid: String): Flow<UserData?> = kotlinx.coroutines.flow.flow { emit(getProfile(uid)) }
    suspend fun updateAvatar(uid: String, avatarId: Int)
    suspend fun createProfile(user: UserData)
    suspend fun getProfile(uid: String): UserData?
    suspend fun ensureProfile(user: UserData): UserData
    suspend fun updateName(uid: String, name: String)
    suspend fun deleteUser(uid: String)
}
