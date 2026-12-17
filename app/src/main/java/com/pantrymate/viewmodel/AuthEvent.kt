package com.pantrymate.viewmodel

sealed class AuthEvent {
    data object SignupSuccess : AuthEvent()
    data object LogoutSuccess : AuthEvent()
    data object PasswordResetSent : AuthEvent()
    data object VerificationSent : AuthEvent()
    data class SignupVerificationPending(val message: String) : AuthEvent()

    data class Error(val message: String) : AuthEvent()
}
