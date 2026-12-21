package com.pantrymate

import android.os.Bundle
import android.Manifest
import android.content.Intent
import android.net.Uri
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.NavHostFragment
import com.google.firebase.FirebaseApp
import com.pantrymate.databinding.ActivityMainBinding
import com.pantrymate.viewmodel.AuthState
import com.pantrymate.viewmodel.AuthViewModel
import com.pantrymate.viewmodel.PantryViewModel
import com.pantrymate.viewmodel.DataLoadState
import com.pantrymate.data.model.Ingredient
import com.pantrymate.notifications.ExpiryNotifications
import com.pantrymate.ui.selectMainTab
import com.pantrymate.ui.AccountBottomSheet
import com.pantrymate.data.model.expiryAlerts
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {
    private var lastReminderStock: Pair<String, List<Ingredient>>? = null
    private var lastReminderKitchens: Pair<String, Set<String>>? = null
    private val notificationPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) ExpiryNotifications.checkSoon(this)
    }

    fun enableExpiryReminders() {
        if (ExpiryNotifications.canNotify(this)) {
            ExpiryNotifications.checkSoon(this)
        } else if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(this,
                Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED &&
            (!ExpiryNotifications.permissionAsked(this) || shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS))) {
            ExpiryNotifications.markPermissionAsked(this)
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            openNotificationSettings()
        }
    }

    fun openExpiryReminderSettings() {
        if (ExpiryNotifications.canNotify(this) || Build.VERSION.SDK_INT < 26) openNotificationSettings()
        else enableExpiryReminders()
    }

    private fun openNotificationSettings() {
        val intent = if (Build.VERSION.SDK_INT >= 26)
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
        else Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))
        startActivity(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        openExpiryNotification()
    }

    private fun openExpiryNotification() {
        val kitchenId = intent.getStringExtra(ExpiryNotifications.EXTRA_KITCHEN) ?: return
        val uid = intent.getStringExtra(ExpiryNotifications.EXTRA_UID) ?: return
        val auth = authViewModel.uiState.value
        if (auth.isLoading || auth.authState !is AuthState.Authenticated || pantry.loadState.value != DataLoadState.Ready || supportFragmentManager.isStateSaved) return
        val nav = (supportFragmentManager.findFragmentById(R.id.navHost) as NavHostFragment).navController
        if (nav.currentDestination?.id in setOf(R.id.splashFragment, R.id.loginFragment, R.id.signupFragment)) return
        intent.removeExtra(ExpiryNotifications.EXTRA_KITCHEN)
        intent.removeExtra(ExpiryNotifications.EXTRA_UID)
        if (auth.profile?.uid != uid) {
            Toast.makeText(this, R.string.expiry_wrong_account, Toast.LENGTH_LONG).show()
            return
        }
        if (pantry.state.value.kitchens.none { it.id == kitchenId }) {
            Toast.makeText(this, R.string.expiry_kitchen_unavailable, Toast.LENGTH_LONG).show()
            return
        }
        if (pantry.state.value.selected != kitchenId) pantry.selectKitchen(kitchenId)
        nav.navigate(R.id.homeFragment, null, androidx.navigation.navOptions {
            popUpTo(R.id.nav_graph) { inclusive = true }
            launchSingleTop = true
        })
        nav.navigate(R.id.notificationFragment)
    }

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
            currentFocus?.clearFocus()
            WindowCompat.getInsetsController(window, binding.root).hide(WindowInsetsCompat.Type.ime())
            fun closeDialogs(manager: androidx.fragment.app.FragmentManager) {
                manager.fragments.forEach { fragment ->
                    if (fragment is androidx.fragment.app.DialogFragment) fragment.dismissAllowingStateLoss()
                    else if (fragment.isAdded) closeDialogs(fragment.childFragmentManager)
                }
            }
            // Account sheets can belong to the activity; edit/reset sheets can be nested in a screen.
            closeDialogs(supportFragmentManager)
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
        if (firebaseAvailable && authViewModel.uiState.value.authState is AuthState.Authenticated) ExpiryNotifications.checkSoon(this)
    }

    override fun onStop() {
        connectivity.unregisterNetworkCallback(networkCallback)
        super.onStop()
    }

    val authViewModel: AuthViewModel by viewModels()
    private val pantry: PantryViewModel by viewModels()
    val firebaseAvailable get() = FirebaseApp.getApps(this).isNotEmpty()

    override fun attachBaseContext(newBase: android.content.Context) {
        super.attachBaseContext(Language.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.networkRetry.setOnClickListener { checkConnection(retry = true) }
        binding.bottomNavigation.isItemActiveIndicatorEnabled = false
        checkConnection()

        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { view, insets ->
            val bars =
                insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            val keyboard = insets.getInsets(WindowInsetsCompat.Type.ime())
            view.setPadding(bars.left, bars.top, bars.right, maxOf(bars.bottom, keyboard.bottom))
            // The root already reserves this space for the bottom navigation and its siblings.
            WindowInsetsCompat.CONSUMED
        }

        val nav =
            (supportFragmentManager.findFragmentById(R.id.navHost) as NavHostFragment).navController

        binding.kitchenHeader.back.setOnClickListener { nav.navigateUp() }
        binding.kitchenHeader.notifications.setOnClickListener {
            if (nav.currentDestination?.id != R.id.notificationFragment) nav.navigate(R.id.notificationFragment)
        }
        binding.kitchenHeader.account.setOnClickListener {
            if (!supportFragmentManager.isStateSaved && supportFragmentManager.findFragmentByTag("account") == null) {
                AccountBottomSheet().show(supportFragmentManager, "account")
            }
        }

        binding.bottomNavigation.setOnItemSelectedListener { item ->
            nav.selectMainTab(item.itemId)
            true
        }
        binding.bottomNavigation.setOnItemReselectedListener { }
        nav.addOnDestinationChangedListener { _, destination, _ ->
            val tab = binding.bottomNavigation.menu.findItem(destination.id)
            tab?.isChecked = true
            binding.bottomNavigation.isVisible = tab != null
            binding.kitchenHeader.root.isVisible = destination.id in setOf(
                R.id.homeFragment, R.id.inventoryFragment, R.id.recipeFragment, R.id.shoppingFragment,
                R.id.kitchenMembersFragment, R.id.ingredientFormFragment, R.id.recipeDetailFragment,
                R.id.notificationFragment, R.id.activityFragment
            )
            binding.kitchenHeader.back.isVisible = tab == null
            if (intent.hasExtra(ExpiryNotifications.EXTRA_KITCHEN)) binding.root.post {
                if (!isDestroyed && !isFinishing) openExpiryNotification()
            }
        }

        // A kitchen deleted by its owner must also close on the other members' devices.
        var previousKitchen = pantry.state.value.selected
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                combine(pantry.state, pantry.loadState, pantry.inventoryState) { state, load, inventory ->
                    Triple(state, load, inventory)
                }.collect { (state, load, inventory) ->
                    binding.kitchenHeader.kitchenName.text = state.kitchen.name
                    val name = state.displayName.trim().ifBlank { getString(R.string.app_name) }
                    val words = name.split(Regex("\\s+"))
                    binding.kitchenHeader.avatar.text = (if (words.size == 1) words.first().take(2)
                        else words.first().take(1) + words.last().take(1)).uppercase(resources.configuration.locales[0])
                    val hasAlerts = inventory == DataLoadState.Ready &&
                        state.current.ingredients.expiryAlerts(pantry.currentMemberId).isNotEmpty()
                    binding.kitchenHeader.notifications.setImageResource(
                        if (hasAlerts) R.drawable.ic_notification_alert else R.drawable.ic_notification)
                    binding.kitchenHeader.notifications.contentDescription =
                        getString(if (hasAlerts) R.string.notifications_with_alerts else R.string.notifications)
                    val removed = previousKitchen.isNotBlank()
                        && state.kitchens.none { it.id == previousKitchen }
                    previousKitchen = state.selected
                    if (removed && nav.currentDestination?.id in setOf(
                            R.id.homeFragment, R.id.inventoryFragment, R.id.recipeFragment,
                            R.id.shoppingFragment, R.id.kitchenMembersFragment,
                            R.id.ingredientFormFragment, R.id.recipeDetailFragment,
                            R.id.notificationFragment, R.id.activityFragment
                        )
                    ) {
                        nav.navigate(R.id.kitchenListFragment, null, androidx.navigation.navOptions {
                            popUpTo(R.id.nav_graph) { inclusive = true }
                            launchSingleTop = true
                        })
                    }
                    if (firebaseAvailable) {
                        val auth = authViewModel.uiState.value
                        val uid = auth.profile?.uid
                        if (!auth.isLoading && auth.authState is AuthState.Authenticated && uid != null && load == DataLoadState.Ready) {
                            val kitchens = uid to state.kitchens.map { it.id }.toSet()
                            ExpiryNotifications.retainKitchens(this@MainActivity, uid, kitchens.second)
                            if (lastReminderKitchens != kitchens) {
                                lastReminderKitchens = kitchens
                                ExpiryNotifications.checkSoon(this@MainActivity)
                            }
                            if (inventory == DataLoadState.Ready && state.selected.isNotBlank()) {
                                val stock = "$uid:${state.selected}" to state.current.ingredients
                                if (lastReminderStock != stock) {
                                    lastReminderStock = stock
                                    ExpiryNotifications.checkSoon(this@MainActivity)
                                }
                            }
                            openExpiryNotification()
                        }
                    }
                }
            }
        }
        if (firebaseAvailable) lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                authViewModel.uiState.collect { state ->
                    if (state.isLoading) return@collect
                    when (state.authState) {
                        AuthState.Initializing -> Unit
                        is AuthState.Authenticated -> state.profile?.let {
                            ExpiryNotifications.start(this@MainActivity, it.uid)
                            pantry.authenticated(it.displayName, it.email, it.uid)
                            if (Build.VERSION.SDK_INT >= 33 && !ExpiryNotifications.permissionAsked(this@MainActivity) &&
                                ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                                enableExpiryReminders()
                            }
                            openExpiryNotification()
                        }
                        AuthState.Unauthenticated -> {
                            ExpiryNotifications.stop(this@MainActivity)
                            lastReminderStock = null
                            lastReminderKitchens = null
                            when (nav.currentDestination?.id) {
                                R.id.splashFragment, R.id.loginFragment, R.id.signupFragment -> return@collect
                            }
                            pantry.clearAccount()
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
