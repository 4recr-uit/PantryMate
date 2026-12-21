package com.pantrymate

import android.content.Context
import androidx.appcompat.app.AppCompatDelegate

object Appearance {
    private val modes = listOf(AppCompatDelegate.MODE_NIGHT_NO, AppCompatDelegate.MODE_NIGHT_YES)

    fun selected(context: Context): Int {
        val mode = context.getSharedPreferences("appearance", Context.MODE_PRIVATE)
            .getInt("mode", AppCompatDelegate.MODE_NIGHT_NO)
        return modes.indexOf(mode).coerceAtLeast(0)
    }

    fun apply(context: Context) {
        AppCompatDelegate.setDefaultNightMode(modes[selected(context)])
    }

    fun select(context: Context, index: Int) {
        require(index in modes.indices)
        context.getSharedPreferences("appearance", Context.MODE_PRIVATE).edit()
            .putInt("mode", modes[index]).apply()
        apply(context)
    }
}
