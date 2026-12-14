package com.pantrymate.viewmodel

data class AuthUiState (
    val authState: AuthState = AuthState.Initializing,
    val operation: AuthOperation = AuthOperation.Idle
){
    val isLoading: Boolean
        get() = operation != AuthOperation.Idle
}