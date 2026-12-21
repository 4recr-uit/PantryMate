package com.pantrymate.ui

import android.content.res.ColorStateList
import android.os.Bundle
import android.view.View
import android.widget.ArrayAdapter
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.pantrymate.R
import com.pantrymate.databinding.BottomSheetMemberManagementBinding
import kotlinx.coroutines.flow.combine

/** Keeps member actions and their confirmation together, without changing the membership write logic. */
class MemberManagementBottomSheet :
    BindingSheet<BottomSheetMemberManagementBinding>(BottomSheetMemberManagementBinding::inflate) {
    private val kitchenId get() = requireArguments().getString("kitchenId").orEmpty()
    private val memberId get() = requireArguments().getString("memberId").orEmpty()
    private var mode = "menu"
    private var selectedOwner = ""
    private var ownerIds = emptyList<String>()
    private var submitting = false

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        mode = savedInstanceState?.getString("mode") ?: requireArguments().getString("mode") ?: "menu"
        selectedOwner = savedInstanceState?.getString("owner")
            ?: memberId.takeUnless { it == vm.currentMemberId }.orEmpty()
        if (!validContext()) return dismissAllowingStateLoss()
        b.cancel.setOnClickListener { dismiss() }
        b.transfer.setOnClickListener { changeMode("transfer") }
        b.remove.setOnClickListener { changeMode("remove") }
        b.newOwner.setOnItemClickListener { _, _, position, _ ->
            selectedOwner = ownerIds.getOrNull(position).orEmpty()
            b.newOwnerLayout.error = null
        }
        b.confirm.setOnClickListener {
            if (submitting || kitchenId in vm.changingMembers.value || !validContext()) return@setOnClickListener
            if (mode == "remove" && memberId == vm.currentMemberId && vm.canDeleteKitchen(kitchenId)) {
                changeMode("transfer")
                return@setOnClickListener
            }
            if (mode == "transfer" && selectedOwner !in ownerIds) {
                b.newOwnerLayout.error = getString(R.string.required)
                return@setOnClickListener
            }
            b.error.isVisible = false
            submitting = true
            busy(true)
            val complete: (Boolean) -> Unit = { success ->
                if (this.view === view) {
                    submitting = false
                    busy(false)
                    if (success) {
                        Toast.makeText(requireContext(), R.string.member_updated, Toast.LENGTH_SHORT).show()
                        dismissAllowingStateLoss()
                    } else b.error.isVisible = true
                }
            }
            if (mode == "transfer") vm.transferOwnership(kitchenId, selectedOwner, complete)
            else vm.removeMember(kitchenId, memberId, b.deleteItems.isChecked, complete)
        }
        render()
        observe {
            combine(vm.state, vm.changingMembers) { _, _ -> Unit }.collect { render() }
        }
    }

    private fun validContext(): Boolean {
        if (vm.state.value.selected != kitchenId || vm.members.none { it.id == memberId }) return false
        return if (mode == "transfer" || memberId != vm.currentMemberId) vm.canDeleteKitchen(kitchenId) else true
    }

    private fun changeMode(value: String) {
        if (!validContext() || submitting || kitchenId in vm.changingMembers.value) return
        mode = value
        b.error.isVisible = false
        render()
    }

    private fun render() {
        if (!validContext()) return dismissAllowingStateLoss()
        val state = vm.state.value
        val self = memberId == vm.currentMemberId
        val member = vm.members.first { it.id == memberId }
        val ownerLeaving = mode == "remove" && self && vm.canDeleteKitchen(kitchenId)
        val candidates = vm.members.filter { it.id != vm.currentMemberId && it.role == "Member" }
        ownerIds = candidates.map { it.id }
        val labels = candidates.mapIndexed { index, candidate ->
            if (candidates.count { it.name == candidate.name } > 1) "${candidate.name} (#${index + 1})" else candidate.name
        }
        b.newOwner.setAdapter(ArrayAdapter(requireContext(), android.R.layout.simple_dropdown_item_1line, labels))
        b.newOwner.setText(labels.getOrNull(ownerIds.indexOf(selectedOwner)).orEmpty(), false)
        b.kitchen.text = state.kitchen.name
        b.actions.isVisible = mode == "menu"
        b.belongings.isVisible = mode == "remove" && !ownerLeaving
        b.newOwnerField.isVisible = mode == "transfer"
        b.confirm.isVisible = mode != "menu" && (!ownerLeaving || candidates.isNotEmpty())
        b.title.text = when (mode) {
            "menu" -> getString(R.string.member_manage_name, member.name)
            "transfer" -> getString(R.string.transfer_ownership)
            else -> if (self) getString(R.string.member_leave_heading) else getString(R.string.kick_member_confirm, member.name)
        }
        b.description.text = when {
            mode == "menu" -> getString(R.string.member_of_kitchen, state.kitchen.name)
            mode == "transfer" -> getString(R.string.member_transfer_help)
            ownerLeaving -> getString(R.string.owner_leave_help)
            self -> getString(R.string.member_leave_help)
            else -> getString(R.string.member_remove_help)
        }
        b.confirm.setText(when {
            mode == "transfer" || ownerLeaving -> R.string.transfer_ownership
            self -> R.string.leave_kitchen
            else -> R.string.kick_member
        })
        val danger = mode == "remove" && !ownerLeaving
        b.confirm.backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(requireContext(),
            if (danger) R.color.error_container else R.color.primary))
        b.confirm.setTextColor(ContextCompat.getColor(requireContext(), if (danger) R.color.error_text else R.color.on_primary))
        busy(submitting || kitchenId in vm.changingMembers.value)
    }

    private fun busy(value: Boolean) {
        listOf(b.transfer, b.remove, b.confirm, b.cancel, b.keepItems, b.deleteItems, b.newOwnerLayout)
            .forEach { it.isEnabled = !value }
        b.loading.isVisible = value
        isCancelable = !value
    }

    override fun onStart() {
        super.onStart()
        (dialog as? BottomSheetDialog)?.behavior?.state = BottomSheetBehavior.STATE_EXPANDED
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString("mode", mode)
        outState.putString("owner", selectedOwner)
        super.onSaveInstanceState(outState)
    }
}
