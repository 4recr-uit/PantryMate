package com.pantrymate

import android.os.Bundle
import androidx.activity.viewModels
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.NavHostFragment
import androidx.navigation.navOptions
import com.pantrymate.databinding.ActivityMainBinding
import com.pantrymate.viewmodel.AuthState
import com.pantrymate.viewmodel.AuthViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class MainActivity : FragmentActivity() {
    private lateinit var binding: ActivityMainBinding
    private val authViewModel: AuthViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        checkInitialAuthState()
    }

    private fun checkInitialAuthState() {
        lifecycleScope.launch {
            val state = authViewModel.uiState.first {
                it.authState != AuthState.Initializing
            }

            val destination = when (state.authState) {
                is AuthState.Authenticated -> R.id.homeFragment
                AuthState.Unauthenticated -> R.id.loginFragment
                AuthState.Initializing -> return@launch
            }

            val navHost = supportFragmentManager
                .findFragmentById(R.id.nav_host) as NavHostFragment

            navHost.navController.navigate(
                destination,
                null,
                navOptions {
                    popUpTo(R.id.splashFragment) {
                        inclusive = true
                    }
                }
            )
        }
    }
}