package com.pantrymate.ui

import android.app.Activity
import android.content.MutableContextWrapper
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialProviderConfigurationException
import androidx.credentials.exceptions.NoCredentialException
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.pantrymate.Language
import com.pantrymate.R
import com.pantrymate.data.model.AuthException
import com.pantrymate.data.model.toUserMessage
import com.pantrymate.viewmodel.AuthViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private suspend fun googleToken(activity: Activity): String? {
    // This resource is generated only after Google OAuth is configured in google-services.json.
    val resource = activity.resources.getIdentifier("default_web_client_id", "string", activity.packageName)
    if (resource == 0) throw AuthException.GoogleSetup
    val clientId = activity.getString(resource)
    if (clientId.isBlank()) throw AuthException.GoogleSetup
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(GetSignInWithGoogleOption.Builder(clientId).build()).build()
    val credential = try {
        CredentialManager.create(activity.applicationContext).getCredential(MutableContextWrapper(activity), request).credential
    } catch (_: GetCredentialCancellationException) { return null }
    catch (_: GetCredentialProviderConfigurationException) { throw AuthException.GoogleSetup }
    catch (_: NoCredentialException) { throw AuthException.GoogleUnavailable }
    if (credential !is CustomCredential || credential.type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL)
        throw AuthException.GoogleUnavailable
    return GoogleIdTokenCredential.createFrom(credential.data).idToken
}

internal fun Fragment.startGoogleSignIn(auth: AuthViewModel) {
    if (!auth.beginGoogleSignIn()) return
    val activity = requireActivity()
    // Cancel the picker with this view. Firebase sign-in, once started, belongs to the ViewModel.
    viewLifecycleOwner.lifecycleScope.launch {
        try {
            val token = googleToken(activity)
            if (token == null) auth.cancelGoogleSignIn() else auth.loginGoogle(token)
        } catch (e: CancellationException) {
            auth.cancelGoogleSignIn()
            throw e
        } catch (e: Exception) {
            auth.cancelGoogleSignIn(if (e is AuthException) e.toUserMessage() else Language.text(R.string.google_sign_in_failed))
        }
    }
}
