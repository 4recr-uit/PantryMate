package com.pantrymate.ui

import android.os.Bundle
import android.util.Patterns
import android.view.View
import androidx.core.view.isVisible
import androidx.fragment.app.activityViewModels
import androidx.navigation.fragment.findNavController
import com.pantrymate.MainActivity
import com.pantrymate.R
import com.pantrymate.databinding.*
import com.pantrymate.viewmodel.AuthState
import com.pantrymate.viewmodel.AuthViewModel
import kotlinx.coroutines.launch

class SplashFragment : BindingFragment<FragmentSplashBinding>(FragmentSplashBinding::inflate) {
    private val auth: AuthViewModel by activityViewModels()
    override fun onViewCreated(view: View,savedInstanceState: Bundle?) {
        if(!(requireActivity() as MainActivity).firebaseAvailable) { resetTo(R.id.loginFragment); return }
        observe { auth.authState.collect { state -> when(state) { is AuthState.Authenticated -> resetTo(R.id.kitchenListFragment); AuthState.Unauthenticated -> resetTo(R.id.loginFragment); else -> Unit } } }
    }
}
class LoginFragment : BindingFragment<FragmentLoginBinding>(FragmentLoginBinding::inflate) {
    private val auth: AuthViewModel by activityViewModels()
    override fun onViewCreated(view: View,savedInstanceState: Bundle?) {
        binding.alternate.setOnClickListener { go(R.id.signupFragment) }
        binding.demo.setOnClickListener { vm.demo(); resetTo(R.id.kitchenListFragment) }
        val available=(requireActivity() as MainActivity).firebaseAvailable
        binding.submit.isEnabled=available
        if(!available) { binding.error.isVisible=true; binding.error.setText(R.string.firebase_missing) }
        binding.submit.setOnClickListener {
            val email=binding.email.text.toString().trim(); val password=binding.password.text.toString()
            binding.emailLayout.error=if(Patterns.EMAIL_ADDRESS.matcher(email).matches()) null else getString(R.string.invalid_email)
            binding.passwordLayout.error=if(password.length>=6) null else getString(R.string.password_short)
            if(binding.emailLayout.error==null && binding.passwordLayout.error==null) auth.login(email,password)
        }
        if(available) observe {
            launch { auth.isLoading.collect { loading -> binding.loading.isVisible=loading; binding.submit.isEnabled=!loading; binding.alternate.isEnabled=!loading; binding.demo.isEnabled=!loading } }
            launch { auth.error.collect { error -> binding.error.isVisible=!error.isNullOrBlank(); binding.error.setText(R.string.auth_error) } }
            launch { auth.authState.collect { if(it is AuthState.Authenticated) { vm.authenticated("",binding.email.text.toString()); resetTo(R.id.kitchenListFragment) } } }
        }
    }
}
/** Existing code has no registration use case. This screen explicitly creates a demo session only. */
class SignupFragment : BindingFragment<FragmentSignupBinding>(FragmentSignupBinding::inflate) {
    override fun onViewCreated(view: View,savedInstanceState: Bundle?) {
        binding.submit.setText(R.string.demo_signup)
        binding.alternate.setOnClickListener { if(!findNavController().popBackStack(R.id.loginFragment,false)) resetTo(R.id.loginFragment) }
        binding.demo.setOnClickListener { vm.demo(); resetTo(R.id.kitchenListFragment) }
        binding.submit.setOnClickListener {
            val name=binding.name.text.toString().trim(); val email=binding.email.text.toString().trim(); val password=binding.password.text.toString()
            binding.nameLayout.error=if(name.isNotBlank()) null else getString(R.string.required)
            binding.emailLayout.error=if(Patterns.EMAIL_ADDRESS.matcher(email).matches()) null else getString(R.string.invalid_email)
            binding.passwordLayout.error=if(password.length>=6) null else getString(R.string.password_short)
            binding.confirmLayout.error=if(binding.confirm.text.toString()==password) null else getString(R.string.password_mismatch)
            if(listOf(binding.nameLayout,binding.emailLayout,binding.passwordLayout,binding.confirmLayout).none { it.error!=null }) { vm.demo(name,email); resetTo(R.id.kitchenListFragment) }
        }
    }
}
