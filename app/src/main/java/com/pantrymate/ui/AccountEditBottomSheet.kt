package com.pantrymate.ui

import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.core.view.isVisible
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.pantrymate.MainActivity
import com.pantrymate.R
import com.pantrymate.databinding.BottomSheetAccountEditBinding

class AccountEditBottomSheet : BindingSheet<BottomSheetAccountEditBinding>(BottomSheetAccountEditBinding::inflate) {
    private val auth get() = (requireActivity() as MainActivity).authViewModel
    private val editName get() = requireArguments().getBoolean("editName")

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        b.nameField.isVisible = editName
        b.currentPasswordField.isVisible = !editName
        b.newPasswordField.isVisible = !editName
        b.confirmPasswordField.isVisible = !editName
        b.eyebrow.setText(if (editName) R.string.account else R.string.account_security_eyebrow)
        b.title.setText(if (editName) R.string.account_edit_name_heading else R.string.change_password)
        b.help.setText(if (editName) R.string.account_edit_name_help else R.string.account_edit_password_help)
        b.save.setText(if (editName) R.string.account_save_name else R.string.account_save_password)
        if (editName && savedInstanceState == null) b.name.setText(vm.state.value.displayName)
        (if (editName) b.name else b.confirmPassword).apply {
            imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_DONE
            submitOnDone(b.save)
        }
        b.cancel.setOnClickListener { dismiss() }
        b.save.setOnClickListener {
            if (auth.uiState.value.isLoading) return@setOnClickListener
            b.error.isVisible = false
            listOf(b.nameLayout, b.currentPasswordLayout, b.newPasswordLayout, b.confirmPasswordLayout).forEach { it.error = null }
            val name = b.name.text.toString().trim()
            val current = b.currentPassword.text.toString()
            val password = b.newPassword.text.toString()
            if (editName) {
                if (name.isEmpty() || name.length > 80) {
                    b.nameLayout.error = getString(R.string.account_name_invalid)
                    return@setOnClickListener
                }
            } else {
                if (current.isEmpty()) b.currentPasswordLayout.error = getString(R.string.required)
                if (password.length < 6) b.newPasswordLayout.error = getString(R.string.password_short)
                else if (current == password) b.newPasswordLayout.error = getString(R.string.password_unchanged)
                if (password != b.confirmPassword.text.toString()) b.confirmPasswordLayout.error = getString(R.string.password_mismatch)
                if (listOf(b.currentPasswordLayout, b.newPasswordLayout, b.confirmPasswordLayout).any { it.error != null }) return@setOnClickListener
            }
            if (auth.uiState.value.profile == null) {
                b.error.setText(R.string.account_update_error)
                b.error.isVisible = true
                return@setOnClickListener
            }
            hideKeyboard()
            busy(true)
            auth.updateAccount(if (editName) name else null, current, password) { error ->
                if (this.view !== view) return@updateAccount
                busy(false)
                if (error == null) {
                    b.currentPassword.text?.clear()
                    b.newPassword.text?.clear()
                    b.confirmPassword.text?.clear()
                    Toast.makeText(requireContext(), R.string.account_updated, Toast.LENGTH_SHORT).show()
                    dismissAllowingStateLoss()
                } else {
                    b.error.text = error
                    b.error.isVisible = true
                }
            }
        }
        observe { auth.uiState.collect { busy(it.isLoading) } }
    }

    private fun busy(value: Boolean) {
        isCancelable = !value
        b.loading.isVisible = value
        listOf(b.save, b.cancel, b.nameLayout, b.currentPasswordLayout, b.newPasswordLayout, b.confirmPasswordLayout)
            .forEach { it.isEnabled = !value }
    }

    override fun onStart() {
        super.onStart()
        (dialog as? BottomSheetDialog)?.behavior?.state = BottomSheetBehavior.STATE_EXPANDED
    }
}
