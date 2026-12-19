package com.pantrymate.ui

import android.graphics.Paint
import android.content.res.ColorStateList
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.pantrymate.R
import com.pantrymate.databinding.ItemContentBinding

enum class RowKind { ACTIVITY, KITCHEN, MEMBER, INGREDIENT, EXPIRING, RECIPE, RECIPE_INGREDIENT, SHOPPING, NOTIFICATION, HEADER }
data class UiRow(
    val id: String,
    val title: String,
    val subtitle: String = "",
    val badge: String = "",
    val kind: RowKind,
    val icon: Int = R.drawable.ic_leaf,
    val tone: Int = R.color.primary,
    val purchased: Boolean = false,
    val hasMenu: Boolean = false,
    val menuEnabled: Boolean = true
)

/** Typed XML item bindings; all events are delegated to the caller. */
class PantryListAdapter(
    private val click: (UiRow) -> Unit,
    private val menu: (UiRow, View) -> Unit = { _, _ -> },
    private val toggle: (UiRow) -> Unit = {}
) : ListAdapter<UiRow, PantryListAdapter.Holder>(object : DiffUtil.ItemCallback<UiRow>() {

    override fun areItemsTheSame(oldItem: UiRow, newItem: UiRow) =
        oldItem.id == newItem.id && oldItem.kind == newItem.kind

    override fun areContentsTheSame(oldItem: UiRow, newItem: UiRow) = oldItem == newItem
}) {
    class Holder(val binding: ItemContentBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
        val inflater = LayoutInflater.from(parent.context)
        return Holder(ItemContentBinding.inflate(inflater, parent, false))
    }

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val row = getItem(position)
        val b = holder.binding
        val context = b.root.context

        val textColumn = b.title.parent as android.widget.LinearLayout
        val columnParams = textColumn.layoutParams as android.widget.LinearLayout.LayoutParams
        columnParams.marginStart = if (row.kind in setOf(RowKind.RECIPE, RowKind.ACTIVITY)) 0 else context.resources.getDimensionPixelSize(R.dimen.space_12)
        textColumn.layoutParams = columnParams
        b.title.text = row.title
        b.subtitle.text = row.subtitle
        b.badge.text = row.badge

        b.subtitle.isVisible = row.subtitle.isNotBlank()
        b.badge.isVisible = row.badge.isNotBlank()

        b.icon.setImageResource(row.icon)
        b.icon.isVisible = row.kind !in setOf(RowKind.HEADER, RowKind.RECIPE, RowKind.ACTIVITY)

        val textTone = when (row.tone) {
            R.color.warning -> R.color.warning_text
            R.color.error -> R.color.error_text
            else -> row.tone
        }

        b.badge.setTextColor(ContextCompat.getColor(context, textTone))
        b.icon.imageTintList = ColorStateList.valueOf(ContextCompat.getColor(context, row.tone))

        val container = when (row.tone) {
            R.color.warning -> R.color.warning_container
            R.color.error -> R.color.error_container
            else -> R.color.primary_container
        }

        b.icon.backgroundTintList =
            ColorStateList.valueOf(ContextCompat.getColor(context, container))
        b.title.paintFlags =
            if (row.purchased) b.title.paintFlags or Paint.STRIKE_THRU_TEXT_FLAG else b.title.paintFlags and Paint.STRIKE_THRU_TEXT_FLAG.inv()

        b.root.alpha = if (row.purchased) 0.65f else 1f

        b.checked.isVisible = row.kind == RowKind.SHOPPING
        b.checked.isSaveEnabled = false
        b.checked.isChecked = row.purchased
        b.checked.jumpDrawablesToCurrentState()
        b.checked.contentDescription =
            context.getString(if (row.purchased) R.string.undo_purchased else R.string.mark_purchased) + ": " + row.title
        b.checked.setOnClickListener { toggle(row) }

        b.more.isVisible = row.kind == RowKind.SHOPPING || row.hasMenu
        b.more.isEnabled = row.menuEnabled
        val isKitchen = row.kind == RowKind.KITCHEN
        b.more.setImageResource(if (isKitchen) R.drawable.ic_delete else R.drawable.ic_more)
        b.more.setOnClickListener { menu(row, it) }
        b.more.contentDescription =
            context.getString(if (isKitchen) R.string.delete_kitchen else R.string.more) + ": " + row.title

        b.root.setOnClickListener { click(row) }
        b.root.isClickable =
            row.kind !in setOf(RowKind.HEADER, RowKind.RECIPE_INGREDIENT, RowKind.MEMBER, RowKind.ACTIVITY)
        b.root.isFocusable = b.root.isClickable
    }
}
