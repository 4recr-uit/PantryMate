package com.pantrymate.ui

import android.content.res.ColorStateList
import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.LinearLayout
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.pantrymate.R
import com.pantrymate.databinding.ItemRecipeIngredientBinding

internal class RecipeDetailAdapter : ListAdapter<UiRow, RecipeDetailAdapter.Holder>(object : DiffUtil.ItemCallback<UiRow>() {
    override fun areItemsTheSame(old: UiRow, new: UiRow) = old.id == new.id
    override fun areContentsTheSame(old: UiRow, new: UiRow) = old == new
}) {
    class Holder(val b: ItemRecipeIngredientBinding) : RecyclerView.ViewHolder(b.root)
    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) = Holder(
        ItemRecipeIngredientBinding.inflate(LayoutInflater.from(parent.context), parent, false)
    )
    override fun onBindViewHolder(holder: Holder, position: Int) {
        val row = getItem(position)
        val header = row.kind == RowKind.HEADER
        with(holder.b) {
            title.text = row.title
            description.text = row.subtitle
            description.isVisible = header && row.subtitle.isNotBlank()
            quantity.text = row.subtitle
            quantity.isVisible = !header
            badge.text = row.badge
            badge.isVisible = row.badge.isNotBlank()
            badge.setTextColor(ContextCompat.getColor(root.context,
                if (row.tone == R.color.warning) R.color.warning_text else row.tone))
            icon.isVisible = !header
            icon.setImageResource(row.icon)
            icon.imageTintList = ColorStateList.valueOf(ContextCompat.getColor(root.context, row.tone))
            val params = info.layoutParams as LinearLayout.LayoutParams
            params.marginStart = if (header) 0 else root.resources.getDimensionPixelSize(R.dimen.space_12)
            info.layoutParams = params
            divider.isVisible = !header
        }
    }
}
