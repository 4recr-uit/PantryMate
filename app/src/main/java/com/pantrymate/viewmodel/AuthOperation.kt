package com.pantrymate.viewmodel

sealed class AuthOperation {
    data object UpdateAccount: AuthOperation()
    data object UpdateAvatar: AuthOperation()
    data class SocialPicker(val provider: String): AuthOperation()
    data class SocialLogin(val provider: String): AuthOperation()
    data object Idle: AuthOperation()
    data object Login: AuthOperation()
    data object Logout: AuthOperation()
    data object Signup: AuthOperation()
    data object ResetPassword: AuthOperation()
    data object SendVerification: AuthOperation()
    data object CheckVerification: AuthOperation()
}
