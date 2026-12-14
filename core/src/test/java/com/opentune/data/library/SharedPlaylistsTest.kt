package com.opentune.data.library

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SharedPlaylistsTest {
    @Test
    fun extractsIdFromWebAndDeepLinks() {
        assertEquals("NQm2TP5N", SharedPlaylists.extractShareId("https://music.blynx.vip/p/NQm2TP5N"))
        assertEquals("NQm2TP5N", SharedPlaylists.extractShareId("https://music.blynx.vip/p/NQm2TP5N/"))
        assertEquals("abc_123-XY", SharedPlaylists.extractShareId("blynxmusic://p/abc_123-XY"))
        assertEquals(
            "roadTrip9",
            SharedPlaylists.extractShareId("Road Trip — listen in Blynx Music:\nhttps://music.blynx.vip/p/roadTrip9"),
        )
    }

    @Test
    fun ignoresInvalidOrForeignLinks() {
        assertNull(SharedPlaylists.extractShareId(null as String?))
        assertNull(SharedPlaylists.extractShareId("https://example.com/p/NQm2TP5N"))
        assertNull(SharedPlaylists.extractShareId("https://music.blynx.vip.evil.test/p/NQm2TP5N"))
        assertNull(SharedPlaylists.extractShareId("https://music.blynx.vip/p/ab"))
        assertNull(SharedPlaylists.extractShareId("https://music.blynx.vip/p/<script>"))
        assertNull(SharedPlaylists.extractShareId("https://music.blynx.vip/share/?song=abc12345678"))
    }
}
