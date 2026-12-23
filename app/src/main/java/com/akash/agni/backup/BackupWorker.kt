package com.akash.agni.backup

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.akash.agni.container
import com.akash.agni.data.Backup
import kotlinx.coroutines.flow.first

class BackupWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val c = applicationContext.container
        if (!c.settings.autoBackup.first().on) return Result.success()
        val ok = AutoBackup(applicationContext, c.settings, Backup(applicationContext, c.db, c.settings)).run()
        // After a few tries, wait for next week. "success" keeps the weekly schedule as it is.
        return if (ok || runAttemptCount >= 2) Result.success() else Result.retry()
    }
}
