package com.opentune.ui.account

import org.junit.Assert.assertEquals
import org.junit.Test

class GoogleSignInPolicyTest {
    @Test fun waitsUntilCookiesAreCleared() {
        assertEquals(
            GoogleSignInAction.WAIT,
            decideGoogleSignInAction(
                url = "https://music.youtube.com/",
                hasMusicSession = true,
                cookiesCleared = false,
                sentToMusic = false,
                sentToHandover = false,
            ),
        )
    }

    @Test fun completesOnMusicYouTubeWithSession() {
        assertEquals(
            GoogleSignInAction.COMPLETE,
            decideGoogleSignInAction(
                url = "https://music.youtube.com/",
                hasMusicSession = true,
                cookiesCleared = true,
                sentToMusic = false,
                sentToHandover = false,
            ),
        )
    }

    @Test fun opensMusicFromMobileYouTubeWithSessionOnce() {
        assertEquals(
            GoogleSignInAction.OPEN_MUSIC,
            decideGoogleSignInAction(
                url = "https://m.youtube.com/",
                hasMusicSession = true,
                cookiesCleared = true,
                sentToMusic = false,
                sentToHandover = false,
            ),
        )
        assertEquals(
            GoogleSignInAction.WAIT,
            decideGoogleSignInAction(
                url = "https://m.youtube.com/",
                hasMusicSession = true,
                cookiesCleared = true,
                sentToMusic = true,
                sentToHandover = false,
            ),
        )
    }

    @Test fun waitsOnYouTubeSigninHandoverPath() {
        assertEquals(
            GoogleSignInAction.WAIT,
            decideGoogleSignInAction(
                url = "https://www.youtube.com/signin?action_handle_signin=true",
                hasMusicSession = true,
                cookiesCleared = true,
                sentToMusic = false,
                sentToHandover = false,
            ),
        )
    }

    @Test fun opensMusicFromGoogleAccountSettingsWhenSessionAlreadyExists() {
        assertEquals(
            GoogleSignInAction.OPEN_MUSIC,
            decideGoogleSignInAction(
                url = "https://myaccount.google.com/?pli=1",
                hasMusicSession = true,
                cookiesCleared = true,
                sentToMusic = false,
                sentToHandover = false,
            ),
        )
        assertEquals(
            GoogleSignInAction.OPEN_MUSIC,
            decideGoogleSignInAction(
                url = "https://gds.google.com/web/landing",
                hasMusicSession = true,
                cookiesCleared = true,
                sentToMusic = false,
                sentToHandover = false,
            ),
        )
    }

    @Test fun handsBackToYouTubeMusicFromGoogleAccountSettingsOnce() {
        assertEquals(
            GoogleSignInAction.OPEN_HANDOVER,
            decideGoogleSignInAction(
                url = "https://myaccount.google.com/",
                hasMusicSession = false,
                cookiesCleared = true,
                sentToMusic = false,
                sentToHandover = false,
            ),
        )
        assertEquals(
            GoogleSignInAction.WAIT,
            decideGoogleSignInAction(
                url = "https://myaccount.google.com/",
                hasMusicSession = false,
                cookiesCleared = true,
                sentToMusic = false,
                sentToHandover = true,
            ),
        )
    }

    @Test fun ignoresNonHttpsAndUnrelatedHosts() {
        assertEquals(
            GoogleSignInAction.WAIT,
            decideGoogleSignInAction(
                url = "http://music.youtube.com/",
                hasMusicSession = true,
                cookiesCleared = true,
                sentToMusic = false,
                sentToHandover = false,
            ),
        )
        assertEquals(
            GoogleSignInAction.WAIT,
            decideGoogleSignInAction(
                url = "https://accounts.google.com/v3/signin/challenge/dp",
                hasMusicSession = false,
                cookiesCleared = true,
                sentToMusic = false,
                sentToHandover = false,
            ),
        )
    }

    @Test fun mapsUrlsAndActionsToNativeStatusStages() {
        assertEquals(
            GoogleSignInStage.VERIFY_DEVICE,
            googleSignInStage("https://accounts.google.com/v3/signin/challenge/dp", GoogleSignInAction.WAIT),
        )
        assertEquals(
            GoogleSignInStage.HANDING_OFF,
            googleSignInStage("https://myaccount.google.com/", GoogleSignInAction.OPEN_HANDOVER),
        )
        assertEquals(
            GoogleSignInStage.HANDING_OFF,
            googleSignInStage("https://www.youtube.com/signin?action_handle_signin=true", GoogleSignInAction.WAIT),
        )
        assertEquals(
            GoogleSignInStage.COMPLETING,
            googleSignInStage("https://music.youtube.com/", GoogleSignInAction.COMPLETE),
        )
        assertEquals(
            GoogleSignInStage.NONE,
            googleSignInStage("https://accounts.google.com/ServiceLogin", GoogleSignInAction.WAIT),
        )
    }
}
