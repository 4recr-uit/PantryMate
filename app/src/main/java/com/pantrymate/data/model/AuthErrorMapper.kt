package com.pantrymate.data.model

import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.FirebaseAuthException

object AuthErrorMapper {
    fun map(exception: Exception): AuthException {
        return when (exception) {

            is FirebaseNetworkException ->
                AuthException.NetworkError

            is FirebaseTooManyRequestsException ->
                AuthException.TooManyRequests

            is FirebaseAuthException -> {
                when (exception.errorCode) {
                    "ERROR_INVALID_EMAIL" ->
                        AuthException.InvalidEmail

                    "ERROR_USER_NOT_FOUND",
                    "ERROR_USER_TOKEN_EXPIRED",
                    "ERROR_INVALID_USER_TOKEN",
                    "ERROR_WRONG_PASSWORD",
                    "ERROR_INVALID_CREDENTIAL" ->
                        AuthException.InvalidCredentials

                    "ERROR_EMAIL_ALREADY_IN_USE" ->
                        AuthException.EmailAlreadyInUse

                    "ERROR_WEAK_PASSWORD" ->
                        AuthException.WeakPassword

                    "ERROR_USER_DISABLED" ->
                        AuthException.UserDisabled

                    "ERROR_TOO_MANY_REQUESTS" ->
                        AuthException.TooManyRequests

                    else ->
                        AuthException.Unknown
                }
            }

            else -> AuthException.Unknown
        }
    }
}
