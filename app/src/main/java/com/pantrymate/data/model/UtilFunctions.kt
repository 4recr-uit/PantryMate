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