package com.opentune.ui.account

import android.accounts.AccountManager
import android.annotation.SuppressLint
import android.app.Activity
import android.content.ActivityNotFoundException
import android.net.Uri
import android.graphics.Bitmap
import android.os.Build
import android.webkit.CookieManager
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextButton
import com.opentune.ui.theme.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.opentune.R
import com.opentune.data.account.AccountStore
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayCircle

private const val MUSIC = "https://music.youtube.com"
private const val DESTROY_AFTER_MS = 1_500L
private const val POLL_MS = 1_500L
private const val MUSIC_SIGN_IN_RETURN =
    "https%3A%2F%2Fwww.youtube.com%2Fsignin%3Faction_handle_signin%3Dtrue%26next%3Dhttps%253A%252F%252Fmusic.youtube.com%252F"
private const val MANUAL_SIGN_IN_URL =
    "https://accounts.google.com/ServiceLogin?ltmpl=music&service=youtube&continue=$MUSIC_SIGN_IN_RETURN"
private const val PASSIVE_HANDOVER_URL =
    "https://accounts.google.com/ServiceLogin?ltmpl=music&service=youtube&passive=true&continue=$MUSIC_SIGN_IN_RETURN"
private const val GOOGLE_ACCOUNT_TYPE = "com.google"

@Composable
fun LoginScreen(onDone: () -> Unit) {
    var browserOpen by rememberSaveable { mutableStateOf(false) }
    var accountHint by rememberSaveable { mutableStateOf<String?>(null) }
    var pickerUnavailable by rememberSaveable { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val data = result.data
            val email = data?.getStringExtra(AccountManager.KEY_ACCOUNT_NAME)
            if (!email.isNullOrBlank() && data?.getStringExtra(AccountManager.KEY_ACCOUNT_TYPE) == GOOGLE_ACCOUNT_TYPE) {
                val saved = AccountStore.accounts.value.firstOrNull { it.email.equals(email, ignoreCase = true) }
                if (saved != null) {
                    AccountStore.switchTo(saved.id)
                    onDone()
                } else {
                    accountHint = email
                    browserOpen = true
                }
            } else {
                pickerUnavailable = true
            }
        }
    }
    if (!browserOpen) {
        BackHandler(onBack = onDone)
        SignInPage(
            service = "YouTube Music",
            brand = YouTubeMusicRed,
            icon = Icons.Rounded.PlayCircle,
            gives = "Your playlists, liked songs, history and recommendations",
            loading = false,
            onBack = onDone,
        ) { modifier ->
            Box(modifier, contentAlignment = Alignment.Center) {
                Column(
                    Modifier.widthIn(max = 440.dp).fillMaxWidth()
                        .verticalScroll(rememberScrollState()).padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text("Connect YouTube Music", style = MaterialTheme.typography.headlineSmall)
                    Text(
                        "Choose a Google account from this device. Google may ask you to verify it when connecting for the first time.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    val googleButton = if (MaterialTheme.colorScheme.background.luminance() < 0.5f) {
                        R.drawable.google_sign_in_dark
                    } else R.drawable.google_sign_in_light
                    // Google's unmodified 3x artwork with a 48 dp touch target.
                    Box(
                        Modifier.align(Alignment.CenterHorizontally).size(180.dp, 48.dp)
                            .clickable(role = Role.Button) {
                                pickerUnavailable = false
                                try {
                                    picker.launch(AccountManager.newChooseAccountIntent(
                                        null, null, arrayOf(GOOGLE_ACCOUNT_TYPE), null, null, null, null,
                                    ))
                                } catch (_: ActivityNotFoundException) {
                                    pickerUnavailable = true
                                }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Image(
                            painterResource(googleButton), contentDescription = "Sign in with Google",
                            modifier = Modifier.size(180.dp, 40.dp),
                        )
                    }
                    if (pickerUnavailable) {
                        Text("The Google account picker is unavailable. Use email and password below.")
                    }
                    TextButton(
                        onClick = { accountHint = null; browserOpen = true },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Sign in with email and password") }
                }
            }
        }
    } else {
        key(accountHint) {
            GoogleMusicSignInBrowser(
                accountHint = accountHint,
                onSignedIn = onDone,
                onBack = { browserOpen = false; accountHint = null },
                onManualSignIn = { accountHint = null },
            )
        }
    }
}

/** The provider's sign-in flow returns a YouTube Music session to [AccountStore]. */
@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun GoogleMusicSignInBrowser(
    accountHint: String?,
    onSignedIn: () -> Unit,
    onBack: () -> Unit,
    onManualSignIn: () -> Unit,
) {
    var loading by remember { mutableStateOf(true) }
    var finished by remember { mutableStateOf(false) }
    var stage by remember { mutableStateOf(GoogleSignInStage.NONE) }
    val darkTheme = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val webBackground = MaterialTheme.colorScheme.surfaceContainer.toArgb()
    val statusText = when (stage) {
        GoogleSignInStage.NONE -> null
        GoogleSignInStage.VERIFY_DEVICE -> "Confirm on your other device if prompted"
        GoogleSignInStage.HANDING_OFF -> "Returning to YouTube Music…"
        GoogleSignInStage.COMPLETING -> "Finishing sign-in…"
    }
    // Set once the screen has gone: a page that finishes loading after that is ignored.
    val gone = remember { java.util.concurrent.atomic.AtomicBoolean(false) }
    // Some devices (most TVs, and phones with Android System WebView turned off or mid-update)
    // can't make a WebView: creating one throws. That's said here instead of closing the app.
    var unavailable by remember { mutableStateOf(false) }
    DisposableEffect(Unit) { onDispose { gone.set(true) } }
    val main = remember { android.os.Handler(android.os.Looper.getMainLooper()) }
    // The page is left once, however many ways ask at the same moment (the back key, the
    // back arrow, a sign-in finishing): a second leave popped the page under this one too.
    val left = remember { java.util.concurrent.atomic.AtomicBoolean(false) }
    fun leave(action: () -> Unit) {
        if (!gone.get() && left.compareAndSet(false, true)) action()
    }
    val web = remember { java.util.concurrent.atomic.AtomicReference<WebView?>(null) }
    // Back steps back through Google's pages first, and leaves only from the first one.
    BackHandler {
        val page = web.get()
        if (page != null && !left.get() && page.canGoBack()) page.goBack() else leave(onBack)
    }

    SignInPage(
        service = "YouTube Music",
        brand = YouTubeMusicRed,
        icon = Icons.Rounded.PlayCircle,
        gives = "Your playlists, liked songs, history and recommendations",
        loading = loading,
        onBack = { leave(onBack) },
        alternateSignIn = if (accountHint != null) {
            { leave(onManualSignIn) }
        } else null,
        unavailable = if (unavailable) {
            "Sign-in needs Android System WebView, which isn't working on this device. Update or turn it on in the " +
                "Play Store, or sign in on your phone and use Link a device to sign this one in."
        } else null,
        status = statusText,
    ) { webModifier ->
        AndroidView(
            modifier = webModifier,
            factory = { context ->
                val view = runCatching {
                    CookieManager.getInstance().setAcceptCookie(true)
                    WebView(context)
                }.onFailure {
                    android.util.Log.w("LoginScreen", "No WebView for sign-in", it)
                    unavailable = true
                    loading = false
                }.getOrNull() ?: return@AndroidView android.view.View(context)
                view.apply {
                    setBackgroundColor(webBackground)
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    if (Build.VERSION.SDK_INT >= 33) settings.isAlgorithmicDarkeningAllowed = darkTheme
                    CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                    // Some phones are sent back to YouTube's own site (m.youtube.com) or to Google
                    // Account settings (myaccount.google.com) after confirming sign-in on another
                    // device, leaving the browser sitting open. Poll steadily because confirming on
                    // another device often takes longer than a few seconds, and hand the session
                    // back to YouTube Music automatically.
                    var sentToMusic = false
                    var sentToHandover = false
                    val cookiesCleared = java.util.concurrent.atomic.AtomicBoolean(false)
                    fun check(view: WebView, url: String?) {
                        if (gone.get() || left.get() || finished) return
                        val cookie = CookieManager.getInstance().getCookie(MUSIC)
                        val hasSession = cookie != null && AccountStore.hasSession(cookie)
                        val action = decideGoogleSignInAction(
                            url = url,
                            hasMusicSession = hasSession,
                            cookiesCleared = cookiesCleared.get(),
                            sentToMusic = sentToMusic,
                            sentToHandover = sentToHandover,
                        )
                        stage = googleSignInStage(url, action)
                        when (action) {
                            GoogleSignInAction.WAIT -> Unit
                            GoogleSignInAction.OPEN_HANDOVER -> {
                                sentToHandover = true
                                view.loadUrl(PASSIVE_HANDOVER_URL)
                            }
                            GoogleSignInAction.OPEN_MUSIC -> {
                                sentToMusic = true
                                view.loadUrl("$MUSIC/")
                            }
                            GoogleSignInAction.COMPLETE -> {
                                finished = true
                                CookieManager.getInstance().flush()
                                // Closed once this callback has returned: leaving from inside it destroyed
                                // the WebView while it was still running the callback, and on some WebView
                                // versions that crashed the app outright, signed in or not.
                                val captured = cookie ?: return
                                main.post {
                                    leave {
                                        AccountStore.signIn(captured)
                                        onSignedIn()
                                    }
                                }
                            }
                        }
                    }
                    val poll = object : Runnable {
                        override fun run() {
                            if (gone.get() || left.get() || finished) return
                            check(this@apply, this@apply.url)
                            if (!gone.get() && !left.get() && !finished) main.postDelayed(this, POLL_MS)
                        }
                    }
                    webViewClient = object : WebViewClient() {
                        override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
                            if (!gone.get()) {
                                loading = true
                                stage = googleSignInStage(url, GoogleSignInAction.WAIT)
                            }
                        }

                        override fun onPageFinished(view: WebView, url: String?) {
                            if (gone.get()) return
                            loading = false
                            check(view, url)
                        }

                        // YouTube's pages change address without loading a new page.
                        override fun doUpdateVisitedHistory(view: WebView, url: String?, isReload: Boolean) {
                            if (!gone.get()) check(view, url)
                        }
                    }
                    web.set(this)
                    // A fresh session prevents a different cached Google account from taking over.
                    // The selected address is only a hint to Google's own page.
                    val signInUrl = accountHint?.let {
                        Uri.parse(MANUAL_SIGN_IN_URL).buildUpon().appendQueryParameter("Email", it).build().toString()
                    } ?: MANUAL_SIGN_IN_URL
                    com.opentune.ui.spotify.SpotifyConnection.keepingSpotify { done ->
                        CookieManager.getInstance().removeAllCookies { removed ->
                            done.onReceiveValue(removed)
                            main.post {
                                if (!gone.get() && !left.get()) {
                                    cookiesCleared.set(true)
                                    loadUrl(signInUrl)
                                    main.postDelayed(poll, POLL_MS)
                                }
                            }
                        }
                    }
                }
            },
            update = { view ->
                (view as? WebView)?.let {
                    it.setBackgroundColor(webBackground)
                    if (Build.VERSION.SDK_INT >= 33) it.settings.isAlgorithmicDarkeningAllowed = darkTheme
                }
            },
            // Taken down only once it's off the screen: destroying it while still attached,
            // as leaving the page did, crashed some WebView versions on the way back.
            onRelease = { view ->
                web.set(null)
                (view as? WebView)?.run {
                    stopLoading()
                    onPause()
                    webViewClient = WebViewClient()
                    (parent as? android.view.ViewGroup)?.removeView(this)
                    // Well after the page has gone: the frosted bars draw a copy of what's under
                    // them, and a frame still holding the page's last picture must never draw a
                    // WebView already destroyed. Never inside one of its own callbacks either.
                    main.postDelayed({ runCatching { destroy() } }, DESTROY_AFTER_MS)
                }
            },
        )
    }
}
