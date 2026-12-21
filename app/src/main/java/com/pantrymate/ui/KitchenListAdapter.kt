package com.pantrymate.ui

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.pantrymate.R
import com.pantrymate.databinding.ItemKitchenBinding

class KitchenListAdapter(
    private val select: (UiRow) -> Unit,
    private val onDelete: (UiRow) -> Unit
) : ListAdapter<UiRow, KitchenListAdapter.Holder>(object : DiffUtil.ItemCallback<UiRow>() {
    override fun areItemsTheSame(oldItem: UiRow, newItem: UiRow) = oldItem.id == newItem.id
    override fun areContentsTheSame(oldItem: UiRow, newItem: UiRow) = oldItem == newItem
}) {
    class Holder(val binding: ItemKitchenBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        Holder(ItemKitchenBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val row = getItem(position)
        with(holder.binding) {
            title.text = row.title
            subtitle.text = row.subtitle
            initials.text = row.title.trim().split(Regex("\\s+"))
                .filter { it.isNotEmpty() }.take(2).joinToString("") { it.take(1) }.uppercase()
            root.isEnabled = row.menuEnabled
            root.alpha = if (row.menuEnabled) 1f else .5f
            root.setOnClickListener { if (row.menuEnabled) select(row) }
            delete.isVisible = row.hasMenu
            delete.isEnabled = row.menuEnabled
            delete.contentDescription = "${root.context.getString(R.string.delete_kitchen)}: ${row.title}"
            delete.setOnClickListener { if (row.menuEnabled) onDelete(row) }
        }
    }
}
