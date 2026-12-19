package com.opentune.ui.settings

import android.content.Context
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.opentune.data.library.LibraryStore
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.launch

class AndroidCloudBackupWorker(context: Context, parameters: WorkerParameters) :
    CoroutineWorker(context, parameters) {

    override suspend fun doWork(): Result {
        if (!AndroidCloudBackup.hasConnection(applicationContext)) return Result.success()
        if (foreground) return Result.retry()
        val synced = AndroidCloudBackup.sync(applicationContext) { !foreground }
        return if (synced) Result.success() else Result.retry()
    }

    companion object {
        private const val RECURRING = "blynx-cloud-backup"
        private const val AFTER_CLOSE = "blynx-cloud-backup-after-close"
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        @Volatile private var foreground = false
        private val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .setRequiresBatteryNotLow(true)
            .build()

        @OptIn(FlowPreview::class)
        internal fun observeApp(context: Context) {
            val app = context.applicationContext
            // Live two-way sync when likes, playlists or saved lists change while using the app.
            scope.launch {
                // Enqueueing WorkManager touches its database; keep it off Application.onCreate's thread.
                if (AndroidCloudBackup.hasConnection(app)) schedule(app)
                LibraryStore.awaitReady()
                merge(
                    LibraryStore.liked.drop(1),
                    LibraryStore.playlists.drop(1),
                    LibraryStore.savedLists.drop(1),
                ).debounce(4_000L).collect {
                    if (AndroidCloudBackup.isRemoteApplyCurrent()) return@collect
                    if (AndroidCloudBackup.hasConnection(app)) {
                        AndroidCloudBackup.sync(app)
                    }
                }
            }
            ProcessLifecycleOwner.get().lifecycle.addObserver(object : DefaultLifecycleObserver {
                override fun onStart(owner: LifecycleOwner) {
                    foreground = true
                    if (!AndroidCloudBackup.hasConnection(app)) return
                    // Pull remote edits shortly after the screen is visible, without slowing startup.
                    scope.launch {
                        delay(3_000L)
                        if (foreground && AndroidCloudBackup.hasConnection(app)) {
                            AndroidCloudBackup.sync(app)
                        }
                    }
                }

                override fun onStop(owner: LifecycleOwner) {
                    foreground = false
                    if (!AndroidCloudBackup.hasConnection(app)) return
                    val request = OneTimeWorkRequestBuilder<AndroidCloudBackupWorker>()
                        .setConstraints(constraints)
                        .setInitialDelay(2, TimeUnit.MINUTES)
                        .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.MINUTES)
                        .build()
                    WorkManager.getInstance(app).enqueueUniqueWork(AFTER_CLOSE, ExistingWorkPolicy.KEEP, request)
                }
            })
        }

        internal fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<AndroidCloudBackupWorker>(6, TimeUnit.HOURS)
                .setConstraints(constraints)
                .setInitialDelay(15, TimeUnit.MINUTES)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.MINUTES)
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(RECURRING, ExistingPeriodicWorkPolicy.KEEP, request)
        }

        internal fun cancel(context: Context) {
            val manager = WorkManager.getInstance(context)
            manager.cancelUniqueWork(AFTER_CLOSE)
            manager.cancelUniqueWork(RECURRING)
        }
    }
}
