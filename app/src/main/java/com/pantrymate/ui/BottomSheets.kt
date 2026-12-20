package com.pantrymate.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import androidx.core.view.isVisible
import androidx.fragment.app.activityViewModels
import androidx.viewbinding.ViewBinding
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.pantrymate.MainActivity
import com.pantrymate.R
import com.pantrymate.data.model.ShoppingItem
import com.pantrymate.data.model.newId
import com.pantrymate.databinding.*
import com.pantrymate.viewmodel.PantryViewModel

abstract class BindingSheet<B : ViewBinding>(private val inflate: (LayoutInflater, ViewGroup?, Boolean) -> B) :
    BottomSheetDialogFragment() {
    private var reference: B? = null
    protected val b get() = requireNotNull(reference)
    protected val vm: PantryViewModel by activityViewModels()

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View = inflate(inflater, container, false).also { reference = it }.root

    override fun onStart() {
        super.onStart()
        dialog?.window?.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
    }

    override fun onDestroyView() {
        reference = null
        super.onDestroyView()
    }
}

class CreateKitchenBottomSheet :
    BindingSheet<BottomSheetCreateKitchenBinding>(BottomSheetCreateKitchenBinding::inflate) {

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        fun busy(value: Boolean) {
            b.save.isEnabled = !value
            b.cancel.isEnabled = !value
            b.nameLayout.isEnabled = !value
            b.loading.isVisible = value
            isCancelable = !value
        }
        b.cancel.setOnClickListener { dismiss() }
        b.save.setOnClickListener {
            val name = b.name.text.toString().trim()
            b.nameLayout.error = if (name.isBlank()) getString(R.string.required) else null

            if (name.isNotBlank()) {
                busy(true)
                vm.createKitchen(name) { success ->
                    if (this.view !== view) return@createKitchen
                    busy(false)
                    if (success == true) dismissAllowingStateLoss()
                    else b.nameLayout.error = getString(R.string.error_title)
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        (dialog as? com.google.android.material.bottomsheet.BottomSheetDialog)?.behavior?.state =
            com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_EXPANDED
    }
}

class JoinKitchenBottomSheet : BindingSheet<BottomSheetJoinKitchenBinding>(BottomSheetJoinKitchenBinding::inflate) {
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        fun busy(value: Boolean) {
            b.save.isEnabled = !value
            b.cancel.isEnabled = !value
            b.codeLayout.isEnabled = !value
            b.loading.isVisible = value
            isCancelable = !value
        }
        b.description.setText(R.string.join_help)
        b.cancel.setOnClickListener { dismiss() }
        b.save.setOnClickListener {
            val code = b.code.text.toString().trim()
            b.codeLayout.error = if (code.isBlank()) getString(R.string.required) else null
            if (code.isBlank()) return@setOnClickListener
            busy(true)
            vm.joinKitchen(code) { success ->
                if (this.view !== view) return@joinKitchen
                busy(false)
                when (success) {
                    true -> dismissAllowingStateLoss()
                    false -> b.codeLayout.error = getString(R.string.invalid_code)
                    null -> b.codeLayout.error = getString(R.string.error_title)
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        (dialog as? com.google.android.material.bottomsheet.BottomSheetDialog)?.behavior?.state =
            com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_EXPANDED
    }
}

class ShoppingItemBottomSheet : BindingSheet<BottomSheetShoppingItemBinding>(BottomSheetShoppingItemBinding::inflate) {
    private var deleteDialog: androidx.appcompat.app.AlertDialog? = null
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val editId = arguments?.getString("shoppingId")
        val item = vm.state.value.current.shopping.find { it.id == editId }
        if (editId != null && item == null) return dismissAllowingStateLoss()
        val kitchenId = vm.state.value.selected
        b.title.setText(if (item == null) R.string.shopping_add_title else R.string.shopping_edit_title)
        b.save.setText(if (item == null) R.string.shopping_add_action else R.string.shopping_save_action)
        fun busy(value: Boolean) {
            b.save.isEnabled = !value
            b.delete.isEnabled = !value
            b.cancel.isEnabled = !value
            b.loading.isVisible = value
            isCancelable = !value
            listOf(b.nameLayout, b.quantityLayout, b.unitLayout, b.memberLayout).forEach { it.isEnabled = !value }
        }
        fun complete(success: Boolean) {
            if (this.view !== view) return
            busy(false)
            if (success) dismissAllowingStateLoss()
            else b.nameLayout.error = getString(R.string.error_title)
        }
        val members = vm.members
        val names = members.map { if (it.id == vm.currentMemberId) vm.state.value.displayName else it.name }
        val labels = listOf(getString(R.string.unassigned)) + names.mapIndexed { index, name ->
            if (names.count { it == name } > 1) "$name (#${index + 1})" else name
        }

        b.unit.setAdapter(
            ArrayAdapter(
                requireContext(),
                android.R.layout.simple_dropdown_item_1line,
                resources.getStringArray(R.array.units)
            )
        )

        b.member.setAdapter(
            ArrayAdapter(
                requireContext(),
                android.R.layout.simple_dropdown_item_1line,
                labels
            )
        )

        if (savedInstanceState == null) {
            b.name.setText(item?.name.orEmpty())
            b.quantity.setText(item?.quantity?.let(::number) ?: "1")
            b.unit.setText(item?.unit ?: "pcs", false)

            b.member.setText(
                labels.getOrElse(members.indexOfFirst { it.id == item?.assigned } + 1) { labels.first() },
                false
            )
        }

        b.cancel.setOnClickListener {
            dismiss()
        }

        b.delete.isVisible = item != null
        b.save.setOnClickListener {
            val name = b.name.text.toString().trim()
            val quantity = b.quantity.text.toString().replace(',', '.').toDoubleOrNull()

            b.nameLayout.error = if (name.isBlank()) getString(R.string.required) else null
            b.quantityLayout.error =
                if (quantity == null || !quantity.isFinite() || quantity <= 0) getString(R.string.invalid_quantity) else null

            if (b.nameLayout.error != null || b.quantityLayout.error != null)
                return@setOnClickListener

            if (kitchenId != vm.state.value.selected) return@setOnClickListener complete(false)
            val assigned = members.getOrNull(labels.indexOf(b.member.text.toString()) - 1)?.id
            busy(true)

            vm.save(
                ShoppingItem(
                    item?.id ?: newId(),
                    name,
                    requireNotNull(quantity),
                    b.unit.text.toString(),
                    assigned,
                    item?.purchased ?: false,
                    item?.pantryIngredientId
                ),
                item,
                ::complete
            )
        }
        b.delete.setOnClickListener {
            if (deleteDialog?.isShowing == true) return@setOnClickListener
            deleteDialog = ingredientDialog(
                title = R.string.delete_title,
                message = getString(R.string.shopping_delete_confirm, item?.name.orEmpty()),
                danger = true,
                actions = listOf(
                    IngredientAction(R.string.delete) {
                        if (this.view === view && item != null && kitchenId == vm.state.value.selected) {
                            busy(true)
                            vm.deleteShopping(item.id, ::complete)
                        }
                    },
                    IngredientAction(R.string.cancel) {}
                )
            )
        }
    }

    override fun onStart() {
        super.onStart()
        (dialog as? com.google.android.material.bottomsheet.BottomSheetDialog)?.behavior?.state =
            com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_EXPANDED
    }

    override fun onDestroyView() {
        deleteDialog?.dismiss()
        deleteDialog = null
        super.onDestroyView()
    }

}

class AccountBottomSheet :
    BindingSheet<BottomSheetAccountBinding>(BottomSheetAccountBinding::inflate) {
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        b.activity.setOnClickListener {
            if (vm.state.value.selected.isNotBlank()) {
                val host = requireActivity().supportFragmentManager.findFragmentById(R.id.navHost) as androidx.navigation.fragment.NavHostFragment
                host.navController.navigate(R.id.activityFragment)
                dismiss()
            }
        }
        b.settings.setOnClickListener {
            if (parentFragmentManager.findFragmentByTag("settings") == null) {
                SettingsBottomSheet().show(parentFragmentManager, "settings")
                dismiss()
            }
        }
        val auth = (requireActivity() as MainActivity).authViewModel
        observe {
            auth.uiState.collect { state ->
                isCancelable = !state.isLoading
                b.settings.isEnabled = !state.isLoading
                b.signOut.isEnabled = !state.isLoading
                b.switchKitchen.isEnabled = !state.isLoading
                b.cancel.isEnabled = !state.isLoading
            }
        }
        observe {
            vm.state.collect { state ->
                b.name.text = state.displayName
                b.email.text = state.email
                b.activity.isVisible = state.selected.isNotBlank()
            }
        }
        b.cancel.setOnClickListener { dismiss() }

        b.switchKitchen.setOnClickListener {
            val host = requireActivity().supportFragmentManager.findFragmentById(R.id.navHost)
                as androidx.navigation.fragment.NavHostFragment
            host.navController.navigate(
                R.id.kitchenListFragment,
                null,
                androidx.navigation.navOptions {
                    popUpTo(R.id.nav_graph) {
                        inclusive = true
                    }
                    launchSingleTop = true
                })

            dismiss()
        }

        b.signOut.setOnClickListener {
            MaterialAlertDialogBuilder(requireContext()).setTitle(R.string.sign_out_title)
                .setMessage(R.string.sign_out_message).setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.sign_out) { _, _ ->
                    val activity = requireActivity() as MainActivity

                    if (activity.firebaseAvailable) activity.authViewModel.logout()

                    vm.clearAccount()
                    val host = activity.supportFragmentManager.findFragmentById(R.id.navHost) as androidx.navigation.fragment.NavHostFragment
                    host.navController.navigate(
                        R.id.loginFragment,
                        null,
                        androidx.navigation.navOptions {
                            popUpTo(R.id.nav_graph) {
                                inclusive = true
                            }
                            launchSingleTop = true
                        })

                    dismiss()
                }.show()
        }
    }
}

class SettingsBottomSheet : BindingSheet<BottomSheetSettingsBinding>(BottomSheetSettingsBinding::inflate) {
    private var appearanceDialog: androidx.appcompat.app.AlertDialog? = null
    private var editDialog: androidx.appcompat.app.AlertDialog? = null

    private fun editAccount(editName: Boolean) {
        if (editDialog != null) return
        val auth = (requireActivity() as MainActivity).authViewModel
        if (auth.uiState.value.isLoading) return
        if (!editName && !auth.canChangePassword) {
            MaterialAlertDialogBuilder(requireContext()).setTitle(R.string.social_password_title)
                .setMessage(R.string.social_password_help).setPositiveButton(R.string.close, null).show()
            return
        }
        val form = DialogAccountEditBinding.inflate(layoutInflater)
        form.nameLayout.isVisible = editName
        form.currentPasswordLayout.isVisible = !editName
        form.newPasswordLayout.isVisible = !editName
        form.confirmPasswordLayout.isVisible = !editName
        if (editName) form.name.setText(vm.state.value.displayName)
        val dialog = MaterialAlertDialogBuilder(requireContext())
            .setTitle(if (editName) R.string.edit_account_name else R.string.change_password)
            .setView(form.root).setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.save, null).create()
        editDialog = dialog
        dialog.setOnDismissListener { editDialog = null }
        dialog.setOnShowListener {
            dialog.getButton(androidx.appcompat.app.AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                form.error.isVisible = false
                listOf(form.nameLayout, form.currentPasswordLayout, form.newPasswordLayout, form.confirmPasswordLayout)
                    .forEach { it.error = null }
                val name = form.name.text.toString().trim()
                val current = form.currentPassword.text.toString()
                val password = form.newPassword.text.toString()
                if (editName) {
                    if (name.isEmpty() || name.length > 80) {
                        form.nameLayout.error = getString(R.string.account_name_invalid)
                        return@setOnClickListener
                    }
                } else {
                    if (current.isEmpty()) form.currentPasswordLayout.error = getString(R.string.required)
                    if (password.length < 6) form.newPasswordLayout.error = getString(R.string.password_short)
                    else if (current == password) form.newPasswordLayout.error = getString(R.string.password_unchanged)
                    if (password != form.confirmPassword.text.toString()) form.confirmPasswordLayout.error = getString(R.string.password_mismatch)
                    if (listOf(form.currentPasswordLayout, form.newPasswordLayout, form.confirmPasswordLayout).any { it.error != null }) return@setOnClickListener
                }
                dialog.setCancelable(false)
                dialog.getButton(androidx.appcompat.app.AlertDialog.BUTTON_POSITIVE).isEnabled = false
                dialog.getButton(androidx.appcompat.app.AlertDialog.BUTTON_NEGATIVE).isEnabled = false
                listOf(form.name, form.currentPassword, form.newPassword, form.confirmPassword).forEach { it.isEnabled = false }
                auth.updateAccount(if (editName) name else null, current, password) { error ->
                    if (!isAdded || editDialog !== dialog || !dialog.isShowing) return@updateAccount
                    dialog.setCancelable(true)
                    dialog.getButton(androidx.appcompat.app.AlertDialog.BUTTON_POSITIVE).isEnabled = true
                    dialog.getButton(androidx.appcompat.app.AlertDialog.BUTTON_NEGATIVE).isEnabled = true
                    listOf(form.name, form.currentPassword, form.newPassword, form.confirmPassword).forEach { it.isEnabled = true }
                    if (error == null) {
                        form.currentPassword.text?.clear()
                        form.newPassword.text?.clear()
                        form.confirmPassword.text?.clear()
                        dialog.dismiss()
                        android.widget.Toast.makeText(requireContext(), R.string.account_updated, android.widget.Toast.LENGTH_SHORT).show()
                    } else {
                        form.error.text = error
                        form.error.isVisible = true
                    }
                }
            }
        }
        dialog.show()
    }

    override fun onDestroyView() {
        appearanceDialog?.dismiss()
        appearanceDialog = null
        editDialog?.dismiss()
        editDialog = null
        super.onDestroyView()
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val languages = arrayOf("English", "Tiếng Việt")
        b.language.text = getString(R.string.language_selection,
            languages[if (com.pantrymate.Language.code(requireContext()) == "vi") 1 else 0])
        b.language.setOnClickListener {
            if (appearanceDialog != null) return@setOnClickListener
            val picker = MaterialAlertDialogBuilder(requireContext()).setTitle(R.string.language)
                .setSingleChoiceItems(languages, if (com.pantrymate.Language.code(requireContext()) == "vi") 1 else 0) { dialog, index ->
                    val context = requireContext()
                    val code = if (index == 1) "vi" else "en"
                    dialog.dismiss()
                    if (code != com.pantrymate.Language.code(context)) {
                        com.pantrymate.Language.select(context, code)
                        com.pantrymate.notifications.ExpiryNotifications.createChannel(context)
                        com.pantrymate.notifications.ExpiryNotifications.checkSoon(context)
                        requireActivity().recreate()
                    }
                }.setNegativeButton(R.string.cancel, null).create()
            appearanceDialog = picker
            picker.setOnDismissListener { appearanceDialog = null }
            picker.show()
        }
        val appearanceLabels = arrayOf(getString(R.string.appearance_light), getString(R.string.appearance_dark))
        b.appearance.text = getString(R.string.appearance_selection,
            appearanceLabels[com.pantrymate.Appearance.selected(requireContext())])
        b.appearance.setOnClickListener {
            if (appearanceDialog != null) return@setOnClickListener
            val appContext = requireContext().applicationContext
            val picker = MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.appearance)
                .setSingleChoiceItems(appearanceLabels, com.pantrymate.Appearance.selected(appContext)) { dialog, index ->
                    dialog.dismiss()
                    b.appearance.text = getString(R.string.appearance_selection, appearanceLabels[index])
                    com.pantrymate.Appearance.select(appContext, index)
                }.setNegativeButton(R.string.cancel, null).create()
            appearanceDialog = picker
            picker.setOnDismissListener { appearanceDialog = null }
            picker.show()
        }
        b.editName.setOnClickListener { editAccount(true) }
        b.changePassword.setOnClickListener { editAccount(false) }
        b.cancel.setOnClickListener { dismiss() }
        val auth = (requireActivity() as MainActivity).authViewModel
        observe {
            auth.uiState.collect { state ->
                isCancelable = !state.isLoading
                b.language.isEnabled = !state.isLoading
                b.appearance.isEnabled = !state.isLoading
                b.editName.isEnabled = !state.isLoading
                b.changePassword.isEnabled = !state.isLoading
                b.changePassword.setText(if (auth.canChangePassword) R.string.change_password else R.string.social_password_title)
                b.cancel.isEnabled = !state.isLoading
            }
        }
        observe {
            vm.state.collect {
                b.name.text = it.displayName
                b.email.text = it.email
            }
        }
    }
}
