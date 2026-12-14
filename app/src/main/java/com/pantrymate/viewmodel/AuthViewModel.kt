package com.pantrymate.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pantrymate.data.model.AuthUser
import com.pantrymate.data.repo.AuthRepo
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.coroutines.cancellation.CancellationException

class AuthViewModel: ViewModel() {
    private val repo = AuthRepo()
    private val _uiState = MutableStateFlow(AuthUiState())
    private val _events = Channel<AuthEvent>(Channel.BUFFERED)
    private var ignoreAuthenticatedStateUntilLogin = false

    val events = _events.receiveAsFlow()
    val uiState = _uiState.asStateFlow()

    init {
        observeAuth()
    }

    private fun observeAuth() {
        viewModelScope.launch {
            repo.observeAuthState().collect { uid ->
                if (uid == null) {
                    ignoreAuthenticatedStateUntilLogin = false
                } else if (ignoreAuthenticatedStateUntilLogin) {
                    return@collect
                }

                _uiState.update { current ->
                    current.copy(
                        authState = if (uid == null) {
                            AuthState.Unauthenticated
                        } else {
                            AuthState.Authenticated(uid)
                        }
                    )
                }
            }
        }
    }

    fun login(email: String, password: String){
        if (_uiState.value.isLoading) return

        if (email.isBlank() || password.isBlank()) {
            _events.trySend(
                AuthEvent.Error("Vui lòng nhập đầy đủ thông tin")
            )
            return
        }

        viewModelScope.launch {
            _uiState.update {
                it.copy(operation = AuthOperation.Login)
            }

            try {
                val user = repo.login(email.trim(), password)
                ignoreAuthenticatedStateUntilLogin = false
                _uiState.update {
                    it.copy(authState = AuthState.Authenticated(user.uid))
                }

                _events.send(AuthEvent.LoginSuccess)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _events.send(AuthEvent.Error("Đăng nhập thất bại"))
            } finally {
                _uiState.update {
                    it.copy(operation = AuthOperation.Idle)
                }
            }
        }
    }

    fun signup(email: String, password: String) {
        if (_uiState.value.isLoading) return

        if (email.isBlank() || password.isBlank()) {
            _events.trySend(AuthEvent.Error("Vui lòng nhập đầy đủ thông tin"))
            return
        }
        if (password.length < 6) {
            _events.trySend(AuthEvent.Error("Mật khẩu phải dài ít nhất 6 kí tự"))
            return
        }

        ignoreAuthenticatedStateUntilLogin = true
        viewModelScope.launch {
            _uiState.update {
                it.copy(operation = AuthOperation.Signup)
            }

            try {
                repo.signup(email.trim(), password)

                _events.send(AuthEvent.SignupSuccess)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _events.send(AuthEvent.Error("Đăng ký thất bại"))
            } finally {
                _uiState.update {
                    it.copy(operation = AuthOperation.Idle)
                }
            }
        }
    }

    fun logout() {
        if (_uiState.value.isLoading) return

        repo.logout()
        _events.trySend(AuthEvent.LogoutSuccess)
    }
}