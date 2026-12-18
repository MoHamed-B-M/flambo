package com.pranshulgg.recordmaster.core.data

import android.util.Log
import com.pranshulgg.recordmaster.core.recovery.SafeBackupManager
import com.pranshulgg.recordmaster.core.recovery.SafeBackupResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

sealed interface RemoteApplyResult {
    data class Applied(val configVersion: String) : RemoteApplyResult
    data class Skipped(val reason: String) : RemoteApplyResult
    data class Failed(val message: String) : RemoteApplyResult
}

enum class RemoteApplyPhase {
    CREATING_BACKUP,
    APPLYING_CHANGES,
}

/**
 * Single entry point for applying remote config. A verified safe backup is a
 * hard prerequisite: no flag or announcement state is written unless the
 * backup succeeds.
 */
class RemoteConfigManager(
    private val prefs: PreferencesManager,
    private val backupManager: SafeBackupManager,
) {
    suspend fun apply(
        config: RemoteConfig,
        onPhase: (RemoteApplyPhase) -> Unit = {},
    ): RemoteApplyResult = withContext(Dispatchers.IO) {
        if (!prefs.remoteControlEnabled()) {
            Log.d(TAG, "Apply skipped: remote control is disabled")
            return@withContext RemoteApplyResult.Skipped("Remote control is disabled")
        }
        if (!prefs.safeBackupEnabled()) {
            return@withContext RemoteApplyResult.Failed("Safe backup is unavailable")
        }

        onPhase(RemoteApplyPhase.CREATING_BACKUP)
        when (val backup = backupManager.createBackup(config.configVersion)) {
            is SafeBackupResult.Failure -> {
                RemoteApplyResult.Failed(backup.message)
            }
            is SafeBackupResult.Success -> {
                onPhase(RemoteApplyPhase.APPLYING_CHANGES)
                runCatching {
                    val flags = JSONObject().apply {
                        config.featureFlags.forEach { (key, value) -> put(key, value) }
                    }
                    prefs.setActiveRemoteConfigJson(RemoteConfigJson.toJson(config))
                    prefs.setActiveFeatureFlagsJson(flags.toString())
                    prefs.setAppliedRemoteConfigVersion(config.configVersion)
                    prefs.setLastRemoteConfigVersion(config.configVersion)
                    Log.d(TAG, "Applied remote config ${config.configVersion} after safe backup")
                    RemoteApplyResult.Applied(config.configVersion)
                }.getOrElse { error ->
                    Log.e(TAG, "Apply failed after backup", error)
                    RemoteApplyResult.Failed(error.message ?: "Could not apply remote config")
                }
            }
        }
    }

    companion object {
        const val TAG = "RemoteConfigManager"
        const val CACHE_FILE = "remote_config_cache.json"
    }
}
