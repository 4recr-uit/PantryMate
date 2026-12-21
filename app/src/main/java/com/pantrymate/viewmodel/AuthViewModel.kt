package com.pantrymate.viewmodel

import com.pantrymate.Language
import com.pantrymate.R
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
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.Job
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

    private var authJob: Job? = null
    private var profileJob: Job? = null
    fun retrySession() {
        if (!_uiState.value.isLoading) observeAuth()
    }

    init {
        observeAuth()
    }

    private fun observeAuth() {
        authJob?.cancel()
        authJob = viewModelScope.launch {
            authRepo.observeAuthState().collectLatest { uid ->
                if (_uiState.value.operation != AuthOperation.Idle) return@collectLatest
                if (uid == null) {
                    profileJob?.cancel()
                    _uiState.update { it.copy(authState = AuthState.Unauthenticated, profile = null, verificationEmail = null) }
                } else if (_uiState.value.profile?.uid != uid) {
                    try {
                        val current = checkNotNull(authRepo.getCurrentUser())
                        acceptUser(if (current.isEmailVerify) authRepo.reloadCurrentUser() else current)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        if (e == AuthException.NetworkError || e is FirebaseFirestoreException && e.code in setOf(
                                FirebaseFirestoreException.Code.UNAVAILABLE,
                                FirebaseFirestoreException.Code.DEADLINE_EXCEEDED
                            )) return@collectLatest
                        authRepo.logout()
                        _uiState.update { it.copy(authState = AuthState.Unauthenticated, profile = null, verificationEmail = null) }
                        _events.send(AuthEvent.Error(Language.text(R.string.auth_profile_error)))
                    }
                } else if (profileJob?.isActive != true) watchProfile(uid)
            }
        }
    }

    private suspend fun acceptUser(user: AuthUser) {
        if (!user.isEmailVerify) {
            _uiState.update { it.copy(authState = AuthState.Unauthenticated, profile = null,
                verificationEmail = user.email.orEmpty()) }
            return
        }
        val profile = profileRepo.getProfile(user.uid) ?: if (user.providers.any { it == "google.com" || it == "facebook.com" }) {
            profileRepo.ensureProfile(UserData(uid = user.uid, email = user.email.orEmpty(),
                displayName = user.displayName.trim().ifBlank { user.email.orEmpty().substringBefore("@").ifBlank { "PantryMate" } }.take(80)))
        } else error("Missing user profile")
        _uiState.update { it.copy(authState = AuthState.Authenticated(user.uid), profile = profile,
            verificationEmail = null) }
        watchProfile(user.uid)
    }

    private fun watchProfile(uid: String) {
        profileJob?.cancel()
        profileJob = viewModelScope.launch {
            try {
                profileRepo.observeProfile(uid).collect { profile ->
                    if (profile != null && authRepo.getCurrentUser()?.uid == uid && _uiState.value.profile?.uid == uid) {
                        _uiState.update { it.copy(profile = profile) }
                    }
                }
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { /* Keep the current profile; retrySession restarts this listener. */ }
        }
    }

    fun updateAvatar(avatarId: Int, done: (String?) -> Unit) {
        if (_uiState.value.isLoading) return
        val uid = _uiState.value.profile?.uid ?: return done(Language.text(R.string.avatar_save_failed))
        if (avatarId !in 0..10) return done(Language.text(R.string.avatar_save_failed))
        _uiState.update { it.copy(operation = AuthOperation.UpdateAvatar) }
        viewModelScope.launch {
            val error = try {
                check(authRepo.getCurrentUser()?.uid == uid)
                profileRepo.updateAvatar(uid, avatarId)
                watchProfile(uid)
                null
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { Language.text(R.string.avatar_save_failed) }
            finally { finishOperation() }
            if (_uiState.value.profile?.uid == uid) done(error)
        }
    }

    private fun emailOperation(operation: AuthOperation, action: suspend () -> Unit) {
        if (_uiState.value.isLoading) return
        _uiState.update { it.copy(operation = operation) }
        viewModelScope.launch {
            try {
                action()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (e == AuthException.UserDisabled || e == AuthException.InvalidCredentials) authRepo.logout()
                _events.send(AuthEvent.Error(if (e is AuthException) e.toUserMessage()
                    else Language.text(R.string.auth_request_error)))
            } finally {
                finishOperation()
            }
        }
    }

    fun resetPassword(email: String) = emailOperation(AuthOperation.ResetPassword) {
        authRepo.sendPasswordResetEmail(email.trim())
        _events.send(AuthEvent.PasswordResetSent)
    }

    fun resendVerification() {
        if (_uiState.value.verificationEmail == null) return
        emailOperation(AuthOperation.SendVerification) {
            authRepo.sendEmailVerification()
            _events.send(AuthEvent.VerificationSent)
        }
    }

    fun checkVerification() {
        if (_uiState.value.verificationEmail == null) return
        emailOperation(AuthOperation.CheckVerification) {
            val user = authRepo.reloadCurrentUser()
            acceptUser(user)
            if (!user.isEmailVerify) _events.send(AuthEvent.Error(Language.text(R.string.auth_not_verified)))
        }
    }

    private fun validCredentials(email: String, password: String): Boolean {
        if (_uiState.value.isLoading) return false
        if (email.isNotBlank() && password.isNotBlank()) return true
        _events.trySend(AuthEvent.Error(Language.text(R.string.auth_required)))
        return false
    }

    private fun finishOperation() {
        val signedOut = authRepo.getCurrentUser() == null
        _uiState.update {
            if (signedOut) AuthUiState(authState = AuthState.Unauthenticated)
            else it.copy(operation = AuthOperation.Idle)
        }
    }

    fun login(email: String, password: String) {
        if (!validCredentials(email, password)) return

        _uiState.update {
            it.copy(operation = AuthOperation.Login)
        }

        viewModelScope.launch {
            try {
                val user = authRepo.login(email.trim(), password)

                acceptUser(user)
            } catch (e: CancellationException) {
                throw e
            } catch (e: AuthException) {
                authRepo.logout()
                _events.send(AuthEvent.Error(e.toUserMessage()))
            } catch (e: Exception) {
                authRepo.logout()
                _events.send(AuthEvent.Error(Language.text(R.string.auth_login_failed)))
            } finally {
                finishOperation()
            }
        }
    }

    val canChangePassword get() = authRepo.getCurrentUser()?.providers?.contains("password") == true

    fun beginGoogleSignIn() = beginSocialSignIn("google.com")
    fun cancelGoogleSignIn(message: String? = null) = cancelSocialSignIn("google.com", message)
    fun loginGoogle(idToken: String) = loginSocial("google.com") { authRepo.loginGoogle(idToken) }
    fun loginFacebook(accessToken: String) = loginSocial("facebook.com") { authRepo.loginFacebook(accessToken) }

    fun beginSocialSignIn(provider: String): Boolean {
        require(provider == "google.com" || provider == "facebook.com")
        if (_uiState.value.isLoading) return false
        _uiState.update { it.copy(operation = AuthOperation.SocialPicker(provider)) }
        return true
    }

    fun cancelSocialSignIn(provider: String, message: String? = null) {
        if (_uiState.value.operation != AuthOperation.SocialPicker(provider)) return
        finishOperation()
        if (message != null) _events.trySend(AuthEvent.Error(message))
    }

    private fun loginSocial(provider: String, signIn: suspend () -> AuthUser) {
        if (_uiState.value.operation != AuthOperation.SocialPicker(provider)) return
        _uiState.update { it.copy(operation = AuthOperation.SocialLogin(provider)) }
        viewModelScope.launch {
            try {
                signIn()
                val user = authRepo.reloadCurrentUser()
                if (user.email.isNullOrBlank()) throw if (provider == "facebook.com") AuthException.FacebookEmailRequired else AuthException.InvalidEmail
                acceptUser(user)
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                authRepo.logout()
                _uiState.update { it.copy(authState = AuthState.Unauthenticated, profile = null, verificationEmail = null) }
                val message = when {
                    provider == "facebook.com" && e == AuthException.GoogleSetup -> Language.text(R.string.facebook_setup_error)
                    e is AuthException -> e.toUserMessage()
                    else -> Language.text(if (provider == "facebook.com") R.string.facebook_sign_in_failed else R.string.google_sign_in_failed)
                }
                _events.send(AuthEvent.Error(message))
            } finally { finishOperation() }
        }
    }

    fun signup(email: String, password: String, displayName: String = "") {
        if (!validCredentials(email, password)) return
        if (password.length < 6) {
            _events.trySend(AuthEvent.Error(Language.text(R.string.auth_password_short)))
            return
        }

        _uiState.update {
            it.copy(operation = AuthOperation.Signup)
        }

        viewModelScope.launch {
            var accountCreated = false
            var profileCreated = false

            try {
                val user = authRepo.signup(email.trim(), password)
                accountCreated = true

                profileRepo.createProfile(
                    UserData(
                        uid = user.uid,
                        email = email.trim(),
                        displayName = displayName.trim(),
                    )
                )
                profileCreated = true

                authRepo.sendEmailVerification()
                _events.send(AuthEvent.SignupSuccess)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val message = if (e is AuthException) e.toUserMessage() else Language.text(R.string.auth_signup_failed)
                if (profileCreated) {
                    _events.send(AuthEvent.SignupVerificationPending(Language.text(R.string.auth_signup_pending, message)))
                } else {
                    if (accountCreated) authRepo.rollbackSignup()
                    _events.send(AuthEvent.Error(message))
                }
            } finally {
                authRepo.logout()

                finishOperation()
            }
        }
    }

    fun updateAccount(name: String?, currentPassword: String = "", newPassword: String = "", done: (String?) -> Unit) {
        if (_uiState.value.isLoading) return
        val profile = _uiState.value.profile ?: return
        if (name == null && !canChangePassword) return done(Language.text(R.string.social_password_help))
        if (name != null && (name.trim().isEmpty() || name.trim().length > 80)) return done(Language.text(R.string.account_name_invalid))
        if (name == null && (currentPassword.isEmpty() || newPassword.length < 6 || currentPassword == newPassword))
            return done(Language.text(R.string.account_password_invalid))
        _uiState.update { it.copy(operation = AuthOperation.UpdateAccount) }
        viewModelScope.launch {
            val error = try {
                check(authRepo.getCurrentUser()?.uid == profile.uid)
                if (name != null) {
                    val value = name.trim()
                    profileRepo.updateName(profile.uid, value)
                    if (_uiState.value.profile?.uid == profile.uid) _uiState.update {
                        it.copy(profile = it.profile?.copy(displayName = value))
                    }
                } else authRepo.changePassword(currentPassword, newPassword)
                null
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                if (e is AuthException) e.toUserMessage() else Language.text(R.string.account_update_error)
            } finally { finishOperation() }
            if (_uiState.value.profile?.uid == profile.uid) done(error)
        }
    }

    fun logout() {
        if (_uiState.value.isLoading) return

        profileJob?.cancel()
        authRepo.logout()
        _uiState.value = AuthUiState(authState = AuthState.Unauthenticated, operation = AuthOperation.Logout)
        _events.trySend(AuthEvent.LogoutSuccess)
        viewModelScope.launch {
            try { kotlinx.coroutines.withTimeoutOrNull(5_000) { authRepo.clearCredentialState() } }
            catch (e: CancellationException) { throw e }
            catch (_: Exception) { /* Firebase session is already signed out. */ }
            finally { finishOperation() }
        }
    }
}
