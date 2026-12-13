package com.pantrymate.data.model

import com.google.firebase.auth.FirebaseUser

data class AuthUser(
    val uid: String = "",
    val email: String? = null,
    val isEmailVerify: Boolean = false
)

fun FirebaseUser.toAuthUser() = AuthUser(
    uid = uid,
    email = email,
    isEmailVerify = isEmailVerified
)
