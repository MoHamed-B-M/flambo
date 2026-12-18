package com.pranshulgg.recordmaster.core.recovery

import android.content.Context
import android.util.Log
import com.pranshulgg.recordmaster.core.data.AppDatabase
import com.pranshulgg.recordmaster.core.data.FontPreferences
import com.pranshulgg.recordmaster.core.data.PreferencesManager
import com.pranshulgg.recordmaster.core.data.RemoteConfig
import com.pranshulgg.recordmaster.core.data.RemoteConfigJson
import com.pranshulgg.recordmaster.core.data.RemoteConfigManager
import com.pranshulgg.recordmaster.helpers.PreferencesHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

sealed interface SelfRecoveryResult {
    data class Success(val metadata: SafeBackupMetadata) : SelfRecoveryResult
    data class NoBackup(val message: String) : SelfRecoveryResult
    data class Failure(val message: String) : SelfRecoveryResult
}

/** Restores the known-good state captured by [SafeBackupManager]. */
class SelfRecoveryManager(
    private val context: Context,
    private val prefs: PreferencesManager,
    private val fontPrefs: FontPreferences,
    private val backups: SafeBackupManager,
    private val onRestored: () -> Unit,
) {
    suspend fun recover(): SelfRecoveryResult = withContext(Dispatchers.IO) {
        if (!backups.hasBackup()) {
            Log.w(TAG, "Self recover skipped: no safe backup found")
            return@withContext SelfRecoveryResult.NoBackup(
                "No safe backup found yet. Nothing to restore."
            )
        }

        val metadata = backups.readMetadata()
            ?: run {
                Log.w(TAG, "Self recover failed: backup metadata unreadable")
                return@withContext SelfRecoveryResult.Failure(
                    "Safe backup metadata is unreadable."
                )
            }

        val dir = backups.backupDir
        val required = listOf(
            SafeBackupManager.CONFIG_FILE,
            SafeBackupManager.FLAGS_FILE,
            SafeBackupManager.PREFS_FILE,
            SafeBackupManager.FONT_PREFS_FILE,
            SafeBackupManager.SHARED_PREFS_FILE,
            SafeBackupManager.DB_FILE,
        )
        if (required.any { !File(dir, it).exists() }) {
            return@withContext SelfRecoveryResult.Failure(
                "The safe backup is incomplete and cannot be restored."
            )
        }

        runCatching {
            PreferencesHelper.init(context)

            // Close Room before replacing its files, including WAL sidecars.
            AppDatabase.clearInstance()
            val dbFile = context.getDatabasePath(SafeBackupManager.DB_FILE)
            dbFile.parentFile?.mkdirs()
            File(dbFile.absolutePath + "-wal").delete()
            File(dbFile.absolutePath + "-shm").delete()
            File(dir, SafeBackupManager.DB_FILE).copyTo(dbFile, overwrite = true)
            listOf("-wal", "-shm").forEach { suffix ->
                val sidecar = File(dir, SafeBackupManager.DB_FILE + suffix)
                if (sidecar.exists()) {
                    sidecar.copyTo(File(dbFile.absolutePath + suffix), overwrite = true)
                }
            }

            PreferencesHelper.importJson(File(dir, SafeBackupManager.SHARED_PREFS_FILE).readText())
            fontPrefs.importJson(File(dir, SafeBackupManager.FONT_PREFS_FILE).readText())
            prefs.importPreferencesJson(File(dir, SafeBackupManager.PREFS_FILE).readText())

            // Explicitly revert the remote state even if the prefs snapshot predates it.
            prefs.setActiveRemoteConfigJson(
                File(dir, SafeBackupManager.CONFIG_FILE).readText()
                    .ifBlank { RemoteConfigJson.toJson(RemoteConfig.DEFAULT) }
            )
            prefs.setActiveFeatureFlagsJson(
                File(dir, SafeBackupManager.FLAGS_FILE).readText().ifBlank { "{}" }
            )
            prefs.setAppliedRemoteConfigVersion(metadata.configVersion)
            prefs.setLastRemoteConfigVersion(metadata.configVersion)

            // Drop any cached hotfix/fetch result from the apply that caused trouble.
            runCatching { File(context.filesDir, RemoteConfigManager.CACHE_FILE).delete() }
            runCatching {
                context.filesDir.listFiles()?.forEach { file ->
                    if (file.name.startsWith("remote_hotfix")) file.deleteRecursively()
                }
                context.cacheDir.listFiles()?.forEach { file ->
                    if (file.name.startsWith("remote_hotfix")) file.deleteRecursively()
                }
            }
            // Marker survives restore so the next launch can confirm success.
            runCatching { File(context.filesDir, RECOVERY_SUCCESS_MARKER).writeText("1") }
            onRestored()

            Log.d(TAG, "Restored safe backup from ${dir.absolutePath}")
            SelfRecoveryResult.Success(metadata)
        }.getOrElse { error ->
            Log.e(TAG, "Self recovery failed", error)
            SelfRecoveryResult.Failure(error.message ?: "Could not restore the safe backup.")
        }
    }

    companion object {
        const val TAG = "SelfRecoveryManager"
        const val RECOVERY_SUCCESS_MARKER = "self_recovery_success.marker"
    }
}
