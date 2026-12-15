package com.pantrymate.viewmodel

sealed class AuthOperation {
    data object Idle: AuthOperation()
    data object Login: AuthOperation()
    data object Logout: AuthOperation()
    data object Signup: AuthOperation()
}