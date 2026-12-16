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
        b.cancel.setOnClickListener { dismiss() }
        b.save.setOnClickListener {
            val name = b.name.text.toString().trim()
            b.nameLayout.error = if (name.isBlank()) getString(R.string.required) else null

            if (name.isNotBlank()) {
                b.save.isEnabled = false
                vm.createKitchen(name) { success ->
                    if (this.view !== view) return@createKitchen
                    b.save.isEnabled = true
                    if (success == true) dismissAllowingStateLoss()
                    else b.nameLayout.error = getString(R.string.error_title)
                }
            }
        }
    }
}

class JoinKitchenBottomSheet : BindingSheet<BottomSheetJoinKitchenBinding>(BottomSheetJoinKitchenBinding::inflate) {
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        b.cancel.setOnClickListener { dismiss() }
        b.save.setOnClickListener {
            b.save.isEnabled = false
            vm.joinKitchen(b.code.text.toString()) { success ->
                if (this.view !== view) return@joinKitchen
                b.save.isEnabled = true
                when (success) {
                    true -> dismissAllowingStateLoss()
                    false -> b.codeLayout.error = getString(R.string.invalid_code)
                    null -> b.codeLayout.error = getString(R.string.error_title)
                }
            }
        }
    }
}

class ShoppingItemBottomSheet : BindingSheet<BottomSheetShoppingItemBinding>(BottomSheetShoppingItemBinding::inflate) {
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val item =
            vm.state.value.current.shopping.find { it.id == arguments?.getString("shoppingId") }
        val members = vm.members
        val labels =
            listOf(getString(R.string.unassigned)) + members.map { if (it.id == "me") vm.state.value.displayName else it.name }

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

            val assigned = members.getOrNull(labels.indexOf(b.member.text.toString()) - 1)?.id

            vm.save(
                ShoppingItem(
                    item?.id ?: newId(),
                    name,
                    requireNotNull(quantity),
                    b.unit.text.toString(),
                    assigned,
                    item?.purchased ?: false
                )
            )

            dismiss()
        }
        b.delete.setOnClickListener {
            MaterialAlertDialogBuilder(requireContext()).setTitle(R.string.delete_title)
                .setMessage(R.string.delete_message).setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.delete) {
                    _, _ -> item?.let { vm.deleteShopping(it.id) }
                    dismiss()
                }
                .show()
        }
    }
}

class AccountBottomSheet :
    BindingSheet<BottomSheetAccountBinding>(BottomSheetAccountBinding::inflate) {
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        observe {
            vm.state.collect { state ->
                b.name.text = state.displayName
                b.email.text = state.email
            }
        }
        b.cancel.setOnClickListener { dismiss() }

        b.switchKitchen.setOnClickListener {
            (parentFragment as? androidx.navigation.fragment.NavHostFragment)?.navController?.navigate(
                R.id.kitchenListFragment,
                null,
                androidx.navigation.navOptions {
                    popUpTo(R.id.nav_graph) {
                        inclusive = true
                    }
                    launchSingleTop = true
                }) ?: run { requireParentFragment().resetTo(R.id.kitchenListFragment) }

            dismiss()
        }

        b.signOut.setOnClickListener {
            MaterialAlertDialogBuilder(requireContext()).setTitle(R.string.sign_out_title)
                .setMessage(R.string.sign_out_message).setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.sign_out) { _, _ ->
                    val activity = requireActivity() as MainActivity

                    if (activity.firebaseAvailable && !vm.state.value.demo) activity.auth_view_model.logout()

                    vm.endDemo()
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
