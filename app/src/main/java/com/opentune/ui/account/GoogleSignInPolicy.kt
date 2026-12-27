package com.opentune.ui.account

import java.net.URI

internal enum class GoogleSignInAction {
    WAIT,
    OPEN_HANDOVER,
    OPEN_MUSIC,
    COMPLETE,
}

/**
 * Decides the next step for the embedded YouTube Music Google sign-in WebView.
 *
 * When a user confirms sign-in on another device (Google Prompt / 2-step check),
 * Google often drops the original `continue` parameter and lands on
 * `myaccount.google.com` instead of returning to YouTube Music. Once cookies have
 * been cleared for this sign-in attempt:
 * - Complete as soon as we are on `music.youtube.com` with a valid YouTube Music session.
 * - Open `music.youtube.com/` if a valid YouTube Music session already exists on another
 *   YouTube page (outside `/signin`) or on a Google post-auth page.
 * - Silently hand back to YouTube Music (`ServiceLogin?passive=true`) once if Google
 *   landed on `myaccount.google.com` without YouTube Music cookies yet.
 */
internal fun decideGoogleSignInAction(
    url: String?,
    hasMusicSession: Boolean,
    cookiesCleared: Boolean,
    sentToMusic: Boolean,
    sentToHandover: Boolean,
): GoogleSignInAction {
    if (!cookiesCleared) return GoogleSignInAction.WAIT
    val uri = runCatching { URI(url ?: return GoogleSignInAction.WAIT) }.getOrNull() ?: return GoogleSignInAction.WAIT
    if (uri.scheme?.lowercase() != "https") return GoogleSignInAction.WAIT
    if (uri.port != -1 && uri.port != 443) return GoogleSignInAction.WAIT
    val host = uri.host?.lowercase() ?: return GoogleSignInAction.WAIT
    val path = uri.path.orEmpty()

    val isYouTube = host == "youtube.com" || host.endsWith(".youtube.com")
    val isMusic = host == "music.youtube.com"
    val isGoogleAccount = host == "myaccount.google.com"
    val isGooglePostAuth = isGoogleAccount || host == "gds.google.com"

    // Wait on YouTube's handover page while it writes the new session cookies.
    if (isYouTube && path.startsWith("/signin")) {
        return GoogleSignInAction.WAIT
    }

    if (isMusic && hasMusicSession) {
        return GoogleSignInAction.COMPLETE
    }

    if (hasMusicSession && (isYouTube || isGooglePostAuth)) {
        return if (!sentToMusic) GoogleSignInAction.OPEN_MUSIC else GoogleSignInAction.WAIT
    }

    if (isGoogleAccount && !sentToHandover) {
        return GoogleSignInAction.OPEN_HANDOVER
    }

    return GoogleSignInAction.WAIT
}
