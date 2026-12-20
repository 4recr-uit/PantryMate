package com.pantrymate.data.model

import com.google.firebase.auth.FirebaseUser

data class AuthUser(
    val uid: String = "",
    val email: String? = null,
    val isEmailVerify: Boolean = false,
    val displayName: String = "",
    val providers: Set<String> = emptySet()
)

fun FirebaseUser.toAuthUser() = AuthUser(
    uid = uid,
    email = email,
    isEmailVerify = isEmailVerified,
    displayName = displayName.orEmpty(),
    providers = providerData.map { it.providerId }.toSet()
)
