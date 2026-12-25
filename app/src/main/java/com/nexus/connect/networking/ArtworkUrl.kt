package com.nexus.connect.networking

import org.json.JSONObject

fun JSONObject.artworkUrl(): String? {
    val candidates = listOf(
        "cover_url",
        "artwork_url",
        "box_art_url",
        "image_url",
        "cover",
        "artwork",
        "box_art"
    )
    for (key in candidates) {
        val value = opt(key)
        val url = when (value) {
            is String -> value
            is JSONObject -> value.optString("url")
                .ifBlank { value.optString("src") }
                .ifBlank { value.optString("path") }
            else -> ""
        }.trim()
        if (url.isNotBlank() && !url.equals("null", ignoreCase = true)) return url
    }
    return null
}
