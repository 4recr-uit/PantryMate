package com.pantrymate.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.pantrymate.MainActivity
import com.pantrymate.R
import com.pantrymate.databinding.BottomSheetAvatarPickerBinding
import com.pantrymate.databinding.ItemAvatarOptionBinding

class AvatarPickerBottomSheet : BindingSheet<BottomSheetAvatarPickerBinding>(BottomSheetAvatarPickerBinding::inflate) {
    private val auth get() = (requireActivity() as MainActivity).authViewModel
    private var selectedId = 0
    private val rows = AvatarOptionAdapter { id ->
        selectedId = id
        b.error.isVisible = false
        render()
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        selectedId = (savedInstanceState?.getInt("selectedId") ?: auth.uiState.value.profile?.avatarId ?: 0)
            .takeIf { it in 0..10 } ?: 0
        val config = resources.configuration
        b.list.layoutManager = GridLayoutManager(requireContext(), if (config.screenWidthDp >= 400 && config.fontScale <= 1.2f) 4 else 3)
        b.list.adapter = rows
        b.cancel.setOnClickListener { dismiss() }
        b.save.setOnClickListener {
            val state = auth.uiState.value
            val profile = state.profile ?: return@setOnClickListener
            if (state.isLoading || profile.uid != requireArguments().getString("uid")) return@setOnClickListener
            if (selectedId == profile.avatarId) return@setOnClickListener dismiss()
            b.error.isVisible = false
            auth.updateAvatar(selectedId) { error ->
                if (this.view === view) {
                    b.error.text = error
                    b.error.isVisible = error != null
                    if (error == null) {
                        Toast.makeText(requireContext(), R.string.avatar_saved, Toast.LENGTH_SHORT).show()
                        dismissAllowingStateLoss()
                    }
                }
            }
        }
        render()
        observe { auth.uiState.collect { render() } }
    }

    private fun render() {
        val state = auth.uiState.value
        val profile = state.profile ?: return dismissAllowingStateLoss()
        if (profile.uid != requireArguments().getString("uid")) return dismissAllowingStateLoss()
        isCancelable = !state.isLoading
        b.save.isEnabled = !state.isLoading
        b.cancel.isEnabled = !state.isLoading
        b.loading.isVisible = state.isLoading
        rows.submitList(LocalAvatars.options.map {
            AvatarChoice(it, it.id == selectedId, !state.isLoading, profile.displayName)
        })
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putInt("selectedId", selectedId)
        super.onSaveInstanceState(outState)
    }

    override fun onStart() {
        super.onStart()
        (dialog as? BottomSheetDialog)?.behavior?.state = BottomSheetBehavior.STATE_EXPANDED
    }

    override fun onDestroyView() {
        b.list.adapter = null
        super.onDestroyView()
    }
}

private data class AvatarChoice(val avatar: LocalAvatar, val selected: Boolean, val enabled: Boolean, val name: String)

private class AvatarOptionAdapter(private val select: (Int) -> Unit) :
    ListAdapter<AvatarChoice, AvatarOptionAdapter.Holder>(object : DiffUtil.ItemCallback<AvatarChoice>() {
        override fun areItemsTheSame(oldItem: AvatarChoice, newItem: AvatarChoice) = oldItem.avatar.id == newItem.avatar.id
        override fun areContentsTheSame(oldItem: AvatarChoice, newItem: AvatarChoice) = oldItem == newItem
    }) {
    class Holder(val binding: ItemAvatarOptionBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        Holder(ItemAvatarOptionBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val row = getItem(position)
        with(holder.binding) {
            avatar.bind(row.name, row.avatar.id)
            label.setText(row.avatar.label)
            root.isSelected = row.selected
            root.isEnabled = row.enabled
            root.alpha = if (row.enabled) 1f else .55f
            root.strokeWidth = ((if (row.selected) 2 else 1) * root.resources.displayMetrics.density).toInt()
            root.strokeColor = ContextCompat.getColor(root.context, if (row.selected) R.color.primary else R.color.outline)
            root.setCardBackgroundColor(ContextCompat.getColor(root.context, if (row.selected) R.color.primary_container else R.color.background))
            root.contentDescription = if (row.selected) root.context.getString(R.string.avatar_selected, label.text) else label.text
            root.setOnClickListener { if (row.enabled) select(row.avatar.id) }
        }
    }
}
