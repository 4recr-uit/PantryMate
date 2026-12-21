package com.pantrymate.ui

import android.content.res.ColorStateList
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.pantrymate.R
import com.pantrymate.databinding.ItemInventoryIngredientBinding

internal class InventoryIngredientAdapter(
    private val click: (UiRow) -> Unit,
    private val menu: (UiRow, View) -> Unit
) : ListAdapter<UiRow, InventoryIngredientAdapter.Holder>(object : DiffUtil.ItemCallback<UiRow>() {
    override fun areItemsTheSame(old: UiRow, new: UiRow) = old.id == new.id
    override fun areContentsTheSame(old: UiRow, new: UiRow) = old == new
}) {
    class Holder(val binding: ItemInventoryIngredientBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
        val binding = ItemInventoryIngredientBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        val configuration = parent.resources.configuration
        if (configuration.screenWidthDp < 360 || configuration.fontScale >= 1.3f) {
            // Keep the name readable when the trailing expiry badge would take too much space.
            val column = binding.subtitle.parent as LinearLayout
            (binding.badge.parent as ViewGroup).removeView(binding.badge)
            column.addView(binding.badge, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (6 * parent.resources.displayMetrics.density).toInt() })
        }
        return Holder(binding)
    }

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val row = getItem(position)
        with(holder.binding) {
            title.text = row.title
            subtitle.text = row.subtitle
            badge.text = row.badge
            icon.setImageResource(row.icon)
            val container = when (row.tone) {
                R.color.warning -> R.color.warning_container
                R.color.error -> R.color.error_container
                else -> R.color.primary_container
            }
            val textTone = when (row.tone) {
                R.color.warning -> R.color.warning_text
                R.color.error -> R.color.error_text
                else -> row.tone
            }
            icon.imageTintList = ColorStateList.valueOf(ContextCompat.getColor(root.context, row.tone))
            val background = ColorStateList.valueOf(ContextCompat.getColor(root.context, container))
            icon.backgroundTintList = background
            badge.backgroundTintList = background
            badge.setTextColor(ContextCompat.getColor(root.context, textTone))
            root.setOnClickListener { click(row) }
            more.isEnabled = row.menuEnabled
            more.contentDescription = root.context.getString(R.string.more) + ": " + row.title
            more.setOnClickListener { menu(row, it) }
        }
    }
}
