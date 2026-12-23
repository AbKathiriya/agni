package com.akash.agni.backup

import java.io.OutputStream
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequest
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.akash.agni.R
import com.akash.agni.data.Backup
import com.akash.agni.data.SettingsStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.util.concurrent.TimeUnit

/** For counting what an export would hold without keeping it. */
private object NoOutput : OutputStream() {
    override fun write(b: Int) = Unit
    override fun write(b: ByteArray, off: Int, len: Int) = Unit
}

/** The weekly backup into his folder: the schedule, one run of it, and what he is told. */
class AutoBackup(
    private val context: Context,
    private val settings: SettingsStore,
    private val backup: Backup,
) {
    /** Remembers the folder and keeps the right to write there after a restart. */
    suspend fun choose(tree: Uri) = withContext(Dispatchers.IO) {
        val old = settings.autoBackup.first().folder
        context.contentResolver.takePersistableUriPermission(tree, FLAGS)
        if (old != null && old != tree.toString()) {
            runCatching { context.contentResolver.releasePersistableUriPermission(Uri.parse(old), FLAGS) }
        }
        val name = SafFolder(context.contentResolver, tree).name()
        settings.updateAutoBackup {
            // A new folder starts with a clean record.
            AutoBackupState(on = true, folder = tree.toString(), folderName = name, lastDay = it.lastDay.takeIf { old == tree.toString() })
        }
        schedule()
    }

    /** Off keeps the files and the folder. */
    suspend fun setOn(on: Boolean) {
        settings.updateAutoBackup { it.copy(on = on) }
        if (on) schedule() else WorkManager.getInstance(context).cancelUniqueWork(WORK)
    }

    fun schedule() {
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.KEEP, request())
    }

    /** True if a backup was written and read back. */
    suspend fun run(): Boolean = lock.withLock {
        val folder = settings.autoBackup.first().folder ?: return@withLock false
        busy.value = true
        try {
            val today = LocalDate.now()
            val failure = try {
                withContext(Dispatchers.IO) {
                    val rows = backup.export(NoOutput).counts.values.sum()
                    writeBackup(
                        SafFolder(context.contentResolver, Uri.parse(folder)),
                        today,
                        write = { backup.export(it) },
                        verify = { input, written -> backup.inspect(input).let { it.canRestore && it.summary == written } },
                        holdsMore = { input -> (backup.inspect(input).summary?.counts?.values?.sum() ?: 0) > rows },
                    )
                }
                null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                failureReason(e)
            }
            var tell = false
            settings.updateAutoBackup {
                if (failure == null) return@updateAutoBackup BackupRules.succeeded(it, today.toEpochDay())
                val next = BackupRules.failed(it, today.toEpochDay(), failure)
                tell = BackupRules.shouldNotify(next) && NotificationManagerCompat.from(context).areNotificationsEnabled()
                if (tell) next.copy(notified = true) else next
            }
            if (failure == null) NotificationManagerCompat.from(context).cancel(NOTIFICATION)
            else if (tell) notify(failure)
            failure == null
        } finally {
            busy.value = false
        }
    }

    // areNotificationsEnabled() was checked by the caller.
    @SuppressLint("MissingPermission")
    private fun notify(reason: String) {
        context.getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel(CHANNEL, "Backup", NotificationManager.IMPORTANCE_LOW))
        val open = context.packageManager.getLaunchIntentForPackage(context.packageName) ?: Intent()
        NotificationManagerCompat.from(context).notify(
            NOTIFICATION,
            NotificationCompat.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_launcher_monochrome)
                .setContentTitle("Weekly backup")
                .setContentText(BackupRules.failureText(reason))
                .setContentIntent(PendingIntent.getActivity(context, 0, open, PendingIntent.FLAG_IMMUTABLE))
                .setAutoCancel(true)
                .build(),
        )
    }

    companion object {
        private const val WORK = "weekly-backup"
        private const val CHANNEL = "backup"
        private const val NOTIFICATION = 7500
        private const val FLAGS = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION

        /** One run at a time, from the button or the schedule. */
        private val lock = Mutex()
        private val busy = MutableStateFlow(false)
        val running: StateFlow<Boolean> get() = busy

        /** The first run is a week away: choosing a folder backs up at once by itself. */
        fun request(): PeriodicWorkRequest = PeriodicWorkRequestBuilder<BackupWorker>(7, TimeUnit.DAYS)
            .setInitialDelay(7, TimeUnit.DAYS)
            .setConstraints(Constraints.Builder().setRequiresBatteryNotLow(true).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 1, TimeUnit.HOURS)
            .build()
    }
}
