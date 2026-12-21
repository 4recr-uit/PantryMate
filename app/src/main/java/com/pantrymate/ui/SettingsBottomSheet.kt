package com.pantrymate.ui

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.View
import androidx.appcompat.app.AlertDialog
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.pantrymate.Appearance
import com.pantrymate.Language
import com.pantrymate.MainActivity
import com.pantrymate.R
import com.pantrymate.databinding.BottomSheetSettingsBinding
import com.pantrymate.notifications.ExpiryNotifications

class SettingsBottomSheet : BindingSheet<BottomSheetSettingsBinding>(BottomSheetSettingsBinding::inflate) {
    private var picker: AlertDialog? = null
    private val auth get() = (requireActivity() as MainActivity).authViewModel

    private fun editAccount(editName: Boolean) {
        if (auth.uiState.value.isLoading || childFragmentManager.findFragmentByTag("accountEdit") != null) return
        if (!editName && !auth.canChangePassword) {
            if (picker?.isShowing == true) return
            picker = MaterialAlertDialogBuilder(requireContext()).setTitle(R.string.social_password_title)
                .setMessage(R.string.social_password_help).setPositiveButton(R.string.close, null).create().also {
                    it.setOnDismissListener { picker = null }
                    it.show()
                }
            return
        }
        AccountEditBottomSheet().apply {
            arguments = Bundle().apply { putBoolean("editName", editName) }
        }.show(childFragmentManager, "accountEdit")
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val languages = arrayOf("English", "Tiếng Việt")
        val appearanceLabels = arrayOf(getString(R.string.appearance_light), getString(R.string.appearance_dark))
        b.languageValue.text = languages[if (Language.code(requireContext()) == "vi") 1 else 0]
        b.appearanceValue.text = appearanceLabels[Appearance.selected(requireContext())]
        b.language.setOnClickListener {
            if (picker != null || auth.uiState.value.isLoading) return@setOnClickListener
            picker = MaterialAlertDialogBuilder(requireContext()).setTitle(R.string.language)
                .setSingleChoiceItems(languages, if (Language.code(requireContext()) == "vi") 1 else 0) { dialog, index ->
                    val context = requireContext()
                    val code = if (index == 1) "vi" else "en"
                    dialog.dismiss()
                    if (code != Language.code(context)) {
                        Language.select(context, code)
                        ExpiryNotifications.createChannel(context)
                        ExpiryNotifications.checkSoon(context)
                        requireActivity().recreate()
                    }
                }.setNegativeButton(R.string.cancel, null).create().also {
                    it.setOnDismissListener { picker = null }
                    it.show()
                }
        }
        b.appearance.setOnClickListener {
            if (picker != null || auth.uiState.value.isLoading) return@setOnClickListener
            val appContext = requireContext().applicationContext
            picker = MaterialAlertDialogBuilder(requireContext()).setTitle(R.string.appearance)
                .setSingleChoiceItems(appearanceLabels, Appearance.selected(appContext)) { dialog, index ->
                    dialog.dismiss()
                    b.appearanceValue.text = appearanceLabels[index]
                    Appearance.select(appContext, index)
                }.setNegativeButton(R.string.cancel, null).create().also {
                    it.setOnDismissListener { picker = null }
                    it.show()
                }
        }
        b.notifications.setOnClickListener {
            if (auth.uiState.value.isLoading) return@setOnClickListener
            if (ExpiryNotifications.canNotify(requireContext()) || Build.VERSION.SDK_INT < 26) {
                val intent = if (Build.VERSION.SDK_INT >= 26)
                    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, requireContext().packageName)
                else Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${requireContext().packageName}"))
                startActivity(intent)
            } else (requireActivity() as MainActivity).enableExpiryReminders()
        }
        b.editName.setOnClickListener { editAccount(true) }
        b.changePassword.setOnClickListener { editAccount(false) }
        b.cancel.setOnClickListener { dismiss() }
        observe {
            auth.uiState.collect { state ->
                isCancelable = !state.isLoading
                listOf(b.language, b.appearance, b.editName, b.changePassword, b.notifications, b.cancel)
                    .forEach { it.isEnabled = !state.isLoading }
                b.passwordLabel.setText(if (auth.canChangePassword) R.string.change_password else R.string.social_password_title)
            }
        }
        observe { vm.state.collect { b.name.text = it.displayName } }
    }

    override fun onResume() {
        super.onResume()
        b.notificationValue.setText(if (ExpiryNotifications.canNotify(requireContext()))
            R.string.settings_reminders_on else R.string.settings_reminders_off)
    }

    override fun onStart() {
        super.onStart()
        (dialog as? BottomSheetDialog)?.behavior?.state = BottomSheetBehavior.STATE_EXPANDED
    }

    override fun onDestroyView() {
        picker?.dismiss()
        picker = null
        super.onDestroyView()
    }
}
