package com.pranshulgg.recordmaster.core.recovery

import android.content.Context
import android.util.Log
import com.pranshulgg.recordmaster.BuildConfig
import com.pranshulgg.recordmaster.core.data.AppDatabase
import com.pranshulgg.recordmaster.core.data.FontPreferences
import com.pranshulgg.recordmaster.core.data.PreferencesManager
import com.pranshulgg.recordmaster.core.data.RemoteConfigJson
import com.pranshulgg.recordmaster.helpers.PreferencesHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File

data class SafeBackupMetadata(
    val timestamp: Long,
    val configVersion: String,
    val appVersion: String,
)

sealed interface SafeBackupResult {
    data class Success(val directory: File, val metadata: SafeBackupMetadata) : SafeBackupResult
    data class Failure(val message: String) : SafeBackupResult
}

/**
 * Captures the current known-good state before any remote config or popup state
 * is applied. Backups live in `filesDir/safe_backups/latest_safe` and are never
 * deleted when the user disables remote control — Self Recover must still work.
 */
class SafeBackupManager(
    private val context: Context,
    private val prefs: PreferencesManager,
    private val fontPrefs: FontPreferences,
    private val database: AppDatabase,
) {
    private val backupsRoot = File(context.filesDir, BACKUPS_ROOT)
    val backupDir: File get() = File(backupsRoot, LATEST_DIR)

    fun hasBackup(): Boolean = File(backupDir, METADATA_FILE).exists()

    suspend fun createBackup(incomingConfigVersion: String = ""): SafeBackupResult =
        withContext(Dispatchers.IO) {
            runCatching {
                PreferencesHelper.init(context)
                val staging = File(backupsRoot, STAGING_DIR)
                val previous = File(backupsRoot, PREVIOUS_DIR)
                if (staging.exists()) staging.deleteRecursively()
                if (previous.exists()) previous.deleteRecursively()
                staging.mkdirs()

                val timestamp = System.currentTimeMillis()
                val appliedVersion = prefs.appliedRemoteConfigVersion()
                    .takeIf { it.isNotBlank() }
                    ?: incomingConfigVersion.ifBlank { "0" }

                val activeConfig = prefs.activeRemoteConfigJson().takeIf { it.isNotBlank() }
                    ?: RemoteConfigJson.toJson(RemoteConfigJson.fromAsset(context))

                File(staging, CONFIG_FILE).writeText(activeConfig)
                File(staging, FLAGS_FILE).writeText(
                    prefs.activeFeatureFlagsJson().takeIf { it.isNotBlank() } ?: "{}"
                )
                File(staging, PREFS_FILE).writeText(prefs.exportPreferencesJson())
                File(staging, FONT_PREFS_FILE).writeText(fontPrefs.exportJson())
                File(staging, SHARED_PREFS_FILE).writeText(PreferencesHelper.exportJson())
                copyDatabase(staging)
                File(staging, METADATA_FILE).writeText(
                    JSONObject().apply {
                        put("timestamp", timestamp)
                        put("configVersion", appliedVersion)
                        put("appVersion", BuildConfig.VERSION_NAME)
                        put("incomingConfigVersion", incomingConfigVersion)
                    }.toString()
                )

                if (backupDir.exists() && !backupDir.renameTo(previous)) {
                    error("Could not rotate the previous safe backup")
                }
                if (!staging.renameTo(backupDir)) {
                    if (previous.exists()) previous.renameTo(backupDir)
                    error("Could not publish the new safe backup")
                }
                previous.deleteRecursively()

                prefs.setSafeBackupLastAt(timestamp)
                val metadata = SafeBackupMetadata(
                    timestamp = timestamp,
                    configVersion = appliedVersion,
                    appVersion = BuildConfig.VERSION_NAME,
                )
                Log.d(TAG, "Safe backup created: ${backupDir.absolutePath} v$appliedVersion")
                SafeBackupResult.Success(backupDir, metadata)
            }.getOrElse { error ->
                Log.e(TAG, "Safe backup failed", error)
                SafeBackupResult.Failure(error.message ?: "Could not create a safe backup")
            }
        }

    suspend fun readMetadata(): SafeBackupMetadata? = withContext(Dispatchers.IO) {
        val file = File(backupDir, METADATA_FILE)
        if (!file.exists()) return@withContext null
        runCatching {
            val json = JSONObject(file.readText())
            SafeBackupMetadata(
                timestamp = json.optLong("timestamp"),
                configVersion = json.optString("configVersion").ifBlank { "0" },
                appVersion = json.optString("appVersion"),
            )
        }.getOrNull()
    }

    private fun copyDatabase(targetDir: File) {
        val source = context.getDatabasePath("recordmaster.db")
        if (!source.exists()) return
        runCatching {
            database.openHelper.writableDatabase
                .query("PRAGMA wal_checkpoint(TRUNCATE)")
                .use { it.moveToFirst() }
        }
        source.copyTo(File(targetDir, DB_FILE), overwrite = true)
        listOf("-wal", "-shm").forEach { suffix ->
            val sidecar = File(source.absolutePath + suffix)
            if (sidecar.exists()) {
                sidecar.copyTo(File(targetDir, DB_FILE + suffix), overwrite = true)
            }
        }
    }

    companion object {
        const val TAG = "SafeBackupManager"
        const val BACKUPS_ROOT = "safe_backups"
        const val LATEST_DIR = "latest_safe"
        const val STAGING_DIR = "latest_safe_staging"
        const val PREVIOUS_DIR = "previous_safe"

        const val CONFIG_FILE = "remote_config.json"
        const val FLAGS_FILE = "feature_flags.json"
        const val PREFS_FILE = "preferences.json"
        const val FONT_PREFS_FILE = "font_preferences.json"
        const val SHARED_PREFS_FILE = "shared_preferences.json"
        const val DB_FILE = "recordmaster.db"
        const val METADATA_FILE = "metadata.json"
    }
}
