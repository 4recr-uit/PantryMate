package com.pantrymate.ui

import android.graphics.Paint
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.pantrymate.R
import com.pantrymate.databinding.ItemShoppingBinding

internal class ShoppingListAdapter(
    private val click: (UiRow) -> Unit,
    private val menu: (UiRow) -> Unit,
    private val toggle: (UiRow) -> Unit
) : ListAdapter<UiRow, ShoppingListAdapter.Holder>(object : DiffUtil.ItemCallback<UiRow>() {
    override fun areItemsTheSame(old: UiRow, new: UiRow) = old.id == new.id
    override fun areContentsTheSame(old: UiRow, new: UiRow) = old == new
}) {
    class Holder(val b: ItemShoppingBinding) : RecyclerView.ViewHolder(b.root)
    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) = Holder(
        ItemShoppingBinding.inflate(LayoutInflater.from(parent.context), parent, false)
    )
    override fun onBindViewHolder(holder: Holder, position: Int) {
        val row = getItem(position)
        with(holder.b) {
            title.text = row.title
            subtitle.text = row.subtitle
            badge.text = row.badge
            badge.isVisible = row.badge.isNotBlank()
            title.paintFlags = if (row.purchased) title.paintFlags or Paint.STRIKE_THRU_TEXT_FLAG
                else title.paintFlags and Paint.STRIKE_THRU_TEXT_FLAG.inv()
            root.alpha = if (row.purchased) 0.65f else 1f
            checked.isChecked = row.purchased
            checked.jumpDrawablesToCurrentState()
            checked.isEnabled = row.menuEnabled
            checked.contentDescription = root.context.getString(
                if (row.purchased) R.string.undo_purchased else R.string.mark_purchased) + ": " + row.title
            checked.setOnClickListener {
                // A purchase is only completed after the pantry form saves successfully.
                checked.isChecked = row.purchased
                checked.jumpDrawablesToCurrentState()
                toggle(row)
            }
            info.isEnabled = row.menuEnabled
            more.isEnabled = row.menuEnabled
            info.setOnClickListener { click(row) }
            more.contentDescription = root.context.getString(R.string.more) + ": " + row.title
            more.setOnClickListener { menu(row) }
        }
    }
}
