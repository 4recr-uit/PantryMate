package com.pantrymate

import android.os.Bundle
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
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
    private lateinit var binding: ActivityMainBinding
    private val connectivity by lazy { getSystemService(ConnectivityManager::class.java) }
    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) = checkConnectionOnMain()
        override fun onLost(network: Network) = checkConnectionOnMain()
        override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) = checkConnectionOnMain()
    }

    private fun checkConnectionOnMain() = runOnUiThread {
        if (!isFinishing && !isDestroyed) checkConnection()
    }

    private fun checkConnection(retry: Boolean = false) {
        val capabilities = connectivity.getNetworkCapabilities(connectivity.activeNetwork)
        val online = capabilities?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
            && capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        val wasOffline = binding.networkRequired.isVisible
        binding.networkRequired.isVisible = !online
        binding.appContent.isVisible = online
        if (!online && !wasOffline) {
            val host = supportFragmentManager.findFragmentById(R.id.navHost) as? NavHostFragment
            host?.childFragmentManager?.fragments
                ?.filterIsInstance<androidx.fragment.app.DialogFragment>()
                ?.forEach { it.dismissAllowingStateLoss() }
        }
        if (online && (wasOffline || retry)) {
            if (firebaseAvailable) authViewModel.retrySession()
            pantry.refresh()
            pantry.loadInventory()
            pantry.loadShopping()
        }
    }

    override fun onStart() {
        super.onStart()
        connectivity.registerDefaultNetworkCallback(networkCallback)
        checkConnection()
    }

    override fun onStop() {
        connectivity.unregisterNetworkCallback(networkCallback)
        super.onStop()
    }

    val authViewModel: AuthViewModel by viewModels()
    private val pantry: PantryViewModel by viewModels()
    val firebaseAvailable get() = FirebaseApp.getApps(this).isNotEmpty()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.networkRetry.setOnClickListener { checkConnection(retry = true) }
        checkConnection()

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
