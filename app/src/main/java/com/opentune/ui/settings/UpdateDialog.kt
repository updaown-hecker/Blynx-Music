package com.opentune.ui.settings

import android.content.Intent
import android.text.format.Formatter
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import com.opentune.BuildConfig
import com.opentune.data.UpdateCheck
import com.opentune.data.Updater
import com.opentune.ui.components.FloatingCard
import com.opentune.ui.components.ReleaseHero
import com.opentune.ui.components.ReleaseNotes
import com.opentune.ui.theme.Icon
import com.opentune.ui.theme.Text
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Downloading a release's APK and handing it to Android's installer, with the
 * progress and the error to show: the update dialog's and the update lock's.
 */
internal class UpdateInstall(private val context: android.content.Context, private val scope: kotlinx.coroutines.CoroutineScope, found: UpdateCheck.Release) {
    /** Swapped for a newer release if one came out since it was found. */
    var release by mutableStateOf(found)
    var progress by mutableStateOf<Float?>(null)
    var error by mutableStateOf<String?>(null)
    var kept by mutableStateOf(Updater.cachedBytes(context))
    private var job: Job? = null

    fun start(onHandedOver: () -> Unit = {}) {
        if (!Updater.canInstall(context)) {
            runCatching { context.startActivity(Updater.allowInstallsIntent(context)) }
            error = "Allow Blynx Music to install apps, then tap Update again."
            return
        }
        error = null
        progress = 0f
        Updater.resetInstallState()
        job = scope.launch {
            try {
                release = UpdateCheck.newest(context, release)
                val file = Updater.download(context, release) { p -> progress = p }
                // Off the main thread: it copies the whole APK into the installer, which froze the screen.
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { Updater.install(context, file) }
                onHandedOver()
            } catch (e: CancellationException) {
                Updater.resetInstallState()
                throw e
            } catch (e: Exception) {
                val message = e.message ?: "Download failed"
                error = message
                Updater.setInstallState(Updater.InstallState.Failed(message))
            } finally {
                progress = null
                kept = Updater.cachedBytes(context)
            }
        }
    }

    fun cancel() { job?.cancel() }

    fun openReleasePage() {
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, release.page.toUri())) }
    }
}

@Composable
internal fun rememberUpdateInstall(found: UpdateCheck.Release): UpdateInstall {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    return remember(found) { UpdateInstall(context, scope, found) }
}

/**
 * Live, animated installer progress: download -> verification -> staging -> Android installer -> restart.
 * Shown inside both the update dialog and the required-update screen so the user sees real progress
 * instead of an ambiguous spinner.
 */
@Composable
internal fun LiveUpdateProgressCard(
    state: Updater.InstallState,
    modifier: Modifier = Modifier,
) {
    val infinite = rememberInfiniteTransition(label = "updateProgress")
    val spin by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(animation = tween(1_150, easing = LinearEasing)),
        label = "spin",
    )
    val pulse by infinite.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.06f,
        animationSpec = infiniteRepeatable(animation = tween(720, easing = FastOutSlowInEasing), repeatMode = RepeatMode.Reverse),
        label = "pulse",
    )
    val shimmer by infinite.animateFloat(
        initialValue = -0.35f,
        targetValue = 1.35f,
        animationSpec = infiniteRepeatable(animation = tween(1_350, easing = LinearEasing)),
        label = "shimmer",
    )

    val fraction: Float? = when (state) {
        is Updater.InstallState.Downloading -> state.progress
        is Updater.InstallState.Verifying -> null
        is Updater.InstallState.Staging -> state.progress
        is Updater.InstallState.Installing -> state.progress
        Updater.InstallState.WaitingForUser -> null
        Updater.InstallState.Installed -> 1f
        else -> null
    }
    val animatedFraction by animateFloatAsState(
        targetValue = fraction ?: 0f,
        animationSpec = tween(280),
        label = "progress",
    )

    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.tertiary
    val container = MaterialTheme.colorScheme.surfaceContainerHighest
    val title: String
    val detail: String
    when (state) {
        is Updater.InstallState.Downloading -> {
            title = com.opentune.i18n.Tr.t("Downloading update")
            detail = com.opentune.i18n.Tr.f("Downloading APK · {0}%", (state.progress * 100).toInt())
        }
        is Updater.InstallState.Verifying -> {
            title = com.opentune.i18n.Tr.t("Verifying update")
            detail = com.opentune.i18n.Tr.t("Checking SHA-256 checksum and signature…")
        }
        is Updater.InstallState.Staging -> {
            title = com.opentune.i18n.Tr.t("Preparing installer")
            detail = com.opentune.i18n.Tr.f("Copying update into Android's installer · {0}%", (state.progress * 100).toInt())
        }
        is Updater.InstallState.Installing -> {
            title = com.opentune.i18n.Tr.t("Installing update")
            detail = com.opentune.i18n.Tr.f("Android is applying the update · {0}%", (state.progress * 100).toInt())
        }
        Updater.InstallState.WaitingForUser -> {
            title = com.opentune.i18n.Tr.t("Confirm installation")
            detail = com.opentune.i18n.Tr.t("Finish the Android prompt to apply the update. Blynx Music will reopen automatically.")
        }
        Updater.InstallState.Installed -> {
            title = com.opentune.i18n.Tr.t("Update installed")
            detail = com.opentune.i18n.Tr.t("Restarting with the new version…")
        }
        else -> {
            title = com.opentune.i18n.Tr.t("Update")
            detail = ""
        }
    }

    Column(
        modifier = modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))
            .background(container).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(
                modifier = Modifier.size(52.dp).graphicsLayer {
                    val scale = if (state is Updater.InstallState.Installed) 1f else pulse
                    scaleX = scale
                    scaleY = scale
                },
                contentAlignment = Alignment.Center,
            ) {
                Canvas(modifier = Modifier.size(52.dp)) {
                    val stroke = 4.dp.toPx()
                    val inset = stroke / 2f
                    val arcSize = Size(size.width - stroke, size.height - stroke)
                    drawArc(
                        color = primary.copy(alpha = 0.16f),
                        startAngle = 0f,
                        sweepAngle = 360f,
                        useCenter = false,
                        topLeft = Offset(inset, inset),
                        size = arcSize,
                        style = Stroke(width = stroke, cap = StrokeCap.Round),
                    )
                    if (state is Updater.InstallState.Installed) {
                        drawArc(
                            color = primary,
                            startAngle = -90f,
                            sweepAngle = 360f,
                            useCenter = false,
                            topLeft = Offset(inset, inset),
                            size = arcSize,
                            style = Stroke(width = stroke, cap = StrokeCap.Round),
                        )
                    } else if (state.isActive) {
                        val sweep = when (state) {
                            is Updater.InstallState.Staging, is Updater.InstallState.Installing -> 115f
                            else -> 95f
                        }
                        drawArc(
                            brush = Brush.sweepGradient(listOf(primary, secondary, primary)),
                            startAngle = spin - 90f,
                            sweepAngle = sweep,
                            useCenter = false,
                            topLeft = Offset(inset, inset),
                            size = arcSize,
                            style = Stroke(width = stroke, cap = StrokeCap.Round),
                        )
                    }
                }
                if (state is Updater.InstallState.Installed) {
                    Icon(Icons.Rounded.CheckCircle, null, Modifier.size(26.dp), tint = primary)
                } else {
                    Icon(Icons.Rounded.Android, null, Modifier.size(24.dp), tint = primary)
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                if (detail.isNotEmpty()) {
                    Text(
                        detail,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        if (state !is Updater.InstallState.WaitingForUser) {
            Box(
                modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(99.dp)).background(primary.copy(alpha = 0.16f)),
            ) {
                val isIndeterminate = state is Updater.InstallState.Verifying || state is Updater.InstallState.WaitingForUser
                if (isIndeterminate) {
                    val barWidth = 0.38f
                    Box(
                        modifier = Modifier.fillMaxWidth(barWidth).height(8.dp)
                            .graphicsLayer {
                                translationX = (shimmer.coerceIn(0f, 1f)) * (size.width * 2.2f)
                            }
                            .clip(RoundedCornerShape(99.dp))
                            .background(Brush.horizontalGradient(listOf(primary, secondary, primary))),
                    )
                } else {
                    val fill = animatedFraction.coerceIn(0f, 1f)
                    Box(
                        modifier = Modifier.fillMaxWidth(fill.coerceAtLeast(0.02f)).height(8.dp)
                            .clip(RoundedCornerShape(99.dp))
                            .background(Brush.horizontalGradient(listOf(primary, secondary))),
                    )
                }
            }
        }
    }
}

/**
 * A newer release: what changed, and a button that downloads the APK for
 * this phone and opens Android's installer. Falls back to the release page
 * when the release has no APK to offer.
 */
@Composable
fun UpdateDialog(found: UpdateCheck.Release, onDismiss: () -> Unit, onNotNow: (UpdateCheck.Release) -> Unit = { onDismiss() }) {
    val context = LocalContext.current
    val install = rememberUpdateInstall(found)
    val release = install.release
    val progress = install.progress
    val error = install.error
    val kept = install.kept
    val apk = release.apk
    val installState by Updater.installState.collectAsState()
    val busy = progress != null || installState.isActive
    val canDismiss = !busy

    LaunchedEffect(installState) {
        if (installState is Updater.InstallState.Installed) {
            delay(1_200L)
            onDismiss()
        }
    }

    fun start() = install.start()

    FloatingCard(
        onDismiss = onDismiss,
        title = "Blynx Music update",
        dismissible = canDismiss,
        actions = {
            Column(Modifier.fillMaxWidth().padding(horizontal = 6.dp)) {
                Button(enabled = !busy, onClick = {
                    if (apk == null) {
                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, release.page.toUri())) }
                        onDismiss()
                    } else start()
                }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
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
                            apk == null -> com.opentune.i18n.Tr.t("Open music.blynx.vip")
                            else -> com.opentune.i18n.Tr.t("Install update")
                        }
                    )
                }
                if (!busy) {
                    TextButton(onClick = { onNotNow(release) }, modifier = Modifier.fillMaxWidth()) {
                        Text(com.opentune.i18n.Tr.t("Not now"))
                    }
                } else if (progress != null) {
                    TextButton(onClick = { install.cancel() }, modifier = Modifier.fillMaxWidth()) {
                        Text(com.opentune.i18n.Tr.t("Cancel download"))
                    }
                } else {
                    TextButton(enabled = false, onClick = {}, modifier = Modifier.fillMaxWidth()) {
                        Text(
                            if (installState is Updater.InstallState.WaitingForUser) com.opentune.i18n.Tr.t("Finish in Android's prompt…")
                            else com.opentune.i18n.Tr.t("Keep Blynx Music open while installing…")
                        )
                    }
                }
            }
        },
    ) {
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())
            .padding(horizontal = 4.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            ReleaseHero(release.version, com.opentune.i18n.Tr.f("Update available · you have {0}", BuildConfig.VERSION_NAME))
            if (installState.isActive || installState is Updater.InstallState.Installed) {
                LiveUpdateProgressCard(installState)
            }
            ReleaseNotes(release.notes)
            if (apk != null) {
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainer).padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Ready for your phone", style = MaterialTheme.typography.titleMedium)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        Icon(Icons.Rounded.Android, null, Modifier.size(28.dp), tint = MaterialTheme.colorScheme.primary)
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(apk.name, style = MaterialTheme.typography.bodyMedium)
                            Text(if (apk.bytes > 0) com.opentune.i18n.Tr.f("Android app · {0}", Formatter.formatShortFileSize(context, apk.bytes)) else "Android app",
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    if (progress != null && installState is Updater.InstallState.Idle) {
                        LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                        Text(com.opentune.i18n.Tr.f("Downloading · {0}%", (progress * 100).toInt()), style = MaterialTheme.typography.labelMedium)
                    }
                    if (!busy && kept > 0) TextButton(onClick = { Updater.deleteCached(context); install.kept = 0 }) {
                        Text(com.opentune.i18n.Tr.f("Remove saved update ({0})", Formatter.formatShortFileSize(context, kept)))
                    }
                }
            }
            error?.let {
                Text(it, color = MaterialTheme.colorScheme.onErrorContainer, style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
                        .background(MaterialTheme.colorScheme.errorContainer).padding(16.dp))
            }
            Spacer(Modifier.height(4.dp))
        }
    }
}
