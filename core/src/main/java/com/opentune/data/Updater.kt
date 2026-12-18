package com.opentune.data

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.PackageInstaller
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.core.content.IntentCompat
import androidx.core.net.toUri
import com.opentune.core.BuildConfig
import com.opentune.data.DebugLog as Log
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.Request

/**
 * Downloads a release's APK and hands it to Android's package installer,
 * which shows its own confirmation. The file is checked against the
 * release's SHA256SUMS first. Android itself refuses an APK signed with a
 * different key than the installed app.
 */
object Updater {
    private const val TAG = "Updater"

    /** Live stage of an in-app update, observed by the update dialog to drive the installing animation. */
    sealed class InstallState {
        data object Idle : InstallState()
        data class Downloading(val progress: Float) : InstallState()
        data object Verifying : InstallState()
        data class Staging(val progress: Float) : InstallState()
        data class Installing(val progress: Float) : InstallState()
        data object WaitingForUser : InstallState()
        data object Installed : InstallState()
        data class Failed(val message: String) : InstallState()

        val isActive: Boolean
            get() = this is Downloading || this is Verifying || this is Staging || this is Installing || this is WaitingForUser
    }

    private val _installState = MutableStateFlow<InstallState>(InstallState.Idle)
    val installState: StateFlow<InstallState> = _installState.asStateFlow()

    @Volatile private var activeCallback: PackageInstaller.SessionCallback? = null
    @Volatile private var activeInstaller: PackageInstaller? = null

    fun resetInstallState() {
        clearSessionCallback()
        _installState.value = InstallState.Idle
    }

    fun setInstallState(state: InstallState) {
        _installState.value = state
    }

    private fun clearSessionCallback() {
        val cb = activeCallback
        val inst = activeInstaller
        activeCallback = null
        activeInstaller = null
        if (cb != null && inst != null) {
            runCatching { inst.unregisterSessionCallback(cb) }
        }
    }

    /** Whether Android lets OpenTune install apps; if not, [allowInstallsIntent] opens the switch. */
    fun canInstall(context: Context) = context.packageManager.canRequestPackageInstalls()

    fun allowInstallsIntent(context: Context) =
        Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, "package:${context.packageName}".toUri())

    private fun dir(context: Context) = File(context.cacheDir, "updates")
    private val VERSION_IN_NAME = Regex("""^(?:Blynx-Music|OpenTune)-v([0-9][0-9.]*)-[A-Za-z0-9_\-]+\.apk$""")

    /** The version an update APK's file name carries, like 0.5.0 in OpenTune-v0.5.0-arm64-v8a.apk. */
    internal fun versionOf(fileName: String): String? = VERSION_IN_NAME.find(fileName)?.groupValues?.get(1)

    /** Update APKs kept from earlier downloads, in bytes. */
    fun cachedBytes(context: Context): Long =
        dir(context).listFiles().orEmpty().sumOf { it.length() }

    /** Deletes every downloaded update APK. */
    fun deleteCached(context: Context): Boolean = dir(context).deleteRecursively()

    /**
     * Deletes downloads this version no longer needs: the APK of the
     * version now installed (or an older one), and unfinished downloads.
     */
    fun clearInstalled(context: Context) {
        dir(context).listFiles().orEmpty().forEach { f ->
            val version = versionOf(f.name)
            if (version == null || !UpdateCheck.isNewer(version, BuildConfig.VERSION_NAME)) f.delete()
        }
    }

    /**
     * Downloads [release]'s APK into the cache, reporting 0..1 to
     * [onProgress]; checks it and returns the file. An APK already
     * downloaded for this release is used again without fetching it.
     */
    suspend fun download(context: Context, release: UpdateCheck.Release, onProgress: (Float) -> Unit): File = withContext(Dispatchers.IO) {
        val apk = release.apk ?: throw IOException("This release has no APK for this phone")
        val dir = dir(context).apply { mkdirs() }
        // Only this release's APK is worth keeping.
        dir.listFiles().orEmpty().filter { it.name != apk.name }.forEach { it.delete() }
        val target = File(dir, apk.name)
        if (target.isFile && target.length() > 0 && (apk.bytes <= 0 || target.length() == apk.bytes)) {
            _installState.value = InstallState.Verifying
            val listed = release.sums?.let { requireListedSum(it, apk.name) }
            if (listed == null || listed.equals(sha256(target), ignoreCase = true)) {
                onProgress(1f)
                return@withContext target
            }
            target.delete()
        }
        _installState.value = InstallState.Downloading(0f)
        val part = File(dir, apk.name + ".part")
        val digest = MessageDigest.getInstance("SHA-256")
        Http.client.newCall(Request.Builder().url(apk.url).build()).execute().use { r ->
            if (!r.isSuccessful) throw IOException("music.blynx.vip answered ${r.code}")
            val body = r.body ?: throw IOException("Empty download")
            val total = body.contentLength().takeIf { it > 0 } ?: apk.bytes
            body.byteStream().use { input ->
                part.outputStream().use { out ->
                    val buffer = ByteArray(64 * 1024)
                    var done = 0L
                    while (true) {
                        ensureActive()
                        val n = input.read(buffer)
                        if (n < 0) break
                        out.write(buffer, 0, n)
                        digest.update(buffer, 0, n)
                        done += n
                        if (total > 0) {
                            val p = (done.toFloat() / total).coerceIn(0f, 1f)
                            _installState.value = InstallState.Downloading(p)
                            onProgress(p)
                        }
                    }
                }
            }
        }
        // Cut short, with no checksum to catch it, it went to the installer and failed there.
        if (apk.bytes > 0 && part.length() != apk.bytes) {
            part.delete()
            throw IOException("The download stopped before the end; try again")
        }
        _installState.value = InstallState.Verifying
        val actual = digest.digest().hex()
        release.sums?.let { sums ->
            val listed = requireListedSum(sums, apk.name)
            if (!listed.equals(actual, ignoreCase = true)) {
                part.delete()
                throw IOException("The download is damaged (checksum mismatch)")
            }
        }
        if (!part.renameTo(target)) throw IOException("Couldn't save the download")
        target
    }

    private fun requireListedSum(sums: UpdateCheck.Asset, fileName: String): String =
        Http.client.newCall(Request.Builder().url(sums.url).build()).execute().use { r ->
            if (!r.isSuccessful) throw IOException("Couldn't fetch the checksums (${r.code})")
            expectedSum(r.body?.string().orEmpty(), fileName)?.takeIf { it.matches(Regex("[0-9a-fA-F]{64}")) }
                ?: throw IOException("No valid checksum for this APK")
        }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buffer)
                if (n < 0) break
                digest.update(buffer, 0, n)
            }
        }
        return digest.digest().hex()
    }

    private fun ByteArray.hex() = joinToString("") { "%02x".format(it) }

    /** The hash `sha256sum` lists for [fileName]. */
    internal fun expectedSum(sums: String, fileName: String): String? =
        sums.lineSequence().map { it.trim().split(Regex("\\s+"), limit = 2) }
            .firstOrNull { it.size == 2 && it[1].removePrefix("*") == fileName }
            ?.get(0)

    /** Starts installing [apk]; Android asks the user to confirm. */
    fun install(context: Context, apk: File) {
        val packages = context.packageManager
        @Suppress("DEPRECATION")
        val flags = if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES
        @Suppress("DEPRECATION")
        val current = packages.getPackageInfo(context.packageName, flags)
        @Suppress("DEPRECATION")
        val candidate = packages.getPackageArchiveInfo(apk.absolutePath, flags)
            ?: throw IOException("Android could not read the downloaded APK")
        val installedVersion = androidx.core.content.pm.PackageInfoCompat.getLongVersionCode(current)
        if (candidate.packageName != context.packageName ||
            androidx.core.content.pm.PackageInfoCompat.getLongVersionCode(candidate) <= installedVersion
        ) throw IOException("This file is not a newer version of Blynx Music")
        @Suppress("DEPRECATION")
        fun signers(info: android.content.pm.PackageInfo) =
            (if (Build.VERSION.SDK_INT >= 28) info.signingInfo?.apkContentsSigners else info.signatures).orEmpty().toSet()
        val installedSigners = signers(current)
        if (installedSigners.isEmpty() || signers(candidate) != installedSigners) {
            throw IOException("This build uses a different signing key. Export your data before replacing the installed app.")
        }
        val installer = packages.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(context.packageName)
            setSize(apk.length())
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
            }
        }
        val id = installer.createSession(params)
        clearSessionCallback()
        val callback = object : PackageInstaller.SessionCallback() {
            override fun onCreated(sessionId: Int) = Unit
            override fun onBadgingChanged(sessionId: Int) = Unit
            override fun onActiveChanged(sessionId: Int, active: Boolean) = Unit
            override fun onProgressChanged(sessionId: Int, progress: Float) {
                if (sessionId != id) return
                val current = _installState.value
                if (current is InstallState.Installing || current is InstallState.WaitingForUser) {
                    _installState.value = InstallState.Installing(progress.coerceIn(0f, 1f))
                }
            }
            override fun onFinished(sessionId: Int, success: Boolean) {
                if (sessionId != id) return
                clearSessionCallback()
                if (success) {
                    _installState.value = InstallState.Installed
                } else if (_installState.value !is InstallState.Failed) {
                    _installState.value = InstallState.Failed("Update did not finish")
                }
            }
        }
        activeCallback = callback
        activeInstaller = installer
        installer.registerSessionCallback(callback, Handler(Looper.getMainLooper()))
        try {
            _installState.value = InstallState.Staging(0f)
            val totalBytes = apk.length().coerceAtLeast(1L)
            installer.openSession(id).use { session ->
                session.openWrite("base.apk", 0, apk.length()).use { out ->
                    apk.inputStream().use { input ->
                        val buffer = ByteArray(64 * 1024)
                        var written = 0L
                        while (true) {
                            val n = input.read(buffer)
                            if (n < 0) break
                            out.write(buffer, 0, n)
                            written += n
                            val p = (written.toFloat() / totalBytes).coerceIn(0f, 1f)
                            _installState.value = InstallState.Staging(p)
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                                runCatching { session.setStagingProgress(p) }
                            }
                        }
                    }
                    session.fsync(out)
                }
                _installState.value = InstallState.Installing(0f)
                val status = PendingIntent.getBroadcast(
                    context,
                    id,
                    Intent(context, StatusReceiver::class.java),
                    PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                )
                session.commit(status.intentSender)
            }
        } catch (e: Exception) {
            clearSessionCallback()
            // A session left open holds its copy of the APK until Android clears it, days later.
            runCatching { installer.abandonSession(id) }
            _installState.value = InstallState.Failed(e.message ?: "Could not start installer")
            throw e
        }
    }

    /** The installer's answers: the confirmation to show, or why it failed. */
    class StatusReceiver : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
                PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                    _installState.value = InstallState.WaitingForUser
                    IntentCompat.getParcelableExtra(intent, Intent.EXTRA_INTENT, Intent::class.java)
                        ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        ?.let(context::startActivity)
                }
                PackageInstaller.STATUS_SUCCESS -> {
                    clearSessionCallback()
                    _installState.value = InstallState.Installed // the app restarts as the new version
                }
                else -> {
                    clearSessionCallback()
                    val message = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)
                    Log.w(TAG, "Install failed: $status $message")
                    val text = when (status) {
                        PackageInstaller.STATUS_FAILURE_CONFLICT, PackageInstaller.STATUS_FAILURE_INCOMPATIBLE ->
                            "This update is signed differently from the installed app. Install an update signed with the same key as Blynx Music."
                        PackageInstaller.STATUS_FAILURE_ABORTED -> "Update cancelled"
                        PackageInstaller.STATUS_FAILURE_STORAGE -> "Not enough space for the update"
                        else -> "Update failed${message?.let { ": $it" } ?: ""}"
                    }
                    _installState.value = InstallState.Failed(text)
                    Pills.error(text, context)
                }
            }
        }
    }
}
