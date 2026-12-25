package com.nexus.connect

import com.nexus.connect.networking.artworkUrl
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ArtworkUrlTest {
    @Test
    fun findsArtworkFromSupportedStringAndObjectFields() {
        assertEquals("/art/cover.jpg", JSONObject("""{"cover_art_path":"/art/cover.jpg"}""").artworkUrl())
        assertEquals(
            "/art/box.jpg",
            JSONObject("""{"artwork":{"path":"/art/box.jpg"}}""").artworkUrl()
        )
    }

    @Test
    fun ignoresBlankAndNullArtworkValues() {
        assertNull(JSONObject("""{"cover_url":"null","art_url":" "}""").artworkUrl())
    }
}
