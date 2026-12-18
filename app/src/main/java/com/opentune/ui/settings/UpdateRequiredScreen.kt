package com.opentune.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import com.opentune.ui.theme.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.opentune.BuildConfig
import com.opentune.data.UpdateCheck
import com.opentune.data.UpdateLock
import com.opentune.data.Updater
import com.opentune.ui.components.ReleaseHero
import com.opentune.ui.components.ReleaseNotes

/**
 * In place of the whole app while it is more than [UpdateLock.MAX_BEHIND]
 * releases behind: the newest release and a button that installs it. Once
 * the update is installed the app restarts as the new version, unlocked.
 */
@Composable
fun UpdateRequiredScreen(found: UpdateCheck.Release, behind: Int) {
    val install = rememberUpdateInstall(found)
    val release = install.release
    val progress = install.progress
    val installState by Updater.installState.collectAsState()
    val busy = progress != null || installState.isActive

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(Modifier.widthIn(max = 520.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text("Update Blynx Music to keep listening", style = MaterialTheme.typography.headlineSmall)
                Text(
                    com.opentune.i18n.Tr.f("You have {0}, which is {1} versions behind. Versions this old stop working as YouTube Music and ", BuildConfig.VERSION_NAME, behind) +
                        "the add-ons change, so Blynx Music needs the update before it opens. Your library, downloads and settings stay as they are.",
                    style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                ReleaseHero(release.version, com.opentune.i18n.Tr.f("Required update · you have {0}", BuildConfig.VERSION_NAME))
                if (installState.isActive || installState is Updater.InstallState.Installed) {
                    LiveUpdateProgressCard(installState)
                }
                Button(
                    enabled = !busy,
                    onClick = { if (release.apk == null) install.openReleasePage() else install.start() },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                ) {
                    Text(
                        when {
                            installState is Updater.InstallState.Downloading ->
                                com.opentune.i18n.Tr.f("Downloading… {0}%", ((installState as Updater.InstallState.Downloading).progress * 100).toInt())
                            installState is Updater.InstallState.Verifying -> com.opentune.i18n.Tr.t("Verifying update…")
                            installState is Updater.InstallState.Staging ->
                                com.opentune.i18n.Tr.f("Preparing install… {0}%", ((installState as Updater.InstallState.Staging).progress * 100).toInt())
                            installState is Updater.InstallState.Installing -> com.opentune.i18n.Tr.t("Installing update…")
                            installState is Updater.InstallState.WaitingForUser -> com.opentune.i18n.Tr.t("Waiting for confirmation…")
                            installState is Updater.InstallState.Installed -> com.opentune.i18n.Tr.t("Update installed")
                            progress != null -> com.opentune.i18n.Tr.t("Downloading…")
                            release.apk == null -> com.opentune.i18n.Tr.t("Open release page")
                            else -> com.opentune.i18n.Tr.f("Update to {0}", release.version)
                        }
                    )
                }
                if (progress != null) {
                    TextButton(onClick = install::cancel, modifier = Modifier.fillMaxWidth()) { Text("Cancel download") }
                }
                install.error?.let {
                    Text(
                        it, color = MaterialTheme.colorScheme.onErrorContainer, style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(MaterialTheme.colorScheme.errorContainer).padding(16.dp),
                    )
                }
                if (!busy && release.apk != null) {
                    // For a phone that can't install it here (an app store's build, a blocked installer).
                    TextButton(onClick = install::openReleasePage, modifier = Modifier.fillMaxWidth()) { Text("Download from the release page") }
                }
                if (release.notes.isNotBlank()) ReleaseNotes(release.notes)
            }
        }
    }
}
