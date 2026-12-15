package com.pantrymate.ui.auth

import android.os.Bundle
import androidx.fragment.app.Fragment
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import com.pantrymate.R
import com.pantrymate.databinding.FragmentLoginBinding
import com.pantrymate.viewmodel.AuthViewModel
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import com.pantrymate.viewmodel.AuthEvent
import kotlinx.coroutines.launch

class LoginFragment : Fragment() {
    private var _binding: FragmentLoginBinding? = null
    private val binding get() = _binding!!

    private val authViewModel: AuthViewModel by activityViewModels()

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        _binding = FragmentLoginBinding.inflate(inflater, container, false)

        return binding.root
    }

    override fun onViewCreated(
        view: View,
        savedInstanceState: Bundle?
    ) {
        super.onViewCreated(view, savedInstanceState)

        binding.loginBtn.setOnClickListener {
            val email = binding.emailEdt.text.toString()
            val password = binding.passwordEdt.text.toString()

            authViewModel.login(email, password)
        }

        binding.noAccountTxt.setOnClickListener {
            findNavController().navigate(R.id.action_login_to_signup)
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
                            AuthEvent.LoginSuccess -> {
                                Toast.makeText(
                                    requireContext(),
                                    "Đăng nhập thành công",
                                    Toast.LENGTH_SHORT
                                ).show()
                                findNavController().navigate(R.id.action_logged_in)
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