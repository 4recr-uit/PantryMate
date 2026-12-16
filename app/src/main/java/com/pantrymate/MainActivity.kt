package com.pantrymate

import android.os.Bundle
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.NavHostFragment
import androidx.navigation.ui.setupWithNavController
import com.google.firebase.FirebaseApp
import com.pantrymate.databinding.ActivityMainBinding
import com.pantrymate.viewmodel.AuthState
import com.pantrymate.viewmodel.AuthViewModel
import com.pantrymate.viewmodel.PantryViewModel
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {
    val auth_view_model: AuthViewModel by viewModels()
    private val pantry: PantryViewModel by viewModels()
    val firebaseAvailable get() = FirebaseApp.getApps(this).isNotEmpty()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { view, insets ->
            val bars =
                insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            val keyboard = insets.getInsets(WindowInsetsCompat.Type.ime())
            view.setPadding(bars.left, bars.top, bars.right, maxOf(bars.bottom, keyboard.bottom))
            insets
        }

        val nav =
            (supportFragmentManager.findFragmentById(R.id.navHost) as NavHostFragment).navController

        binding.bottomNavigation.setupWithNavController(nav)
        binding.bottomNavigation.setOnItemReselectedListener { }
        nav.addOnDestinationChangedListener { _, destination, _ ->
            binding.bottomNavigation.isVisible = destination.id in setOf(
                R.id.homeFragment,
                R.id.inventoryFragment,
                R.id.recipeFragment,
                R.id.shoppingFragment
            )
        }

        if (firebaseAvailable) lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    auth_view_model.uiState.collect { state ->
                        if (state.authState is AuthState.Unauthenticated && !state.isLoading && !pantry.state.value.demo && nav.currentDestination?.id !in setOf(
                                R.id.splashFragment,
                                R.id.loginFragment,
                                R.id.signupFragment
                            )
                        ) {
                            pantry.endDemo()
                            nav.navigate(
                                R.id.loginFragment,
                                null,
                                androidx.navigation.navOptions {
                                    popUpTo(R.id.nav_graph) {
                                        inclusive = true
                                    }; launchSingleTop = true
                                })
                        }
                    }
                }

                launch {
                    auth_view_model.uiState.collect { state ->
                        if (state.authState is AuthState.Authenticated && !state.isLoading && !pantry.state.value.demo) {
                            state.profile?.let {
                                pantry.authenticated(
                                    it.displayName.orEmpty(),
                                    it.email.orEmpty(),
                                    it.uid
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
