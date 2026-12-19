package com.opentune.data.history

import android.content.Context
import android.content.SharedPreferences
import com.opentune.data.model.Song
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Home's genre and Discover mixes as they were last made, kept for [KEEP_MS]: opening Home,
 * or playing another song, shows the same mixes in the same order instead of making them again.
 * They're made afresh once they're older than that, or when a genre turns up that has no mix
 * yet (the first hours after an install, while artists' genres are still being looked up).
 */
object MixSnapshots {
    const val KEEP_MS = 12 * 60 * 60 * 1000L
    const val GENRES = "genres"
    const val DISCOVER = "discover"

    @Serializable
    internal data class Saved(val madeAt: Long, val mixes: List<SavedMix>)
    @Serializable
    internal data class SavedMix(val id: String, val title: String, val subtitle: String, val songs: List<Song>)

    private val json = Json { ignoreUnknownKeys = true }
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Any()
    private var prefs: SharedPreferences? = null
    private val saved = mapOf(GENRES to MutableStateFlow<Saved?>(null), DISCOVER to MutableStateFlow<Saved?>(null))
    private val shown = mapOf(GENRES to MutableStateFlow<List<DailyMixes.Mix>>(emptyList()), DISCOVER to MutableStateFlow<List<DailyMixes.Mix>>(emptyList()))
    private val ready = MutableStateFlow(true)
    /** Per-key revision, so an old disk read can never overwrite newer mixes saved while it was loading. */
    private val loadVersion = saved.keys.associateWith { 0L }.toMutableMap()
    private val loadedKeys = mutableSetOf<String>()

    /**
     * Starts reading the kept mixes on [Dispatchers.IO]. Application start must not wait on
     * SharedPreferences XML parsing or JSON decoding here: after a day away this cache is at its
     * largest, and it is only needed once Home asks for it.
     */
    fun init(context: Context) {
        val p = context.getSharedPreferences("home_mixes", Context.MODE_PRIVATE)
        val versions = synchronized(lock) {
            prefs = p
            loadedKeys.clear()
            ready.value = false
            saved.keys.associateWith { key -> (loadVersion.getValue(key) + 1).also { loadVersion[key] = it } }
        }
        ioScope.launch {
            for ((key, version) in versions) {
                val s = p.getString(key, null)?.let { runCatching { json.decodeFromString(Saved.serializer(), it) }.getOrNull() }
                synchronized(lock) {
                    if (loadVersion.getValue(key) == version) publish(key, s)
                    loadedKeys += key
                    if (loadedKeys.containsAll(saved.keys)) ready.value = true
                }
            }
        }
    }

    /** Waits until [init]'s background read has finished, or a snapshot has been saved for each key. */
    suspend fun awaitReady() { ready.first { it } }

    /** The mixes last made for [key]. */
    fun mixes(key: String): StateFlow<List<DailyMixes.Mix>> = shown.getValue(key).asStateFlow()

    /** When the mixes for [key] were made, or null if never. */
    fun madeAt(key: String): Long? = saved.getValue(key).value?.madeAt

    /**
     * Whether [key]'s mixes should be made again, given the ids a new making would have: they're
     * older than [KEEP_MS], there are none, or a mix would be added that isn't there.
     */
    fun due(key: String, ids: Collection<String>, nowMs: Long = System.currentTimeMillis()): Boolean =
        due(saved.getValue(key).value, ids, nowMs)

    internal fun due(s: Saved?, ids: Collection<String>, nowMs: Long): Boolean {
        if (s == null || s.mixes.isEmpty()) return true
        if (nowMs - s.madeAt >= KEEP_MS || nowMs < s.madeAt) return true
        val have = s.mixes.mapTo(HashSet()) { it.id }
        return ids.any { it !in have }
    }

    fun save(key: String, mixes: List<DailyMixes.Mix>, nowMs: Long = System.currentTimeMillis()) {
        val s = Saved(nowMs, mixes.map { SavedMix(it.id, it.title, it.subtitle, it.songs) })
        val p = synchronized(lock) {
            // Invalidate any read of the old value still in flight; this save is now the truth.
            loadVersion[key] = loadVersion.getValue(key) + 1
            publish(key, s)
            loadedKeys += key
            if (loadedKeys.containsAll(saved.keys)) ready.value = true
            prefs
        } ?: return
        ioScope.launch {
            runCatching { p.edit().putString(key, json.encodeToString(Saved.serializer(), s)).apply() }
        }
    }

    private fun publish(key: String, s: Saved?) {
        saved.getValue(key).value = s
        shown.getValue(key).value = s?.mixes.orEmpty().map { DailyMixes.Mix(it.id, it.title, it.subtitle, it.songs) }
    }
}
