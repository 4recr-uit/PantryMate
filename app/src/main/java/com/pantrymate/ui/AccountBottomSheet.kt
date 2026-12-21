package com.pantrymate.ui

import android.content.res.ColorStateList
import android.os.Bundle
import android.view.View
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.navigation.fragment.NavHostFragment
import androidx.navigation.navOptions
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.firebase.auth.FirebaseAuth
import com.pantrymate.MainActivity
import com.pantrymate.R
import com.pantrymate.databinding.BottomSheetAccountBinding
import kotlinx.coroutines.flow.combine

class AccountBottomSheet : BindingSheet<BottomSheetAccountBinding>(BottomSheetAccountBinding::inflate) {
    private var signOutDialog: AlertDialog? = null
    private val auth get() = (requireActivity() as MainActivity).authViewModel

    private fun navigate(destination: Int, reset: Boolean = false) {
        val host = requireActivity().supportFragmentManager.findFragmentById(R.id.navHost) as NavHostFragment
        if (host.navController.currentDestination?.id != destination) {
            host.navController.navigate(destination, null, navOptions {
                if (reset) popUpTo(R.id.nav_graph) { inclusive = true }
                launchSingleTop = true
            })
        }
        dismissAllowingStateLoss()
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        b.activity.setOnClickListener {
            if (!auth.uiState.value.isLoading && vm.state.value.selected.isNotBlank()) navigate(R.id.activityFragment)
        }
        b.members.setOnClickListener {
            if (!auth.uiState.value.isLoading && vm.state.value.selected.isNotBlank()) navigate(R.id.kitchenMembersFragment)
        }
        b.settings.setOnClickListener {
            if (!auth.uiState.value.isLoading && parentFragmentManager.findFragmentByTag("settings") == null) {
                SettingsBottomSheet().show(parentFragmentManager, "settings")
                dismiss()
            }
        }
        b.switchKitchen.setOnClickListener {
            if (!auth.uiState.value.isLoading) navigate(R.id.kitchenListFragment, reset = true)
        }
        b.cancel.setOnClickListener { dismiss() }
        b.signOut.setOnClickListener {
            if (auth.uiState.value.isLoading || signOutDialog?.isShowing == true) return@setOnClickListener
            signOutDialog = ingredientDialog(
                title = R.string.sign_out_title,
                message = getString(R.string.sign_out_message),
                danger = true,
                actions = listOf(
                    IngredientAction(R.string.sign_out) {
                        if (this.view === view && !auth.uiState.value.isLoading) {
                            val activity = requireActivity() as MainActivity
                            if (activity.firebaseAvailable) auth.logout()
                            vm.clearAccount()
                            navigate(R.id.loginFragment, reset = true)
                        }
                    },
                    IngredientAction(R.string.cancel) {}
                )
            )
        }
        observe {
            combine(vm.state, auth.uiState) { state, account -> state to account }.collect { (state, account) ->
                b.name.text = state.displayName
                b.email.text = state.email
                b.email.isVisible = state.email.isNotBlank()
                val words = state.displayName.trim().ifBlank { getString(R.string.app_name) }.split(Regex("\\s+"))
                b.avatar.text = (if (words.size == 1) words.first().take(2)
                    else words.first().take(1) + words.last().take(1)).uppercase(resources.configuration.locales[0])
                val user = FirebaseAuth.getInstance().currentUser?.takeIf { it.uid == account.profile?.uid }
                b.verification.isVisible = user != null && state.email.isNotBlank()
                val verified = user?.isEmailVerified == true
                b.verification.setText(if (verified) R.string.account_email_verified else R.string.account_email_unverified)
                b.verification.backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(requireContext(),
                    if (verified) R.color.primary_container else R.color.warning_container))
                b.verification.setTextColor(ContextCompat.getColor(requireContext(),
                    if (verified) R.color.primary else R.color.warning_text))
                val hasKitchen = state.selected.isNotBlank()
                b.kitchenLinks.isVisible = hasKitchen
                isCancelable = !account.isLoading
                listOf(b.activity, b.members, b.settings, b.switchKitchen, b.signOut, b.cancel)
                    .forEach { it.isEnabled = !account.isLoading }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        (dialog as? BottomSheetDialog)?.behavior?.state = BottomSheetBehavior.STATE_EXPANDED
    }

    override fun onDestroyView() {
        signOutDialog?.dismiss()
        signOutDialog = null
        super.onDestroyView()
    }
}
