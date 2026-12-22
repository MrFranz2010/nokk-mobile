package com.nokk.mobile.voice

fun isNetworkOrServerError(error: String?): Boolean {
    if (error.isNullOrBlank()) return false
    val e = error.lowercase()
    return e.contains("raggiungibile") ||
        e.contains("rete") ||
        e.contains("timeout") ||
        e.contains("codice 5") ||
        e.contains("non riuscita")
}