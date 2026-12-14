package com.opentune.data.library

import android.net.Uri
import com.opentune.data.Http
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/**
 * Publishes and imports shareable playlist links hosted on `https://music.blynx.vip/p/<id>`.
 */
object SharedPlaylists {
    const val BASE_URL = "https://music.blynx.vip"
    private val json = Json { ignoreUnknownKeys = true }
    private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()
    private val ID_REGEX = Regex("""^[A-Za-z0-9_-]{4,24}$""")

    @Serializable
    data class SharedSong(
        val videoId: String,
        val title: String,
        val artist: String = "",
        val thumbnailUrl: String? = null,
        val durationText: String? = null,
        val albumName: String? = null,
    )

    @Serializable
    data class PublishRequest(
        val name: String,
        val cover: String? = null,
        val songs: List<SharedSong>,
    )

    @Serializable
    data class PublishResponse(
        val id: String,
        val url: String,
        val name: String = "",
        val count: Int = 0,
    )

    @Serializable
    data class SharedPlaylist(
        val id: String,
        val name: String,
        val cover: String? = null,
        val songs: List<SharedSong> = emptyList(),
        val createdAt: Long = 0L,
    )

    /** Extracts `<id>` from `https://music.blynx.vip/p/<id>` or `blynxmusic://p/<id>`. */
    fun extractShareId(uri: Uri?): String? = extractShareId(uri?.toString())

    /** Extracts `<id>` from a raw URL or share text containing `https://music.blynx.vip/p/<id>` or `blynxmusic://p/<id>`. */
    fun extractShareId(text: String?): String? {
        val raw = text?.let { Regex("""(?:https?://|blynxmusic://)\S+""").find(it)?.value } ?: return null
        val parsed = runCatching { java.net.URI(raw) }.getOrNull() ?: return null
        val scheme = parsed.scheme?.lowercase() ?: return null
        val host = parsed.host?.lowercase() ?: ""
        val segments = parsed.path.orEmpty().trim('/').split('/').filter { it.isNotEmpty() }
        val candidate = when {
            scheme == "blynxmusic" && host == "p" -> segments.firstOrNull()
            (scheme == "https" || scheme == "http") && host == "music.blynx.vip" && segments.size >= 2 && segments[0] == "p" -> segments[1]
            else -> null
        } ?: return null
        return candidate.takeIf { ID_REGEX.matches(it) }
    }

    suspend fun publish(playlist: LocalPlaylist, baseUrl: String = BASE_URL): PublishResponse = withContext(Dispatchers.IO) {
        if (playlist.songs.isEmpty()) throw IOException("Add at least one song before sharing.")
        val payload = PublishRequest(
            name = playlist.name,
            cover = playlist.coverUrl,
            songs = playlist.songs.take(500).map {
                SharedSong(
                    videoId = it.videoId,
                    title = it.title,
                    artist = it.artist,
                    thumbnailUrl = it.thumbnailUrl,
                    durationText = it.durationText,
                    albumName = it.albumName,
                )
            },
        )
        val client = Http.client.newBuilder().callTimeout(15, TimeUnit.SECONDS).build()
        val req = Request.Builder()
            .url("${baseUrl.trimEnd('/')}/api/shared-playlists")
            .post(json.encodeToString(payload).toRequestBody(JSON_MEDIA))
            .build()
        client.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) throw IOException("Couldn't publish playlist (${resp.code})")
            json.decodeFromString<PublishResponse>(body)
        }
    }

    suspend fun fetch(id: String, baseUrl: String = BASE_URL): SharedPlaylist = withContext(Dispatchers.IO) {
        if (!ID_REGEX.matches(id)) throw IOException("Invalid shared playlist link")
        val client = Http.client.newBuilder().callTimeout(15, TimeUnit.SECONDS).build()
        val req = Request.Builder()
            .url("${baseUrl.trimEnd('/')}/api/shared-playlists/$id")
            .header("Cache-Control", "no-cache")
            .build()
        client.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) throw IOException("Shared playlist not found (${resp.code})")
            json.decodeFromString<SharedPlaylist>(body)
        }
    }

    /** Fetches [id] and creates a local copy in [LibraryStore], returning the new playlist ID. */
    suspend fun importIntoLibrary(id: String, baseUrl: String = BASE_URL): LocalPlaylist {
        val shared = fetch(id, baseUrl)
        val createdId = LibraryStore.createPlaylist(shared.name)
        if (!shared.cover.isNullOrBlank()) {
            LibraryStore.setPlaylistCover(createdId, shared.cover)
        }
        shared.songs.forEach { s ->
            LibraryStore.addToPlaylist(
                createdId,
                com.opentune.data.model.Song(
                    videoId = s.videoId,
                    title = s.title,
                    artist = s.artist,
                    thumbnailUrl = s.thumbnailUrl,
                    durationText = s.durationText,
                    albumName = s.albumName,
                ),
            )
        }
        return LibraryStore.playlist(createdId)
            ?: LocalPlaylist(createdId, shared.name, coverUrl = shared.cover)
    }
}
