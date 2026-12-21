package com.pantrymate.ui

import android.os.Bundle
import android.util.Patterns
import android.view.View
import androidx.fragment.app.activityViewModels
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.pantrymate.MainActivity
import com.pantrymate.R
import com.pantrymate.databinding.BottomSheetResetPasswordBinding
import com.pantrymate.viewmodel.AuthViewModel

class PasswordResetBottomSheet :
    BindingSheet<BottomSheetResetPasswordBinding>(BottomSheetResetPasswordBinding::inflate) {
    private val auth: AuthViewModel by activityViewModels()

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        if (savedInstanceState == null) b.email.setText(arguments?.getString("email").orEmpty())
        b.cancel.setOnClickListener { dismiss() }
        b.submit.setOnClickListener {
            if (auth.uiState.value.isLoading || !(requireActivity() as MainActivity).firebaseAvailable) return@setOnClickListener
            val email = b.email.text.toString().trim()
            b.emailLayout.error = if (Patterns.EMAIL_ADDRESS.matcher(email).matches()) null else getString(R.string.invalid_email)
            if (b.emailLayout.error == null) {
                hideKeyboard()
                // LoginFragment continues to show the existing success/error events for this request.
                auth.resetPassword(email)
                dismissAllowingStateLoss()
            }
        }
        b.email.submitOnDone(b.submit)
        observe {
            auth.uiState.collect { state ->
                isCancelable = !state.isLoading
                b.submit.isEnabled = !state.isLoading && (requireActivity() as MainActivity).firebaseAvailable
                b.emailLayout.isEnabled = !state.isLoading
                b.cancel.isEnabled = !state.isLoading
            }
        }
    }

    override fun onStart() {
        super.onStart()
        (dialog as? BottomSheetDialog)?.behavior?.state = BottomSheetBehavior.STATE_EXPANDED
    }
}
