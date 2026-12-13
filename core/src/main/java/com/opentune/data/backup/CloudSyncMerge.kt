package com.opentune.data.backup

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

/**
 * Three-way merge for Blynx Music's v1 sync/backup document (`settings`,
 * `library`, `history`). When [base] (the last synced snapshot) is present,
 * deletions made on either side since [base] are honoured while new additions
 * from both sides are kept. Without [base] (a new device's first sync), both
 * sides are unioned so nothing is lost.
 */
object CloudSyncMerge {
    private const val MAX_HISTORY = 10_000

    fun merge(base: JsonObject?, local: JsonObject, remote: JsonObject): JsonObject {
        val baseSettings = base?.obj("settings")
        val localSettings = local.obj("settings")
        val remoteSettings = remote.obj("settings")

        val baseLib = base?.obj("library")
        val localLib = local.obj("library")
        val remoteLib = remote.obj("library")

        return buildJsonObject {
            put("app", "Blynx Music")
            put("version", 1)
            put("settings", mergeObject(baseSettings, localSettings, remoteSettings))
            put("library", mergeLibrary(baseLib, localLib, remoteLib))
            put("history", mergeHistory(local.arr("history"), remote.arr("history")))
        }
    }

    private fun mergeObject(base: JsonObject?, local: JsonObject, remote: JsonObject): JsonObject =
        buildJsonObject {
            val keys = LinkedHashSet<String>().apply {
                addAll(remote.keys)
                addAll(local.keys)
            }
            for (key in keys) {
                val b = base?.get(key)
                val l = local[key]
                val r = remote[key]
                val chosen = when {
                    l == r -> l
                    base != null && l == b -> r
                    base != null && r == b -> l
                    // Both changed (or first sync with no base): keep local's value if present, else remote.
                    else -> l ?: r
                }
                if (chosen != null) put(key, chosen)
            }
        }

    private fun mergeLibrary(base: JsonObject?, local: JsonObject, remote: JsonObject): JsonObject =
        buildJsonObject {
            // Preserve any extra library keys via object merge first, then overwrite structured collections.
            val extra = mergeObject(base, local, remote)
            for ((k, v) in extra) {
                if (k !in STRUCTURED_LIBRARY_KEYS) put(k, v)
            }
            put("liked", mergeLiked(base?.arr("liked"), local.arr("liked"), remote.arr("liked")))
            put("playlists", mergePlaylists(base?.arr("playlists"), local.arr("playlists"), remote.arr("playlists")))
            put("disliked", mergeStringSet(base?.arr("disliked"), local.arr("disliked"), remote.arr("disliked")))
            put("savedLists", mergeByKey(
                base?.arr("savedLists"), local.arr("savedLists"), remote.arr("savedLists"),
                keyOf = { it.str("browseId") },
                sortDesc = { it.lng("savedAt") },
            ))
            put("hiddenSongs", mergeByKey(
                base?.arr("hiddenSongs"), local.arr("hiddenSongs"), remote.arr("hiddenSongs"),
                keyOf = { it.str("videoId") },
                sortDesc = { it.lng("hiddenAt") },
            ))
            put("hiddenArtists", mergeByKey(
                base?.arr("hiddenArtists"), local.arr("hiddenArtists"), remote.arr("hiddenArtists"),
                keyOf = { it.str("name")?.lowercase() },
                sortDesc = { it.lng("hiddenAt") },
            ))
            put("smartPlaylists", mergeByKey(
                base?.arr("smartPlaylists"), local.arr("smartPlaylists"), remote.arr("smartPlaylists"),
                keyOf = { it.str("id") },
                sortDesc = { it.lng("createdAt") },
            ))
        }

    private fun mergeLiked(base: List<JsonElement>?, local: List<JsonElement>, remote: List<JsonElement>): JsonArray =
        mergeByKey(
            base, local, remote,
            keyOf = { it.str("videoId") },
            pick = { l, r -> if (r.lng("likedAt") > l.lng("likedAt")) r else l },
            sortDesc = { it.lng("likedAt") },
        )

    private fun mergePlaylists(
        base: List<JsonElement>?,
        local: List<JsonElement>,
        remote: List<JsonElement>,
    ): JsonArray {
        val baseMap = base?.mapNotNull { el -> el.asObj()?.let { o -> o.str("id")?.let { it to o } } }?.toMap()
        val localMap = LinkedHashMap<String, JsonObject>()
        for (el in local) el.asObj()?.let { o -> o.str("id")?.let { localMap[it] = o } }
        val remoteMap = LinkedHashMap<String, JsonObject>()
        for (el in remote) el.asObj()?.let { o -> o.str("id")?.let { remoteMap[it] = o } }

        val ids = LinkedHashSet<String>().apply {
            addAll(localMap.keys)
            addAll(remoteMap.keys)
        }
        val out = ArrayList<JsonObject>(ids.size)
        for (id in ids) {
            val b = baseMap?.get(id)
            val l = localMap[id]
            val r = remoteMap[id]
            val merged = when {
                l != null && r != null -> mergePlaylist(b, l, r)
                l != null -> if (b != null) null else l // deleted remotely if it existed in base
                r != null -> if (b != null) null else r // deleted locally if it existed in base
                else -> null
            }
            if (merged != null) out.add(merged)
        }
        return JsonArray(out)
    }

    private fun mergePlaylist(base: JsonObject?, local: JsonObject, remote: JsonObject): JsonObject {
        val mergedFields = mergeObject(base, local, remote)
        val mergedSongs = mergeByKey(
            base?.arr("songs"), local.arr("songs"), remote.arr("songs"),
            keyOf = { it.str("videoId") },
            // Preserve playlist order rather than re-sorting.
            sortDesc = null,
        )
        return buildJsonObject {
            for ((k, v) in mergedFields) {
                if (k != "songs") put(k, v)
            }
            put("songs", mergedSongs)
        }
    }

    private fun mergeByKey(
        base: List<JsonElement>?,
        local: List<JsonElement>,
        remote: List<JsonElement>,
        keyOf: (JsonObject) -> String?,
        pick: (JsonObject, JsonObject) -> JsonObject = { l, _ -> l },
        sortDesc: ((JsonObject) -> Long)?,
    ): JsonArray {
        val baseKeys = base?.mapNotNull { it.asObj()?.let(keyOf) }?.toSet()
        val localMap = LinkedHashMap<String, JsonObject>()
        for (el in local) el.asObj()?.let { o -> keyOf(o)?.let { localMap[it] = o } }
        val remoteMap = LinkedHashMap<String, JsonObject>()
        for (el in remote) el.asObj()?.let { o -> keyOf(o)?.let { remoteMap[it] = o } }

        val keys = LinkedHashSet<String>().apply {
            addAll(localMap.keys)
            addAll(remoteMap.keys)
        }
        val out = ArrayList<JsonObject>(keys.size)
        for (key in keys) {
            val inBase = baseKeys != null && key in baseKeys
            val l = localMap[key]
            val r = remoteMap[key]
            val chosen = when {
                l != null && r != null -> pick(l, r)
                l != null -> if (inBase) null else l
                r != null -> if (inBase) null else r
                else -> null
            }
            if (chosen != null) out.add(chosen)
        }
        val ordered = if (sortDesc != null) out.sortedByDescending(sortDesc) else out
        return JsonArray(ordered)
    }

    private fun mergeStringSet(
        base: List<JsonElement>?,
        local: List<JsonElement>,
        remote: List<JsonElement>,
    ): JsonArray {
        val baseSet = base?.mapNotNull { it.jsonPrimitive.contentOrNull }?.toSet()
        val localSet = local.mapNotNull { it.jsonPrimitive.contentOrNull }.toCollection(LinkedHashSet())
        val remoteSet = remote.mapNotNull { it.jsonPrimitive.contentOrNull }.toCollection(LinkedHashSet())
        val all = LinkedHashSet<String>().apply {
            addAll(localSet)
            addAll(remoteSet)
        }
        val out = all.filter { item ->
            val inL = item in localSet
            val inR = item in remoteSet
            val inB = baseSet != null && item in baseSet
            (inL && inR) || (inL && !inB) || (inR && !inB)
        }
        return JsonArray(out.map(::JsonPrimitive))
    }

    private fun mergeHistory(local: List<JsonElement>, remote: List<JsonElement>): JsonArray {
        val byPlay = LinkedHashMap<Pair<String, Long>, JsonObject>()
        fun addAll(items: List<JsonElement>) {
            for (el in items) {
                val o = el.asObj() ?: continue
                val vid = o.str("videoId") ?: continue
                val playedAt = o.lng("playedAt")
                val key = vid to playedAt
                val existing = byPlay[key]
                if (existing == null || o.lng("listenedMs") > existing.lng("listenedMs")) {
                    byPlay[key] = o
                }
            }
        }
        addAll(local)
        addAll(remote)
        val sorted = byPlay.values.sortedByDescending { it.lng("playedAt") }.take(MAX_HISTORY)
        return JsonArray(sorted)
    }

    private val STRUCTURED_LIBRARY_KEYS = setOf(
        "liked", "playlists", "disliked", "savedLists",
        "hiddenSongs", "hiddenArtists", "smartPlaylists",
    )

    private fun JsonElement.asObj(): JsonObject? = this as? JsonObject
    private fun JsonObject.obj(key: String): JsonObject = (this[key] as? JsonObject) ?: JsonObject(emptyMap())
    private fun JsonObject.arr(key: String): List<JsonElement> = (this[key] as? JsonArray)?.toList().orEmpty()
    private fun JsonObject.str(key: String): String? = this[key]?.jsonPrimitive?.contentOrNull
    private fun JsonObject.lng(key: String): Long = this[key]?.jsonPrimitive?.longOrNull ?: 0L
}
