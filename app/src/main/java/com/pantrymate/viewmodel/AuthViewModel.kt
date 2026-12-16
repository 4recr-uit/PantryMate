package com.pantrymate.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pantrymate.data.model.AuthException
import com.pantrymate.data.model.AuthUser
import com.pantrymate.data.model.UserData
import com.pantrymate.data.model.toUserMessage
import com.pantrymate.data.repo.AuthDataSource
import com.pantrymate.data.repo.ProfileDataSource
import com.pantrymate.data.repo.AuthRepo
import com.pantrymate.data.repo.ProfileRepo
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlin.coroutines.cancellation.CancellationException

class AuthViewModel(
    private val authRepo: AuthDataSource = AuthRepo(),
    private val profileRepo: ProfileDataSource = ProfileRepo()
): ViewModel() {
    private val _uiState = MutableStateFlow(AuthUiState())
    private val _events = Channel<AuthEvent>(Channel.BUFFERED)

    val events = _events.receiveAsFlow()
    val uiState = _uiState.asStateFlow()

    init {
        observeAuth()
    }

    private fun observeAuth() {
        viewModelScope.launch {
            authRepo.observeAuthState().collectLatest { uid ->
                if (_uiState.value.operation != AuthOperation.Idle) return@collectLatest
                if (uid == null) {
                    _uiState.update { it.copy(authState = AuthState.Unauthenticated, profile = null) }
                } else if (_uiState.value.profile?.uid != uid) {
                    try {
                        val profile = requireNotNull(profileRepo.getProfile(uid)) {
                            "Không tìm thấy hồ sơ người dùng"
                        }
                        _uiState.update {
                            it.copy(authState = AuthState.Authenticated(uid), profile = profile)
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        authRepo.logout()
                        _uiState.update { it.copy(authState = AuthState.Unauthenticated, profile = null) }
                        _events.send(AuthEvent.Error("Không thể tải hồ sơ. Vui lòng đăng nhập lại."))
                    }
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

        _uiState.update {
            it.copy(operation = AuthOperation.Login)
        }

        viewModelScope.launch {
            try {
                val user = authRepo.login(email.trim(), password)

                val profile = profileRepo.getProfile(user.uid)
                if (profile == null) {
                    authRepo.logout()
                    _events.send(AuthEvent.Error("Không tìm thấy hồ sơ người dùng"))
                    return@launch
                }

                _uiState.update {
                    it.copy(authState = AuthState.Authenticated(user.uid), profile = profile)
                }
                _events.send(AuthEvent.LoginSuccess)
            } catch (e: CancellationException) {
                throw e
            } catch (e: AuthException) {
                authRepo.logout()
                _events.send(AuthEvent.Error(e.toUserMessage()))
            } catch (e: Exception) {
                authRepo.logout()
                _events.send(AuthEvent.Error("Đăng nhập thất bại"))
            } finally {
                _uiState.update {
                    it.copy(
                        operation = AuthOperation.Idle,
                        authState = if (authRepo.getCurrentUser() == null) AuthState.Unauthenticated else it.authState,
                        profile = if (authRepo.getCurrentUser() == null) null else it.profile
                    )
                }
            }
        }
    }

    fun signup(email: String, password: String, displayName: String = "") {
        if (_uiState.value.isLoading) return

        if (email.isBlank() || password.isBlank()) {
            _events.trySend(AuthEvent.Error("Vui lòng nhập đầy đủ thông tin"))
            return
        }
        if (password.length < 6) {
            _events.trySend(AuthEvent.Error("Mật khẩu phải dài ít nhất 6 kí tự"))
            return
        }

        _uiState.update {
            it.copy(operation = AuthOperation.Signup)
        }

        viewModelScope.launch {
            var accountCreated = false
            var user: AuthUser? = null

            try {
                user = authRepo.signup(email.trim(), password)
                accountCreated = true

                profileRepo.createProfile(
                    UserData(
                        uid = user.uid,
                        email = email.trim(),
                        displayName = displayName.trim(),
                    )
                )

                authRepo.sendEmailVerification()
                _events.send(AuthEvent.SignupSuccess)
            } catch (e: CancellationException) {
                throw e
            } catch (e: AuthException) {
                if(accountCreated){
                    authRepo.rollbackSignup()
                }

                _events.send(AuthEvent.Error(e.toUserMessage()))
            } catch (e: Exception) {
                if(accountCreated){
                    authRepo.rollbackSignup()
                }

                _events.send(AuthEvent.Error("Đăng ký thất bại"))
            } finally {
                authRepo.logout()

                _uiState.update {
                    it.copy(
                        operation = AuthOperation.Idle,
                        authState = if (authRepo.getCurrentUser() == null) AuthState.Unauthenticated else it.authState,
                        profile = if (authRepo.getCurrentUser() == null) null else it.profile
                    )
                }
            }
        }
    }

    fun logout() {
        if (_uiState.value.isLoading) return

        authRepo.logout()
        _uiState.value = AuthUiState(authState = AuthState.Unauthenticated)
        _events.trySend(AuthEvent.LogoutSuccess)
    }
}
