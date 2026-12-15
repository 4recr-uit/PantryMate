package com.pantrymate.ui.auth

import android.os.Bundle
import androidx.fragment.app.Fragment
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import com.pantrymate.R
import com.pantrymate.viewmodel.AuthViewModel
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import com.pantrymate.databinding.FragmentSignupBinding
import com.pantrymate.viewmodel.AuthEvent
import kotlinx.coroutines.launch

class SignUpFragment : Fragment() {
    private var _binding: FragmentSignupBinding? = null
    private val binding get() = _binding!!

    private val authViewModel: AuthViewModel by activityViewModels()

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        _binding = FragmentSignupBinding.inflate(inflater, container, false)

        return binding.root
    }

    override fun onViewCreated(
        view: View,
        savedInstanceState: Bundle?
    ) {
        super.onViewCreated(view, savedInstanceState)

        binding.signupBtn.setOnClickListener {
            val email = binding.emailEdt.text.toString()
            val password = binding.passwordEdt.text.toString()
            val confirm_password = binding.confirmPasswordEdt.text.toString()

            if(password != confirm_password){
                Toast.makeText(
                    requireContext(),
                    "Xác nhận mật khẩu không giống với mật khẩu",
                    Toast.LENGTH_SHORT
                ).show()
                return@setOnClickListener
            }

            authViewModel.signup(email, password)
        }

        binding.hasAccountTxt.setOnClickListener {
            findNavController().navigate(R.id.action_signup_to_login)
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    authViewModel.uiState.collect { state ->
                        binding.loadingOverlay.visibility =
                            if (state.isLoading) View.VISIBLE else View.GONE
                    }
                }

                launch {
                    authViewModel.events.collect { event ->
                        when (event) {
                            AuthEvent.SignupSuccess -> {
                                Toast.makeText(
                                    requireContext(),
                                    "Đăng kí thành công",
                                    Toast.LENGTH_SHORT
                                ).show()

                                findNavController().navigate(R.id.action_signup_to_login)
                            }

                            is AuthEvent.Error -> {
                                Toast.makeText(
                                    requireContext(),
                                    event.message,
                                    Toast.LENGTH_SHORT
                                ).show()
                            }

                            else -> Unit
                        }
                    }
                }
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}