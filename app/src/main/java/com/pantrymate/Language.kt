package com.pantrymate

import android.content.Context
import android.content.res.Configuration
import java.util.Locale

/** App language: leaves measurement values and the device clock locale unchanged. */
object Language {
    private lateinit var application: Context
    fun initialize(context: Context) { application = context.applicationContext }
    fun code(): String = code(application)
    fun code(context: Context): String = context.getSharedPreferences("language", Context.MODE_PRIVATE)
        .getString("code", "en").let { if (it == "vi") "vi" else "en" }
    fun select(context: Context, code: String) {
        require(code == "en" || code == "vi")
        context.getSharedPreferences("language", Context.MODE_PRIVATE).edit().putString("code", code).apply()
    }
    fun wrap(context: Context): Context {
        val configuration = Configuration(context.resources.configuration)
        configuration.setLocale(Locale.forLanguageTag(code(context)))
        return context.createConfigurationContext(configuration)
    }
    fun text(id: Int, vararg args: Any): String = wrap(application).getString(id, *args)
    fun location(value: String): String = when(value) {
        "Fridge" -> text(R.string.fridge)
        "Freezer" -> text(R.string.freezer)
        "Pantry" -> text(R.string.storage_pantry)
        else -> value
    }
    fun role(value: String): String = when(value) {
        "Owner" -> text(R.string.owner)
        "Member" -> text(R.string.member)
        else -> value
    }
}
