package com.opentune.data

import com.opentune.ui.LinkTarget
import com.opentune.ui.Links
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LinksTest {
    @Test fun songLinks() {
        assertEquals(LinkTarget.Song("dQw4w9WgXcQ"), Links.parse("https://music.youtube.com/watch?v=dQw4w9WgXcQ&si=abc"))
        assertEquals(LinkTarget.Song("dQw4w9WgXcQ"), Links.parse("https://youtu.be/dQw4w9WgXcQ?si=abc"))
        assertEquals(LinkTarget.Song("dQw4w9WgXcQ"), Links.parse("Listen: https://www.youtube.com/watch?v=dQw4w9WgXcQ"))
    }

    @Test fun pages() {
        assertEquals(LinkTarget.Browse("VLPL123"), Links.parse("https://music.youtube.com/playlist?list=PL123"))
        assertEquals(LinkTarget.Browse("MPREb_abc"), Links.parse("https://music.youtube.com/browse/MPREb_abc"))
        assertEquals(LinkTarget.Browse("UCabc"), Links.parse("https://music.youtube.com/channel/UCabc"))
    }

    @Test fun blynxSharesOpenTheSameTargets() {
        assertEquals(LinkTarget.Song("dQw4w9WgXcQ"), Links.parse("Shared: https://music.blynx.vip/share/?song=dQw4w9WgXcQ&q=Example"))
        assertEquals(LinkTarget.Browse("VLPL123"), Links.parse("blynxmusic://share/?playlist=PL123"))
        assertEquals(LinkTarget.Browse("MPREb_abc"), Links.parse("https://music.blynx.vip/share/?browse=MPREb_abc"))
        assertEquals(LinkTarget.SharedPlaylist("NQm2TP5N"), Links.parse("https://music.blynx.vip/p/NQm2TP5N"))
        assertEquals(LinkTarget.SharedPlaylist("NQm2TP5N"), Links.parse("blynxmusic://p/NQm2TP5N"))
        assertNull(Links.parse("https://music.blynx.vip.example/share/?song=dQw4w9WgXcQ"))
    }

    @Test fun otherLinksAreIgnored() {
        assertNull(Links.parse("https://example.com/watch?v=dQw4w9WgXcQ"))
        assertNull(Links.parse("no link here"))
        assertNull(Links.parse("https://music.youtube.com/watch?v=<script>"))
    }
}
