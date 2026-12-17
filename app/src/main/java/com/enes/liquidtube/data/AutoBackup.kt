package com.enes.liquidtube.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.enes.liquidtube.sync.SyncEntryPoint
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.util.concurrent.TimeUnit

/** Online backup: the backup file, kept on your LiquidTube server and refreshed every day. */
object AutoBackup {
    private const val WORK = "auto-backup"

    data class Status(val on: Boolean, val lastAt: Long, val lastFailed: Boolean)

    private val _status = MutableStateFlow(Status(false, 0, false))
    val status: StateFlow<Status> = _status.asStateFlow()

    // Not part of the backup itself (STORES in Backup).
    private fun prefs(context: Context) = context.getSharedPreferences("auto_backup", Context.MODE_PRIVATE)

    private fun sync(context: Context) =
        EntryPointAccessors.fromApplication(context.applicationContext, SyncEntryPoint::class.java).serverSync()

    fun init(context: Context) {
        val p = prefs(context)
        // Backups used to go to a file in Google Drive: let go of it.
        p.getString("uri", null)?.let { old ->
            runCatching {
                context.contentResolver.releasePersistableUriPermission(
                    Uri.parse(old), Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                )
            }
            p.edit().clear().apply()
            WorkManager.getInstance(context).cancelUniqueWork(WORK)
        }
        refresh(context)
        if (_status.value.on) schedule(context)
    }

    private fun refresh(context: Context) {
        val p = prefs(context)
        _status.value = Status(p.getBoolean("on", false), p.getLong("last", 0L), p.getBoolean("failed", false))
    }

    suspend fun enable(context: Context): Result<Unit> {
        prefs(context).edit().putBoolean("on", true).apply()
        schedule(context)
        return runNow(context)
    }

    fun clear(context: Context) {
        prefs(context).edit().clear().apply()
        WorkManager.getInstance(context).cancelUniqueWork(WORK)
        refresh(context)
    }

    private fun temp(context: Context) = File(context.cacheDir, "server-backup.json")

    suspend fun runNow(context: Context): Result<Unit> {
        val file = temp(context)
        val result = runSuspendCatching {
            Backup.export(context, Uri.fromFile(file)).getOrThrow()
            sync(context).uploadBackup(file)
        }
        file.delete()
        prefs(context).edit()
            .putBoolean("failed", result.isFailure)
            .apply { if (result.isSuccess) putLong("last", System.currentTimeMillis()) }
            .apply()
        result.exceptionOrNull()?.let { Log.w("LiquidTube", "Backup to the server failed", it) }
        refresh(context)
        return result
    }

    /** Replaces the phone's data with the server's newest backup. Restart afterwards. */
    suspend fun restore(context: Context): Result<Unit> {
        val file = temp(context)
        return runCatching {
            sync(context).downloadBackup(file)
            Backup.restore(context, Uri.fromFile(file)).getOrThrow()
        }.also { file.delete() }
    }

    private fun schedule(context: Context) {
        val request = PeriodicWorkRequestBuilder<AutoBackupWorker>(24, TimeUnit.HOURS)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).setRequiresBatteryNotLow(true).build())
            .setInitialDelay(6, TimeUnit.HOURS)
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.KEEP, request)
    }
}

class AutoBackupWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result =
        if (AutoBackup.runNow(applicationContext).isSuccess) Result.success() else Result.retry()
}
