package com.pantrymate.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pantrymate.data.model.UserData
import com.pantrymate.data.repo.AuthRepo
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlin.coroutines.cancellation.CancellationException

class AuthViewModel: ViewModel() {
    private val repo = AuthRepo()

    private val _authState = MutableStateFlow<AuthState>(AuthState.Initializing)
    private val _isLoading = MutableStateFlow(false)
    private val _user = MutableStateFlow<UserData?>(null)
    private val _error = MutableStateFlow<String?>(null)
    private var profileJob: Job? = null

    val authState = _authState.asStateFlow()
    val isLoading = _isLoading.asStateFlow()
    val user = _user.asStateFlow()
    val error = _error.asStateFlow()

    private val authListener = repo.observeAuthState { uid ->
        profileJob?.cancel()

        _user.value = null
        if(uid == null){
            _authState.value = AuthState.Unauthenticated
        }else{
            _authState.value = AuthState.Authenticated(uid)
            loadUserProfile(uid)
        }
    }

    fun login(email: String, password: String){
        if(_isLoading.value) return

        if(email.isBlank() || password.isBlank()){
            _error.value = "Vui lòng nhập đầy đủ thông tin"
            return
        }

        viewModelScope.launch {
            _isLoading.value = true
            _error.value = null

            try {
                repo.login(email.trim(), password)

            } catch (e: CancellationException) {
                throw e

            } catch (e: Exception) {
                _error.value = "Đăng nhập thất bại"

            } finally {
                _isLoading.value = false
            }
        }
    }

    private fun loadUserProfile(uid: String) {
        profileJob = viewModelScope.launch {
            try {
                _user.value = repo.getUserProfile(uid)

            } catch (e: CancellationException) {
                throw e

            } catch (e: Exception) {
                _error.value = "Không thể lấy thông tin người dùng"
            }
        }
    }

    fun logout() {
        if (_isLoading.value) return

        profileJob?.cancel()
        repo.logout()

        _user.value = null
        _error.value = null
    }

    override fun onCleared() {
        repo.removeAuthListener(authListener)
        super.onCleared()
    }
}