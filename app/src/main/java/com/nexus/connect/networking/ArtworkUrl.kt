package com.nexus.connect.networking

import org.json.JSONObject

fun JSONObject.artworkUrl(): String? {
    val candidates = listOf(
        "cover_url",
        "cover_art_url",
        "artwork_url",
        "art_url",
        "box_art_url",
        "thumbnail_url",
        "image_url",
        "cover",
        "cover_art",
        "cover_art_path",
        "artwork",
        "artwork_path",
        "box_art",
        "box_art_path",
        "thumbnail",
        "image_path"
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
