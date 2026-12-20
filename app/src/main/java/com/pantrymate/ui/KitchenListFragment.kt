package com.pantrymate.ui

import android.os.Bundle
import android.view.View
import androidx.core.view.isVisible
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import com.pantrymate.R
import com.pantrymate.data.repo.PantryState
import com.pantrymate.databinding.FragmentKitchenListBinding
import com.pantrymate.viewmodel.DataLoadState
import kotlinx.coroutines.flow.combine

class KitchenListFragment : BindingFragment<FragmentKitchenListBinding>(FragmentKitchenListBinding::inflate) {
    private val b get() = binding
    private var confirmation: androidx.appcompat.app.AlertDialog? = null
    private val rows = KitchenListAdapter(::onRow, ::onMenu)
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        b.list.layoutManager = LinearLayoutManager(requireContext())
        b.list.adapter = rows
        b.account.setOnClickListener {
            if (parentFragmentManager.findFragmentByTag("account") == null) AccountBottomSheet().show(parentFragmentManager, "account")
        }
        b.create.setOnClickListener {
            if (parentFragmentManager.findFragmentByTag("createKitchen") == null) CreateKitchenBottomSheet().show(parentFragmentManager, "createKitchen")
        }
        b.join.setOnClickListener {
            if (parentFragmentManager.findFragmentByTag("joinKitchen") == null) JoinKitchenBottomSheet().show(parentFragmentManager, "joinKitchen")
        }
        b.retry.setOnClickListener { vm.refresh() }
        observe {
            combine(vm.state, vm.loadState, vm.deletingKitchens) { state, _, _ -> state }.collect { render(it) }
        }
    }

    private fun render(state: PantryState) {
        val name = state.displayName.trim().ifBlank { getString(R.string.app_name) }
        val words = name.split(Regex("\\s+"))
        b.avatar.text = (if (words.size == 1) words.first().take(2)
            else words.first().take(1) + words.last().take(1)).uppercase(resources.configuration.locales[0])
        rows.submitList(state.kitchens.map {
            UiRow(
                it.id,
                it.name,
                resources.getQuantityString(
                    R.plurals.kitchen_members,
                    it.memberCount,
                    it.memberCount,
                    com.pantrymate.Language.role(vm.roleIn(it))
                ),
                kind = RowKind.KITCHEN,
                icon = R.drawable.ic_home,
                hasMenu = vm.canDeleteKitchen(it.id),
                menuEnabled = it.id !in vm.deletingKitchens.value
            )
        })

        val ready = vm.loadState.value == DataLoadState.Ready
        b.list.isVisible = ready
        b.loading.isVisible = vm.loadState.value == DataLoadState.Loading
        b.retry.isVisible = vm.loadState.value == DataLoadState.Error
        b.status.isVisible = !ready || state.kitchens.isEmpty()
        b.status.setText(if (!ready) {
            if (vm.loadState.value == DataLoadState.Loading) R.string.loading else R.string.error_title
        } else R.string.empty_kitchens)
    }

    private fun onMenu(row: UiRow) {
        if (!vm.canDeleteKitchen(row.id) || row.id in vm.deletingKitchens.value) return
        if (confirmation?.isShowing == true) return
        confirmation = MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.delete_kitchen)
            .setMessage(getString(R.string.delete_kitchen_message, row.title))
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.delete) { _, _ ->
                vm.deleteKitchen(row.id) { success ->
                    if (view != null) Snackbar.make(
                        b.root,
                        if (success) R.string.kitchen_deleted else R.string.delete_kitchen_failed,
                        Snackbar.LENGTH_LONG
                    ).show()
                }
            }.show()
    }
    private fun onRow(row: UiRow) {
        if (row.id in vm.deletingKitchens.value) return
        vm.selectKitchen(row.id)
        resetTo(R.id.homeFragment)
    }
    override fun onDestroyView() {
        confirmation?.dismiss()
        confirmation = null
        b.list.adapter = null
        super.onDestroyView()
    }

}

