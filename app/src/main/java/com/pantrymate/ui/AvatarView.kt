package com.pantrymate.ui

import android.content.Context
import android.util.AttributeSet
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import com.pantrymate.R

/** Local artwork shared by stable IDs; zero or an unknown ID falls back to initials. */
class AvatarView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : FrameLayout(context, attrs) {
    private val initials = TextView(context).apply {
        gravity = android.view.Gravity.CENTER
        setTextColor(ContextCompat.getColor(context, R.color.primary))
        setTypeface(typeface, android.graphics.Typeface.BOLD)
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    }
    private val image = ImageView(context).apply {
        scaleType = ImageView.ScaleType.FIT_CENTER
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    init {
        setBackgroundResource(R.drawable.bg_avatar)
        clipToOutline = true
        addView(initials, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        addView(image, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    }

    fun bind(name: String, avatarId: Int) {
        val words = name.trim().ifBlank { context.getString(R.string.app_name) }.split(Regex("\\s+"))
        initials.text = (if (words.size == 1) words.first().take(2)
            else words.first().take(1) + words.last().take(1)).uppercase(resources.configuration.locales[0])
        val drawable = LocalAvatars.options.find { it.id == avatarId }?.drawable ?: 0
        image.isVisible = drawable != 0
        initials.isVisible = drawable == 0
        image.setImageResource(drawable)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        initials.textSize = h / resources.displayMetrics.density * .36f
    }
}
