package com.pantrymate.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.TextView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.NavController
import androidx.navigation.fragment.findNavController
import androidx.navigation.navOptions
import androidx.viewbinding.ViewBinding
import com.pantrymate.R
import com.pantrymate.viewmodel.PantryViewModel
import com.pantrymate.data.model.Ingredient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

abstract class BindingFragment<B : ViewBinding>(private val inflate: (LayoutInflater, ViewGroup?, Boolean) -> B) :
    Fragment() {
    private var reference: B? = null
    protected val binding get() = requireNotNull(reference)
    protected val vm: PantryViewModel by activityViewModels()

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View = inflate(inflater, container, false).also { reference = it }.root

    open fun dismissTransientUi() = Unit

    override fun onDestroyView() {
        reference = null
        super.onDestroyView()
    }
}

fun Fragment.observe(block: suspend CoroutineScope.() -> Unit) =
    viewLifecycleOwner.lifecycleScope.launch {
        viewLifecycleOwner.repeatOnLifecycle(
            Lifecycle.State.STARTED,
            block
        )
    }

fun Fragment.go(destination: Int, args: Bundle? = null) {
    if (findNavController().currentDestination?.id == destination)
        return
    findNavController().navigate(destination, args, navOptions { launchSingleTop = true })
}

fun Fragment.resetTo(destination: Int) = findNavController().navigate(
    destination,
    null,
    navOptions {
        popUpTo(R.id.nav_graph) {
            inclusive = true
        }
        launchSingleTop = true
    })

fun Fragment.mainTab(destination: Int) = findNavController().selectMainTab(destination)

internal fun NavController.selectMainTab(destination: Int) {
    if (destination == R.id.homeFragment) {
        popBackStack(R.id.homeFragment, inclusive = false, saveState = true)
        return
    }
    navigate(
        destination,
        null,
        navOptions {
            popUpTo(R.id.homeFragment) { saveState = true }
            launchSingleTop = true
            restoreState = true
        })
}

fun number(value: Double): String = java.text.DecimalFormat("0.##").format(value)

internal fun TextView.submitOnDone(button: View) {
    setOnEditorActionListener { _, action, _ ->
        if (action == EditorInfo.IME_ACTION_DONE) {
            if (button.isEnabled) button.performClick()
            true
        } else false
    }
}

internal fun Fragment.hideKeyboard() {
    val activity = requireActivity()
    activity.currentFocus?.clearFocus()
    WindowCompat.getInsetsController(activity.window, requireView()).hide(WindowInsetsCompat.Type.ime())
}

internal fun Ingredient.snapshot() = Bundle().apply {
    putString("id", id); putString("name", name); putDouble("quantity", quantity)
    putString("unit", unit); putString("location", location)
    putLong("expiry", expiry); putLong("revision", revision); putString("assigned", assigned)
}

internal fun Bundle.ingredient() = Ingredient(
    getString("id").orEmpty(), getString("name").orEmpty(), getDouble("quantity"),
    getString("unit").orEmpty(), getString("location").orEmpty(),
    getLong("expiry"), getLong("revision"), getString("assigned")
)
