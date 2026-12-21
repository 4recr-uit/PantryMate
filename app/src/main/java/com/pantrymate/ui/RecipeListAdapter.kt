package com.pantrymate.ui

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.pantrymate.R
import com.pantrymate.databinding.ItemRecipeBinding

internal class RecipeListAdapter(private val click: (UiRow) -> Unit) :
    ListAdapter<UiRow, RecipeListAdapter.Holder>(object : DiffUtil.ItemCallback<UiRow>() {
        override fun areItemsTheSame(old: UiRow, new: UiRow) = old.id == new.id
        override fun areContentsTheSame(old: UiRow, new: UiRow) = old == new
    }) {
    class Holder(val b: ItemRecipeBinding) : RecyclerView.ViewHolder(b.root)
    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) = Holder(
        ItemRecipeBinding.inflate(LayoutInflater.from(parent.context), parent, false)
    )
    override fun onBindViewHolder(holder: Holder, position: Int) {
        val row = getItem(position)
        with(holder.b) {
            title.text = row.title
            description.text = row.subtitle
            description.isVisible = row.subtitle.isNotBlank()
            badge.text = row.badge
            badge.setTextColor(ContextCompat.getColor(root.context,
                if (row.tone == R.color.warning) R.color.warning_text else row.tone))
            root.setOnClickListener { click(row) }
        }
    }
}
