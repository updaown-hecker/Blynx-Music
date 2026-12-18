package com.opentune.data.library

import android.content.Context
import android.graphics.BitmapFactory
import com.opentune.data.Http
import com.opentune.data.model.PLAYER_ART_PX
import com.opentune.data.model.artworkAt
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import okhttp3.Request

/** Durable artwork shared by every display size. Bounded independently of Coil's temporary cache. */
object LibraryArtwork {
    @Volatile private var dir: File? = null
    @Volatile private var indexed = false
    private val index = ConcurrentHashMap<String, Long>()
    private val totalBytes = AtomicLong(0L)
    private val pending = ConcurrentHashMap.newKeySet<String>()
    private val queue = Channel<String>(Channel.UNLIMITED)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var worker: Job? = null
    private val HEX = "0123456789abcdef".toCharArray()
    private const val MAX_BYTES = 200L * 1024 * 1024
    private const val MAX_IMAGE_BYTES = 8L * 1024 * 1024

    fun init(context: Context) {
        val targetDir = File(context.filesDir, "library-artwork")
        dir = targetDir
        indexed = false
        index.clear()
        totalBytes.set(0L)
        worker?.cancel()
        worker = scope.launch {
            targetDir.mkdirs()
            buildIndex(targetDir)
            for (url in queue) {
                try { runCatching { fetch(url) } } finally { pending.remove(url) }
            }
        }
    }

    internal fun initForTest(directory: File) {
        worker?.cancel()
        dir = directory
        directory.mkdirs()
        index.clear()
        totalBytes.set(0L)
        buildIndex(directory)
    }

    private fun buildIndex(targetDir: File) {
        var bytes = 0L
        targetDir.listFiles()?.forEach { file ->
            if (!file.name.endsWith(".tmp") && file.isFile) {
                val len = file.length()
                if (len > 0L) {
                    index[file.name] = len
                    bytes += len
                }
            }
        }
        totalBytes.set(bytes)
        indexed = true
    }

    fun keep(urls: List<String?>) {
        scope.launch {
            urls.filterNotNull().mapNotNull { it.artworkAt(PLAYER_ART_PX) }.distinct()
                .filter { it.startsWith("https://") && local(it) == null }
                .forEach { if (pending.add(it)) queue.trySend(it) }
        }
    }

    /** Fast, pure-memory lookup safe to call from Coil's Mapper on the Main thread. */
    fun local(url: String): String? {
        val d = dir ?: return null
        if (!indexed || index.isEmpty()) return null
        val key = keyFor(url) ?: return null
        if (!index.containsKey(key)) return null
        return File(d, key).toURI().toString()
    }

    internal fun keyFor(url: String): String? {
        val normalized = url.artworkAt(PLAYER_ART_PX) ?: return null
        return sha256Hex(normalized)
    }

    private fun sha256Hex(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray())
        val out = CharArray(digest.size * 2)
        for (i in digest.indices) {
            val v = digest[i].toInt() and 0xFF
            out[i * 2] = HEX[v ushr 4]
            out[i * 2 + 1] = HEX[v and 0x0F]
        }
        return String(out)
    }

    private fun fetch(url: String) {
        val d = dir ?: return
        val key = keyFor(url) ?: return
        val target = File(d, key)
        if (index.containsKey(key)) return
        if (target.isFile && target.length() > 0L) {
            val len = target.length()
            if (index.putIfAbsent(key, len) == null) totalBytes.addAndGet(len)
            return
        }
        val tmp = File(target.path + ".tmp")
        try {
            Http.client.newCall(Request.Builder().url(url).build()).execute().use { response ->
                if (!response.isSuccessful) return
                val body = response.body ?: return
                body.byteStream().use { input ->
                    tmp.outputStream().use { output ->
                        val buffer = ByteArray(16 * 1024)
                        var bytes = 0L
                        while (true) {
                            val n = input.read(buffer)
                            if (n < 0) break
                            bytes += n
                            if (bytes > MAX_IMAGE_BYTES) throw IOException("Artwork is too large")
                            output.write(buffer, 0, n)
                        }
                    }
                }
            }
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(tmp.path, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return
            if (!tmp.renameTo(target)) return
            val size = target.length()
            if (size > 0L) {
                val prev = index.put(key, size) ?: 0L
                val total = totalBytes.addAndGet(size - prev)
                if (total > MAX_BYTES) evict(d)
            }
        } finally { tmp.delete() }
    }

    private fun evict(d: File) {
        val files = d.listFiles()?.filter { !it.name.endsWith(".tmp") && it.isFile }.orEmpty().sortedBy { it.lastModified() }
        var bytes = files.sumOf { it.length() }
        for (file in files) {
            if (bytes <= MAX_BYTES) break
            val size = file.length()
            if (file.delete()) {
                bytes -= size
                index.remove(file.name)
            }
        }
        totalBytes.set(bytes.coerceAtLeast(0L))
    }
}
