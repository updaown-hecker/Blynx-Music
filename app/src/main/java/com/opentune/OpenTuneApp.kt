package com.opentune

import android.app.Application
import androidx.core.content.edit
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.memory.MemoryCache
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.crossfade
import com.opentune.data.Http
import com.opentune.data.MusicRepository
import com.opentune.data.settings.AppSettings
import com.opentune.data.subsonic.Subsonic
import com.opentune.ui.settings.AndroidCloudBackupWorker
import kotlinx.coroutines.launch
import okio.Path.Companion.toOkioPath

class OpenTuneApp : Application(), SingletonImageLoader.Factory {
    /**
     * Artwork on the app's shared HTTP client (warm connections to Google's
     * image hosts), a fifth of memory for decoded images and 100 MB on disk,
     * with a short cross-fade as each one lands.
     */
    override fun newImageLoader(context: PlatformContext): ImageLoader =
        ImageLoader.Builder(context)
            .components {
                add(OkHttpNetworkFetcherFactory(callFactory = { Http.client }))
                add(coil3.svg.SvgDecoder.Factory())
                add(coil3.map.Mapper<String, String> { data, _ -> com.opentune.data.library.LibraryArtwork.local(data) })
                // A cover on your own server is stored without credentials; sign it here.
                add(coil3.map.Mapper<String, String> { data, _ -> if (Subsonic.isCoverRef(data)) Subsonic.resolveCover(data) else null })
            }
            .memoryCache { MemoryCache.Builder().maxSizePercent(context, 0.2).build() }
            .diskCache {
                DiskCache.Builder()
                    .directory(context.cacheDir.resolve("image_cache").toOkioPath())
                    .maxSizeBytes(100L * 1024 * 1024)
                    .build()
            }
            .crossfade(200)
            .build()

    override fun onCreate() {
        super.onCreate()
        // First, so a crash anywhere after this is kept for Export diagnostics.
        com.opentune.data.CrashLog.install(this)
        // How long the work below keeps the main thread busy. Shown in Export diagnostics,
        // so a slow start on a particular phone can be told apart from network work later on.
        val startupBegan = System.nanoTime()
        // The home-screen widget follows the shared player service.
        com.opentune.data.AppHooks.onPlayerChanged = { context, player -> com.opentune.widget.NowPlayingWidget.refresh(context, player) }
        com.opentune.data.AppHooks.onPlayerStopped = { context -> com.opentune.widget.NowPlayingWidget.stopped(context) }
        java.util.Locale.setDefault(com.opentune.ui.theme.AppLanguages.wrap(this).resources.configuration.locales[0])
        // The words on every screen, in the chosen language (the phone's own when none is chosen).
        com.opentune.i18n.Tr.use(this, com.opentune.ui.theme.AppLanguages.selected(this).tag)
        com.opentune.data.Core.init(this)
        val coreMs = (System.nanoTime() - startupBegan) / 1_000_000
        val migrations = getSharedPreferences("blynx-migrations", MODE_PRIVATE)
        if (!migrations.getBoolean("keep-playing-after-recents", false)) {
            if (AppSettings.playback.value.stopOnTaskRemoved) {
                AppSettings.updatePlayback { it.copy(stopOnTaskRemoved = false) }
            }
            migrations.edit { putBoolean("keep-playing-after-recents", true) }
        }
        AndroidCloudBackupWorker.observeApp(this)
        // Spotify's personal song radio, when Spotify is connected; the cookie stays with the WebView.
        com.opentune.data.spotify.SpotifyWebPlayer.account = {
            if (com.opentune.ui.spotify.SpotifyConnection.connected.value) com.opentune.ui.spotify.SpotifyConnection.cookie() else null
        }
        MusicRepository.configureHomeStorage(this)
        // After history, library, downloads and account: they tell an existing user from a new one.
        if (AppSettings.ui.value.welcome == com.opentune.data.settings.WelcomeState.UNDECIDED) {
            kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.IO).launch {
                com.opentune.data.history.History.awaitReady()
                com.opentune.data.library.LibraryStore.awaitReady()
                com.opentune.data.releases.NewReleases.awaitReady()
                com.opentune.data.Welcome.settle(this@OpenTuneApp)
            }
        }
        // Only worth a line when it's slow enough to be felt: a normal start is well under this.
        val startupMs = (System.nanoTime() - startupBegan) / 1_000_000
        if (startupMs >= 150) {
            com.opentune.data.AppLog.add('I', "Startup", "onCreate ${startupMs}ms (Core.init ${coreMs}ms) on this launch")
        }
        watchMainThread()
    }

    /**
     * For the first two minutes after a cold start, notices when the main
     * thread stops answering. A report of "the app was stuck for a minute"
     * then says whether the UI thread really was blocked and when, rather
     * than leaving it to be guessed from slow network work or from the app
     * not being on screen yet. A pause of half a second is logged; a normal
     * frame is a few milliseconds, so these are rare.
     */
    private fun watchMainThread() {
        // Not under Robolectric: its paused looper would treat the ticks as pending work.
        if (android.os.Build.FINGERPRINT.equals("robolectric", ignoreCase = true)) return
        val began = android.os.SystemClock.uptimeMillis()
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Main.immediate).launch {
            var expected = android.os.SystemClock.uptimeMillis() + TICK_MS
            while (android.os.SystemClock.uptimeMillis() - began < WATCH_MS) {
                kotlinx.coroutines.delay(TICK_MS)
                val now = android.os.SystemClock.uptimeMillis()
                val late = now - expected
                if (late >= 500) {
                    com.opentune.data.AppLog.add(
                        'W', "Startup",
                        "main thread paused ${late}ms, ${(now - began) / 1000.0}s after process start",
                    )
                }
                expected = now + TICK_MS
            }
        }
    }

    private companion object {
        const val TICK_MS = 250L
        const val WATCH_MS = 120_000L
    }

    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        // The phone's language changed: follow it, when the app is set to.
        com.opentune.i18n.Tr.use(this, com.opentune.ui.theme.AppLanguages.selected(this).tag)
    }
}
