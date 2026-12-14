package com.opentune.ui.library

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class DiscoverAndCoverTest {
    @Test
    fun hookPositionEstimatesChorusAndFallsBackSafely() {
        assertEquals(60_000L, hookPositionMs("3:20"))
        assertEquals(18_000L, hookPositionMs("1:00"))
        assertEquals(15_000L, hookPositionMs("0:35"))
        assertEquals(6_000L, hookPositionMs("0:20"))
        assertEquals(1_080_000L, hookPositionMs("1:00:00"))
        assertEquals(45_000L, hookPositionMs(null))
        assertEquals(45_000L, hookPositionMs(""))
        assertEquals(45_000L, hookPositionMs("bad"))
    }

    @Test
    fun playlistCoverPresetsResolveGradientTokens() {
        val sunset = PlaylistCoverPresets.find("gradient:sunset")
        assertNotNull(sunset)
        assertEquals("Sunset", sunset?.label)
        assertNull(PlaylistCoverPresets.find("https://example.com/art.jpg"))
        assertNull(PlaylistCoverPresets.find("gradient:unknown"))
        assertNull(PlaylistCoverPresets.find(null))
    }
}
