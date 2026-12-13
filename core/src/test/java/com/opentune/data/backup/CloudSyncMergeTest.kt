package com.opentune.data.backup

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CloudSyncMergeTest {
    private fun obj(raw: String): JsonObject = Json.parseToJsonElement(raw).jsonObject

    @Test
    fun firstSyncWithoutBaseUnionsLikesPlaylistsAndHistory() {
        val local = obj("""{
            "app": "Blynx Music", "version": 1,
            "settings": {"theme": "dark"},
            "library": {
                "liked": [{"videoId": "a", "title": "A", "artist": "Art", "likedAt": 100}],
                "playlists": [{"id": "p1", "name": "Road", "songs": [{"videoId": "s1", "title": "S1", "artist": "X"}]}],
                "savedLists": [{"browseId": "b1", "title": "Album 1", "savedAt": 50}]
            },
            "history": [{"videoId": "h1", "title": "H1", "artist": "X", "playedAt": 200, "listenedMs": 30000}]
        }""")
        val remote = obj("""{
            "app": "Blynx Music", "version": 1,
            "settings": {"theme": "dark", "crossfade": true},
            "library": {
                "liked": [{"videoId": "b", "title": "B", "artist": "Art", "likedAt": 200}],
                "playlists": [
                    {"id": "p1", "name": "Road", "songs": [{"videoId": "s2", "title": "S2", "artist": "Y"}]},
                    {"id": "p2", "name": "Gym", "songs": []}
                ],
                "savedLists": [{"browseId": "b2", "title": "Album 2", "savedAt": 90}]
            },
            "history": [
                {"videoId": "h1", "title": "H1", "artist": "X", "playedAt": 200, "listenedMs": 60000},
                {"videoId": "h2", "title": "H2", "artist": "Y", "playedAt": 300, "listenedMs": 45000}
            ]
        }""")

        val merged = CloudSyncMerge.merge(base = null, local = local, remote = remote)
        val lib = merged.getValue("library").jsonObject

        // Liked unioned, newest likedAt first.
        assertEquals(listOf("b", "a"), lib.getValue("liked").jsonArray.map { it.jsonObject.getValue("videoId").jsonPrimitive.content })

        // Playlists unioned and shared playlist songs merged without losing either side.
        val playlists = lib.getValue("playlists").jsonArray.associateBy { it.jsonObject.getValue("id").jsonPrimitive.content }
        assertEquals(setOf("p1", "p2"), playlists.keys)
        assertEquals(
            listOf("s1", "s2"),
            playlists.getValue("p1").jsonObject.getValue("songs").jsonArray.map { it.jsonObject.getValue("videoId").jsonPrimitive.content },
        )

        // History deduplicated by (videoId, playedAt) keeping max listenedMs, newest first.
        val hist = merged.getValue("history").jsonArray
        assertEquals(listOf("h2", "h1"), hist.map { it.jsonObject.getValue("videoId").jsonPrimitive.content })
        assertEquals(60000L, hist[1].jsonObject.getValue("listenedMs").jsonPrimitive.long)

        // Settings unioned.
        assertEquals("true", merged.getValue("settings").jsonObject.getValue("crossfade").jsonPrimitive.content)
    }

    @Test
    fun threeWayMergeHonoursDeletionsAndAdditionsFromBothSides() {
        val base = obj("""{
            "app": "Blynx Music", "version": 1,
            "settings": {"theme": "dark", "gapless": true},
            "library": {
                "liked": [
                    {"videoId": "keep", "title": "Keep", "artist": "A", "likedAt": 100},
                    {"videoId": "unlikedOnWeb", "title": "Drop1", "artist": "A", "likedAt": 90},
                    {"videoId": "unlikedOnPhone", "title": "Drop2", "artist": "A", "likedAt": 80}
                ],
                "playlists": [
                    {"id": "p1", "name": "Chill", "songs": [
                        {"videoId": "s1", "title": "S1", "artist": "A"},
                        {"videoId": "s2", "title": "S2", "artist": "A"}
                    ]},
                    {"id": "oldPl", "name": "Old", "songs": []}
                ]
            },
            "history": []
        }""")

        // Phone: unliked "unlikedOnPhone", liked "newPhone", added "s3" to p1, created "phonePl", changed theme.
        val local = obj("""{
            "app": "Blynx Music", "version": 1,
            "settings": {"theme": "light", "gapless": true},
            "library": {
                "liked": [
                    {"videoId": "newPhone", "title": "NewP", "artist": "A", "likedAt": 300},
                    {"videoId": "keep", "title": "Keep", "artist": "A", "likedAt": 100},
                    {"videoId": "unlikedOnWeb", "title": "Drop1", "artist": "A", "likedAt": 90}
                ],
                "playlists": [
                    {"id": "p1", "name": "Chill", "songs": [
                        {"videoId": "s1", "title": "S1", "artist": "A"},
                        {"videoId": "s2", "title": "S2", "artist": "A"},
                        {"videoId": "s3", "title": "S3", "artist": "A"}
                    ]},
                    {"id": "oldPl", "name": "Old", "songs": []},
                    {"id": "phonePl", "name": "Phone Mix", "songs": []}
                ]
            },
            "history": []
        }""")

        // Web: unliked "unlikedOnWeb", removed "s2" from p1, renamed p1 to "Late Night", deleted "oldPl", turned off gapless.
        val remote = obj("""{
            "app": "Blynx Music", "version": 1,
            "settings": {"theme": "dark", "gapless": false},
            "library": {
                "liked": [
                    {"videoId": "keep", "title": "Keep", "artist": "A", "likedAt": 100},
                    {"videoId": "unlikedOnPhone", "title": "Drop2", "artist": "A", "likedAt": 80}
                ],
                "playlists": [
                    {"id": "p1", "name": "Late Night", "songs": [
                        {"videoId": "s1", "title": "S1", "artist": "A"}
                    ]}
                ]
            },
            "history": []
        }""")

        val merged = CloudSyncMerge.merge(base = base, local = local, remote = remote)
        val lib = merged.getValue("library").jsonObject

        // Both unlikes respected, new phone like kept.
        assertEquals(
            listOf("newPhone", "keep"),
            lib.getValue("liked").jsonArray.map { it.jsonObject.getValue("videoId").jsonPrimitive.content },
        )

        // Playlists: oldPl deleted, phonePl kept, p1 renamed to "Late Night" with s1 + s3 (s2 removed!).
        val playlists = lib.getValue("playlists").jsonArray.associateBy { it.jsonObject.getValue("id").jsonPrimitive.content }
        assertNull(playlists["oldPl"])
        assertEquals(setOf("p1", "phonePl"), playlists.keys)
        val p1 = playlists.getValue("p1").jsonObject
        assertEquals("Late Night", p1.getValue("name").jsonPrimitive.content)
        assertEquals(
            listOf("s1", "s3"),
            p1.getValue("songs").jsonArray.map { it.jsonObject.getValue("videoId").jsonPrimitive.content },
        )

        // Settings: phone's theme + web's gapless both preserved!
        val settings = merged.getValue("settings").jsonObject
        assertEquals("light", settings.getValue("theme").jsonPrimitive.content)
        assertEquals("false", settings.getValue("gapless").jsonPrimitive.content)
    }
}
