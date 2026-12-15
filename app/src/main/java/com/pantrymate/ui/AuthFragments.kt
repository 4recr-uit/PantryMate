package com.pantrymate.ui

import android.os.Bundle
import android.util.Patterns
import android.view.View
import android.widget.Toast
import androidx.core.view.isVisible
import androidx.fragment.app.activityViewModels
import androidx.navigation.fragment.findNavController
import com.google.firebase.auth.FirebaseAuth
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
                        val user = FirebaseAuth.getInstance().currentUser
                        vm.authenticated(user?.displayName.orEmpty(), user?.email.orEmpty())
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

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        binding.alternate.setOnClickListener {
            go(R.id.signupFragment)
        }

        binding.demo.setOnClickListener {
            vm.demo(); resetTo(R.id.kitchenListFragment)
        }

        val available = (requireActivity() as MainActivity).firebaseAvailable
        binding.submit.isEnabled = available

        if (!available) {
            binding.error.isVisible = true
            binding.error.setText(R.string.firebase_missing)
        }

        binding.submit.setOnClickListener {
            val email = binding.email.text.toString().trim()
            val password = binding.password.text.toString()

            binding.emailLayout.error = if (Patterns.EMAIL_ADDRESS.matcher(email)
                    .matches()
            ) null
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
                    binding.loading.isVisible = state.isLoading
                    binding.submit.isEnabled = !state.isLoading
                    binding.alternate.isEnabled = !state.isLoading
                    binding.demo.isEnabled = !state.isLoading
                }
            }
            launch {
                auth.events.collect { event ->
                    when (event) {
                        AuthEvent.LoginSuccess -> {
                            val user = FirebaseAuth.getInstance().currentUser
                            vm.authenticated(user?.displayName.orEmpty(), user?.email.orEmpty())
                            resetTo(R.id.kitchenListFragment)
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

class SignupFragment : BindingFragment<FragmentSignupBinding>(FragmentSignupBinding::inflate) {
    private val auth: AuthViewModel by activityViewModels()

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

        binding.demo.setOnClickListener {
            vm.demo()
            resetTo(R.id.kitchenListFragment)
        }

        val available = (requireActivity() as MainActivity).firebaseAvailable
        binding.submit.isEnabled = available

        if (!available) {
            binding.error.isVisible = true
            binding.error.setText(R.string.firebase_missing)
        }

        binding.submit.setOnClickListener {
            val name = binding.name.text.toString().trim()
            val email = binding.email.text.toString().trim()
            val password = binding.password.text.toString()
            binding.nameLayout.error = if (name.isNotBlank()) null else getString(R.string.required)
            binding.emailLayout.error = if (Patterns.EMAIL_ADDRESS.matcher(email)
                    .matches()
            ) null else getString(R.string.invalid_email)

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
                    binding.alternate.isEnabled = !state.isLoading
                    binding.demo.isEnabled = !state.isLoading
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
