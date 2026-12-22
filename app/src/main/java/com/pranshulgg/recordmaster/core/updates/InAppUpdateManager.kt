package com.pranshulgg.recordmaster.core.updates

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Coordinates release lookup with download/install state for the UI.
 *
 * Kept as a small, UI-agnostic class so MainActivity can own one instance
 * across configuration changes while Settings can trigger manual checks.
 */
class InAppUpdateManager(
    private val service: GitHubUpdateService = GitHubUpdateService(),
    private val downloadManager: ApkDownloadManager = ApkDownloadManager,
) {
    private val _availableUpdate = MutableStateFlow<AvailableUpdate?>(null)
    val availableUpdate: StateFlow<AvailableUpdate?> = _availableUpdate.asStateFlow()

    val downloadState: StateFlow<ApkDownloadState> = downloadManager.state

    /** Restores a previously completed APK, if it is still newer than the installed version. */
    fun restore(context: Context, installedVersion: String) {
        downloadManager.restore(context, installedVersion)
    }

    /** Removes a downloaded APK that has since been installed. */
    fun cleanupStaleDownload(context: Context, installedVersion: String): Boolean =
        downloadManager.cleanupIfAlreadyInstalled(context, installedVersion)

    suspend fun checkForUpdate(includePrereleases: Boolean): UpdateCheckResult {
        return service.checkForUpdate(includePrereleases = includePrereleases)
    }

    /** Remembers an available update so the sheet can render it. */
    fun setAvailableUpdate(update: AvailableUpdate?) {
        _availableUpdate.value = update
    }

    suspend fun download(context: Context, update: AvailableUpdate): Boolean {
        setAvailableUpdate(update)
        return downloadManager.download(context, update) != null
    }

    fun install(context: Context): InstallOutcome {
        val file = downloadState.value.file ?: return InstallOutcome.NotPending
        return downloadManager.installApk(context, file)
    }

    fun resumePendingInstall(context: Context): InstallOutcome =
        downloadManager.resumePendingInstall(context)

    fun cancelDownload() = downloadManager.cancelDownload()

    fun deleteDownloadedApk(context: Context) = downloadManager.deleteDownloadedApk(context)
}
