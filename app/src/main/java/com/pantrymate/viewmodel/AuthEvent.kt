package com.pantrymate.viewmodel

sealed class AuthEvent {
    data object LoginSuccess : AuthEvent()
    data object SignupSuccess : AuthEvent()
    data object LogoutSuccess : AuthEvent()

    data class Error(val message: String) : AuthEvent()
}