package com.pantrymate.viewmodel

sealed class AuthOperation {
    data object UpdateAccount: AuthOperation()
    data object GooglePicker: AuthOperation()
    data object GoogleLogin: AuthOperation()
    data object Idle: AuthOperation()
    data object Login: AuthOperation()
    data object Logout: AuthOperation()
    data object Signup: AuthOperation()
    data object ResetPassword: AuthOperation()
    data object SendVerification: AuthOperation()
    data object CheckVerification: AuthOperation()
}
