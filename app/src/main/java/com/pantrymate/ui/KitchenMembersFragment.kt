package com.pantrymate.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.snackbar.Snackbar
import com.pantrymate.Language
import com.pantrymate.R
import com.pantrymate.databinding.FragmentKitchenMembersBinding
import com.pantrymate.databinding.ItemKitchenMemberBinding
import kotlinx.coroutines.flow.combine

class KitchenMembersFragment :
    BindingFragment<FragmentKitchenMembersBinding>(FragmentKitchenMembersBinding::inflate) {
    private var kitchenId = ""
    private val rows = KitchenMemberAdapter { showManagement(it.id, "menu") }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        kitchenId = vm.state.value.selected
        binding.list.layoutManager = LinearLayoutManager(requireContext())
        binding.list.adapter = rows
        binding.copy.setOnClickListener {
            val code = vm.state.value.kitchen.code
            if (vm.state.value.selected != kitchenId || code.isBlank()) return@setOnClickListener
            val clipboard = requireContext().getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            clipboard.setPrimaryClip(ClipData.newPlainText(getString(R.string.invite), code))
            Snackbar.make(binding.root, R.string.copied, Snackbar.LENGTH_SHORT).show()
        }
        binding.leave.setOnClickListener { showManagement(vm.currentMemberId, "remove") }
        observe {
            combine(vm.state, vm.changingMembers) { state, changing -> state to changing }.collect { (state, changing) ->
                if (state.selected != kitchenId) return@collect
                binding.summary.text = resources.getQuantityString(
                    R.plurals.member_summary, state.kitchen.memberCount, state.kitchen.memberCount
                )
                binding.code.text = state.kitchen.code
                binding.copy.isEnabled = state.kitchen.code.isNotBlank()
                val busy = kitchenId in changing
                binding.loading.isVisible = busy
                binding.leave.isEnabled = !busy
                rows.submitList(vm.members.map {
                    val self = it.id == vm.currentMemberId
                    val role = Language.role(it.role)
                    UiRow(
                        it.id,
                        if (self) state.displayName else it.name,
                        if (self) getString(R.string.member_you_role, role) else role,
                        kind = RowKind.MEMBER,
                        hasMenu = vm.canDeleteKitchen(kitchenId) && !self && it.role == "Member",
                        menuEnabled = !busy
                    )
                })
            }
        }
    }

    private fun showManagement(memberId: String, mode: String) {
        if (vm.state.value.selected != kitchenId || kitchenId in vm.changingMembers.value ||
            parentFragmentManager.findFragmentByTag("memberManagement") != null) return
        if (memberId != vm.currentMemberId && !vm.canDeleteKitchen(kitchenId)) return
        MemberManagementBottomSheet().apply {
            arguments = Bundle().apply {
                putString("kitchenId", kitchenId)
                putString("memberId", memberId)
                putString("mode", mode)
            }
        }.show(parentFragmentManager, "memberManagement")
    }

    override fun onDestroyView() {
        binding.list.adapter = null
        super.onDestroyView()
    }
}

private class KitchenMemberAdapter(private val manage: (UiRow) -> Unit) :
    ListAdapter<UiRow, KitchenMemberAdapter.Holder>(object : DiffUtil.ItemCallback<UiRow>() {
        override fun areItemsTheSame(oldItem: UiRow, newItem: UiRow) = oldItem.id == newItem.id
        override fun areContentsTheSame(oldItem: UiRow, newItem: UiRow) = oldItem == newItem
    }) {
    class Holder(val binding: ItemKitchenMemberBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        Holder(ItemKitchenMemberBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val row = getItem(position)
        with(holder.binding) {
            name.text = row.title
            role.text = row.subtitle
            val words = row.title.trim().split(Regex("\\s+"))
            avatar.text = (if (words.size == 1) words.first().take(2)
                else words.first().take(1) + words.last().take(1)).uppercase(root.resources.configuration.locales[0])
            menu.isVisible = row.hasMenu
            menu.isEnabled = row.menuEnabled
            menu.contentDescription = root.context.getString(R.string.member_manage_name, row.title)
            menu.setOnClickListener { if (row.hasMenu && row.menuEnabled) manage(row) }
        }
    }
}
