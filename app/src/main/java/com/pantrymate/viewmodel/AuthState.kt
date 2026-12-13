package com.pantrymate.viewmodel

sealed class AuthState {
    object Initializing: AuthState()
    object  Unauthenticated: AuthState()
    data class Authenticated(
        val uid: String
    ): AuthState()
}