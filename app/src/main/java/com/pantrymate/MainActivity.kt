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
    val authViewModel: AuthViewModel by viewModels()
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

        // A kitchen deleted by its owner must also close on the other members' devices.
        var previousKitchen = pantry.state.value.selected
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                pantry.state.collect { state ->
                    val removed = previousKitchen.isNotBlank()
                        && state.kitchens.none { it.id == previousKitchen }
                    previousKitchen = state.selected
                    if (removed && nav.currentDestination?.id in setOf(
                            R.id.homeFragment, R.id.inventoryFragment, R.id.recipeFragment,
                            R.id.shoppingFragment, R.id.kitchenMembersFragment,
                            R.id.ingredientFormFragment, R.id.recipeDetailFragment,
                            R.id.notificationFragment
                        )
                    ) {
                        nav.navigate(R.id.kitchenListFragment, null, androidx.navigation.navOptions {
                            popUpTo(R.id.nav_graph) { inclusive = true }
                            launchSingleTop = true
                        })
                    }
                }
            }
        }
        if (firebaseAvailable) lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                authViewModel.uiState.collect { state ->
                    if (state.isLoading || pantry.state.value.demo) return@collect
                    when (state.authState) {
                        AuthState.Initializing -> Unit
                        is AuthState.Authenticated -> state.profile?.let {
                            pantry.authenticated(it.displayName, it.email, it.uid)
                        }
                        AuthState.Unauthenticated -> {
                            when (nav.currentDestination?.id) {
                                R.id.splashFragment, R.id.loginFragment, R.id.signupFragment -> return@collect
                            }
                            pantry.endDemo()
                            nav.navigate(R.id.loginFragment, null, androidx.navigation.navOptions {
                                popUpTo(R.id.nav_graph) { inclusive = true }
                                launchSingleTop = true
                            })
                        }
                    }
                }
            }
        }
    }
}
