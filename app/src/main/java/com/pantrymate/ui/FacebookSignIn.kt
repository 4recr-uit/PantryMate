package com.pantrymate.ui

import androidx.activity.result.contract.ActivityResultContracts
import androidx.fragment.app.Fragment
import com.facebook.CallbackManager
import com.facebook.FacebookCallback
import com.facebook.FacebookException
import com.facebook.FacebookSdk
import com.facebook.login.LoginManager
import com.facebook.login.LoginResult
import com.pantrymate.Language
import com.pantrymate.R
import com.pantrymate.viewmodel.AuthOperation
import com.pantrymate.viewmodel.AuthState
import com.pantrymate.viewmodel.AuthViewModel

/** Registers before Fragment creation; Facebook SDK initialization stays lazy. */
internal class FacebookSignIn(private val fragment: Fragment, private val auth: () -> AuthViewModel) {
    private val provider = "facebook.com"
    private var callbacks: CallbackManager? = null
    private val launcher = fragment.registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (auth().uiState.value.authState is AuthState.Authenticated) return@registerForActivityResult
        try {
            val manager = manager()
            // Restore an in-flight picker after process recreation as well.
            if (auth().uiState.value.operation == AuthOperation.Idle) auth().beginSocialSignIn(provider)
            manager.createLogInActivityResultContract(callbacks).parseResult(result.resultCode, result.data)
        } catch (_: Exception) { fail(R.string.facebook_sign_in_failed) }
    }

    @Suppress("DEPRECATION")
    private fun manager(): LoginManager {
        val context = fragment.requireContext()
        check(context.getString(R.string.facebook_app_id).let { it != "0" && it.isNotBlank() } &&
            context.getString(R.string.facebook_client_token).isNotBlank())
        if (!FacebookSdk.isInitialized()) FacebookSdk.sdkInitialize(context.applicationContext)
        FacebookSdk.fullyInitialize()
        val manager = LoginManager.getInstance()
        val callbackManager = callbacks ?: CallbackManager.Factory.create().also { callbacks = it }
        manager.registerCallback(callbackManager, object : FacebookCallback<LoginResult> {
            override fun onSuccess(result: LoginResult) {
                if ("email" !in result.accessToken.permissions) {
                    manager.logOut()
                    fail(R.string.facebook_email_required)
                } else auth().loginFacebook(result.accessToken.token)
            }
            override fun onCancel() { auth().cancelSocialSignIn(provider) }
            override fun onError(error: FacebookException) { fail(R.string.facebook_sign_in_failed) }
        })
        return manager
    }

    private fun fail(message: Int) = auth().cancelSocialSignIn(provider, Language.text(message))

    fun launch() {
        if (!auth().beginSocialSignIn(provider)) return
        val context = fragment.requireContext()
        if (context.getString(R.string.facebook_app_id) == "0" || context.getString(R.string.facebook_client_token).isBlank()) {
            fail(R.string.facebook_setup_error)
            return
        }
        try {
            val manager = manager()
            manager.logOut()
            val contract = manager.createLogInActivityResultContract(callbacks)
            launcher.launch(contract.createIntent(context, listOf("public_profile", "email")))
        } catch (_: Exception) { fail(R.string.facebook_sign_in_failed) }
    }
}
