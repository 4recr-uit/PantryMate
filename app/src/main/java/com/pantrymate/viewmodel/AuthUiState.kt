package com.pantrymate.viewmodel
import com.pantrymate.data.model.UserData

data class AuthUiState (
    val authState: AuthState = AuthState.Initializing,
    val operation: AuthOperation = AuthOperation.Idle,
    val profile: UserData? = null,
    val verificationEmail: String? = null
){
    val isLoading: Boolean
        get() = operation != AuthOperation.Idle
}
