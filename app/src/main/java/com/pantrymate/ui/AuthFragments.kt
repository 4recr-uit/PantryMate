package com.pantrymate.ui

import android.os.Bundle
import android.util.Patterns
import android.view.View
import android.widget.Toast
import androidx.core.view.isVisible
import androidx.fragment.app.activityViewModels
import androidx.navigation.fragment.findNavController
import androidx.appcompat.app.AlertDialog
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.pantrymate.MainActivity
import com.pantrymate.R
import com.pantrymate.databinding.*
import com.pantrymate.viewmodel.AuthEvent
import com.pantrymate.viewmodel.AuthState
import com.pantrymate.viewmodel.AuthViewModel
import kotlinx.coroutines.launch

class SplashFragment : BindingFragment<FragmentSplashBinding>(FragmentSplashBinding::inflate) {
    private val auth: AuthViewModel by activityViewModels()

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        if (!(requireActivity() as MainActivity).firebaseAvailable) {
            resetTo(R.id.loginFragment)
            return
        }
        observe {
            auth.uiState.collect { state ->
                if (!state.isLoading) when (state.authState) {
                    is AuthState.Authenticated -> {
                        val profile = requireNotNull(state.profile)
                        vm.authenticated(profile.displayName, profile.email, profile.uid)
                        resetTo(R.id.kitchenListFragment)
                    }

                    AuthState.Unauthenticated -> resetTo(R.id.loginFragment)
                    else -> Unit
                }
            }
        }
    }
}

class LoginFragment : BindingFragment<FragmentLoginBinding>(FragmentLoginBinding::inflate) {
    private val auth: AuthViewModel by activityViewModels()
    private val facebook = FacebookSignIn(this) { auth }
    private var resetDialog: AlertDialog? = null

    private fun showPasswordReset() {
        val form = DialogResetPasswordBinding.inflate(layoutInflater)
        form.email.setText(binding.email.text)
        val dialog = MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.reset_password)
            .setView(form.root)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.send_reset_link, null)
            .create()
        resetDialog = dialog
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val email = form.email.text.toString().trim()
                if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
                    form.emailLayout.error = getString(R.string.invalid_email)
                } else {
                    binding.error.isVisible = false
                    auth.resetPassword(email)
                    dialog.dismiss()
                }
            }
        }
        dialog.show()
    }

    override fun onDestroyView() {
        resetDialog?.dismiss()
        resetDialog = null
        super.onDestroyView()
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        binding.alternate.setOnClickListener {
            go(R.id.signupFragment)
        }


        val available = (requireActivity() as MainActivity).firebaseAvailable
        binding.facebookSignIn.isEnabled = available
        binding.facebookSignIn.setOnClickListener {
            binding.error.isVisible = false
            facebook.launch()
        }
        binding.googleSignIn.isEnabled = available
        binding.googleSignIn.setOnClickListener {
            binding.error.isVisible = false
            startGoogleSignIn(auth)
        }
        binding.submit.isEnabled = available
        binding.forgotPassword.isEnabled = available
        binding.forgotPassword.setOnClickListener { showPasswordReset() }
        binding.resendVerification.setOnClickListener {
            binding.error.isVisible = false
            auth.resendVerification()
        }
        binding.checkVerification.setOnClickListener {
            binding.error.isVisible = false
            auth.checkVerification()
        }
        binding.useAnotherAccount.setOnClickListener {
            binding.password.text?.clear()
            binding.error.isVisible = false
            auth.logout()
        }

        if (!available) {
            binding.error.isVisible = true
            binding.error.setText(R.string.firebase_missing)
        }

        binding.submit.setOnClickListener {
            binding.error.isVisible = false
            binding.error.text = ""
            val email = binding.email.text.toString().trim()
            val password = binding.password.text.toString()

            binding.emailLayout.error = if (Patterns.EMAIL_ADDRESS.matcher(email).matches()) null
                else getString(R.string.invalid_email)

            binding.passwordLayout.error = if (password.length >= 6) null else getString(R.string.password_short)

            if (binding.emailLayout.error == null && binding.passwordLayout.error == null) {
                binding.error.isVisible = false
                auth.login(email, password)
            }
        }

        if (available) observe {
            launch {
                auth.uiState.collect { state ->
                    val pending = state.verificationEmail != null
                    binding.verificationPanel.isVisible = pending
                    binding.emailLayout.isVisible = !pending
                    binding.passwordLayout.isVisible = !pending
                    binding.submit.isVisible = !pending
                    binding.googleSignIn.isVisible = !pending
                    binding.facebookSignIn.isVisible = !pending
                    binding.forgotPassword.isVisible = !pending
                    binding.alternate.isVisible = !pending
                    binding.title.setText(if (pending) R.string.verify_email_title else R.string.welcome)
                    binding.description.isVisible = !pending
                    if (pending) {
                        binding.password.text?.clear()
                        binding.verificationHelp.text = getString(R.string.verify_email_help, state.verificationEmail)
                    }
                    binding.loading.isVisible = state.isLoading
                    binding.submit.isEnabled = !state.isLoading
                    binding.googleSignIn.isEnabled = !state.isLoading
                    binding.facebookSignIn.isEnabled = !state.isLoading
                    binding.alternate.isEnabled = !state.isLoading
                    binding.forgotPassword.isEnabled = !state.isLoading
                    binding.checkVerification.isEnabled = !state.isLoading
                    binding.resendVerification.isEnabled = !state.isLoading
                    binding.useAnotherAccount.isEnabled = !state.isLoading
                    if (!state.isLoading && state.authState is AuthState.Authenticated &&
                        findNavController().currentDestination?.id == R.id.loginFragment) {
                        val profile = requireNotNull(state.profile)
                        vm.authenticated(profile.displayName, profile.email, profile.uid)
                        resetTo(R.id.kitchenListFragment)
                    }
                }
            }
            launch {
                auth.events.collect { event ->
                    when (event) {
                        AuthEvent.PasswordResetSent -> Toast.makeText(requireContext(),
                            R.string.reset_password_sent, Toast.LENGTH_LONG).show()

                        AuthEvent.VerificationSent -> Toast.makeText(requireContext(),
                            R.string.verification_sent, Toast.LENGTH_LONG).show()

                        is AuthEvent.Error -> {
                            binding.error.text = event.message
                            binding.error.isVisible = true
                        }

                        else -> Unit
                    }
                }
            }
        }
    }
}

class SignupFragment : BindingFragment<FragmentSignupBinding>(FragmentSignupBinding::inflate) {
    private val auth: AuthViewModel by activityViewModels()
    private val facebook = FacebookSignIn(this) { auth }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        binding.alternate.setOnClickListener {
            if (!findNavController().popBackStack(
                    R.id.loginFragment,
                    false
                )
            ){
                resetTo(R.id.loginFragment)
            }
        }


        val available = (requireActivity() as MainActivity).firebaseAvailable
        binding.facebookSignIn.isEnabled = available
        binding.facebookSignIn.setOnClickListener {
            binding.error.isVisible = false
            facebook.launch()
        }
        binding.googleSignIn.isEnabled = available
        binding.googleSignIn.setOnClickListener {
            binding.error.isVisible = false
            startGoogleSignIn(auth)
        }
        binding.submit.isEnabled = available

        if (!available) {
            binding.error.isVisible = true
            binding.error.setText(R.string.firebase_missing)
        }

        binding.submit.setOnClickListener {
            binding.error.isVisible = false
            binding.error.text = ""
            val name = binding.name.text.toString().trim()
            val email = binding.email.text.toString().trim()
            val password = binding.password.text.toString()
            binding.nameLayout.error = if (name.isNotBlank()) null else getString(R.string.required)
            binding.emailLayout.error = if (Patterns.EMAIL_ADDRESS.matcher(email).matches()) null
                else getString(R.string.invalid_email)

            binding.passwordLayout.error = if (password.length >= 6) null else getString(R.string.password_short)
            binding.confirmLayout.error =
                if (binding.confirm.text.toString() == password) null else getString(R.string.password_mismatch)

            if (listOf(
                    binding.nameLayout,
                    binding.emailLayout,
                    binding.passwordLayout,
                    binding.confirmLayout
                ).none { it.error != null }
            ) {
                binding.error.isVisible = false
                auth.signup(email, password, name)
            }
        }
        if (available) observe {
            launch {
                auth.uiState.collect { state ->
                    binding.loading.isVisible = state.isLoading
                    binding.submit.isEnabled = !state.isLoading
                    binding.googleSignIn.isEnabled = !state.isLoading
                    binding.facebookSignIn.isEnabled = !state.isLoading
                    binding.alternate.isEnabled = !state.isLoading
                    if (!state.isLoading && state.authState is AuthState.Authenticated &&
                        findNavController().currentDestination?.id == R.id.signupFragment) {
                        val profile = requireNotNull(state.profile)
                        vm.authenticated(profile.displayName, profile.email, profile.uid)
                        resetTo(R.id.kitchenListFragment)
                    }
                }
            }
            launch {
                auth.events.collect { event ->
                    when (event) {
                        AuthEvent.SignupSuccess -> {
                            Toast.makeText(
                                requireContext(),
                                R.string.signup_success,
                                Toast.LENGTH_LONG
                            ).show()
                            resetTo(R.id.loginFragment)
                        }

                        is AuthEvent.SignupVerificationPending -> {
                            Toast.makeText(requireContext(), event.message, Toast.LENGTH_LONG).show()
                            resetTo(R.id.loginFragment)
                        }

                        is AuthEvent.Error -> {
                            binding.error.text = event.message
                            binding.error.isVisible = true
                        }

                        else -> Unit
                    }
                }
            }
        }
    }
}
