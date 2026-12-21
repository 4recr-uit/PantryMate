package com.pantrymate.data.model

import com.pantrymate.Language
import com.pantrymate.R
sealed class AuthException(message: String) : Exception(message) {
    data object InvalidEmail : AuthException("")
    data object InvalidCredentials : AuthException("")
    data object EmailAlreadyInUse : AuthException("")
    data object WeakPassword : AuthException("")
    data object NetworkError : AuthException("")
    data object TooManyRequests : AuthException("")
    data object UserDisabled : AuthException("")
    data object DifferentProvider : AuthException("")
    data object GoogleSetup : AuthException("")
    data object GoogleUnavailable : AuthException("")
    data object FacebookEmailRequired : AuthException("")
    data object Unknown : AuthException("")
}

fun AuthException.toUserMessage(): String {
    return when (this) {
        AuthException.InvalidEmail ->
            Language.text(R.string.auth_invalid_email)

        AuthException.InvalidCredentials ->
            Language.text(R.string.auth_credentials)

        AuthException.EmailAlreadyInUse ->
            Language.text(R.string.auth_email_used)

        AuthException.WeakPassword ->
            Language.text(R.string.auth_weak)

        AuthException.NetworkError ->
            Language.text(R.string.auth_network)

        AuthException.TooManyRequests ->
            Language.text(R.string.auth_many)

        AuthException.UserDisabled ->
            Language.text(R.string.auth_disabled)

        AuthException.DifferentProvider -> Language.text(R.string.google_existing_account)
        AuthException.GoogleSetup -> Language.text(R.string.google_setup_error)
        AuthException.GoogleUnavailable -> Language.text(R.string.google_unavailable)
        AuthException.FacebookEmailRequired -> Language.text(R.string.facebook_email_required)
        AuthException.Unknown ->
            Language.text(R.string.auth_unknown)
    }
}