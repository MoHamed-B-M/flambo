package com.pranshulgg.recordmaster.core.updates

import java.io.File

/** Coarse lifecycle of an APK download/install attempt. */
enum class ApkDownloadStatus {
    IDLE,
    DOWNLOADING,
    DOWNLOADED,
    INSTALLING,
    FAILED,
}

/**
 * UI-facing download state. The [file] reference is kept here so reopening the
 * update sheet still shows the "To Be Installed" card.
 */
data class ApkDownloadState(
    val status: ApkDownloadStatus = ApkDownloadStatus.IDLE,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val file: File? = null,
    val version: String? = null,
    val abi: String? = null,
    val error: String? = null,
) {
    val progress: Float
        get() = if (totalBytes <= 0L) {
            0f
        } else {
            (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
        }

    val isReadyToInstall: Boolean
        get() = status == ApkDownloadStatus.DOWNLOADED && file != null
}

/** Outcome of launching the Android installer or its unknown-sources settings. */
sealed interface InstallOutcome {
    data object Launched : InstallOutcome
    data object PermissionRequired : InstallOutcome
    data object NotPending : InstallOutcome
    data class Failed(val message: String) : InstallOutcome
}
