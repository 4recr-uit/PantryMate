package com.pantrymate.data.model

import java.util.UUID

const val DAY = 86_400_000L

fun today(): Long {
    val local = java.util.Calendar.getInstance()
    return java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply {
        clear(); set(
        local.get(java.util.Calendar.YEAR),
        local.get(java.util.Calendar.MONTH),
        local.get(java.util.Calendar.DAY_OF_MONTH)
    )
    }.timeInMillis
}

fun newId(): String = UUID.randomUUID().toString()

private val combiningMarks = Regex("\\p{M}+")
private val searchWhitespace = Regex("\\s+")

fun String.searchText(): String = java.text.Normalizer.normalize(this, java.text.Normalizer.Form.NFD)
    .replace(combiningMarks, "")
    .lowercase(java.util.Locale.ROOT)
    .replace('đ', 'd')
    .trim()
    .replace(searchWhitespace, " ")
