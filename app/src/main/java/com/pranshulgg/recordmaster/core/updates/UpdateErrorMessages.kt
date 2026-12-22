package com.pranshulgg.recordmaster.core.updates

import java.io.FileNotFoundException
import java.io.IOException
import java.net.SocketTimeoutException
import java.util.Locale

/**
 * Pure, UI-agnostic helpers for update failure messages and stale-download
 * decisions. Keeping these free of Android dependencies makes them unit-testable
 * on the JVM.
 */
object UpdateErrorMessages {

    const val OFFLINE = "No internet connection. Check your connection and try again."
    const val NETWORK = "Network error while reaching the update server. Try again."
    const val STORAGE = "Could not save the update file. Check free storage and try again."
    const val INCOMPLETE = "The download was interrupted. Check your connection and try again."
    const val INVALID_APK = "The downloaded file is not a valid update package. Try again."
    const val PERMISSION_DENIED = "Flambo cannot write the update file. Check storage permissions."
    const val NO_INSTALLER = "No installer is available on this device."
    const val SHARE_FAILED = "The downloaded update could not be shared with the installer."
    const val INSTALL_FAILED = "Could not start the installer. Try again."
    const val PERMISSION_REQUIRED = "Allow installation from this source in Settings, then tap Install update."

    private val OFFLINE_MARKERS = listOf(
        "unable to resolve host",
        "failed to connect",
        "network is unreachable",
        "no address associated",
        "connection refused",
        "software caused connection abort",
        "socket closed",
    )

    private val STORAGE_MARKERS = listOf(
        "no space left",
        "enospc",
        "read-only file system",
        "erofs",
        "permission denied",
        "eacces",
        "too many links",
    )

    /** Message for a failed GitHub release lookup. */
    fun friendlyCheckError(error: Exception): String = when {
        error is SocketTimeoutException -> "The update check timed out. Check your connection and try again."
        isOfflineError(error) -> OFFLINE
        error is IOException -> NETWORK
        else -> "Could not check for updates right now. Try again later."
    }

    /** Message for a failed APK download, distinguishing network and storage failures. */
    fun friendlyDownloadError(error: Exception): String = when {
        error is DownloadStorageFailure -> STORAGE
        error is DownloadValidationFailure -> error.message ?: INVALID_APK
        error is DownloadHttpFailure -> "Download failed with HTTP ${error.code}. Try again later."
        error is DownloadNetworkFailure -> networkDownloadError(error)
        error is SecurityException -> PERMISSION_DENIED
        error is FileNotFoundException -> STORAGE
        error is IllegalArgumentException -> "This update link is invalid. Try again later."
        isStorageError(error) -> STORAGE
        error is IOException -> networkDownloadError(error)
        else -> error.message?.takeIf { it.isNotBlank() } ?: "Update download failed. Try again."
    }

    /** Message for a failed installer launch. */
    fun friendlyInstallError(error: Exception): String = when (error) {
        is SecurityException -> "Flambo is not allowed to start the installer."
        is IllegalArgumentException -> SHARE_FAILED
        else -> if (isNoInstallerError(error)) NO_INSTALLER else INSTALL_FAILED
    }

    /** True when the first four bytes are a ZIP/APK local file header. */
    fun hasApkSignature(header: ByteArray): Boolean =
        header.size >= 4 &&
            header[0] == 0x50.toByte() &&
            header[1] == 0x4B.toByte() &&
            header[2] == 0x03.toByte() &&
            header[3] == 0x04.toByte()

    /**
     * True when a downloaded APK is no longer newer than the installed version
     * and should be removed. Unparseable or missing versions are preserved so a
     * valid download is never deleted on a guess.
     */
    fun isStaleDownloadedVersion(downloadedVersion: String?, installedVersion: String): Boolean {
        if (downloadedVersion.isNullOrBlank() || installedVersion.isBlank()) return false
        val parsedDownloaded = SemanticVersion.parse(downloadedVersion) ?: return false
        val parsedInstalled = SemanticVersion.parse(installedVersion) ?: return false
        return parsedDownloaded <= parsedInstalled
    }

    fun isNoInstallerError(error: Exception): Boolean =
        error.javaClass.simpleName == "ActivityNotFoundException" ||
            error.message?.contains("No Activity found to handle Intent", ignoreCase = true) == true

    private fun networkDownloadError(error: Exception): String =
        if (isOfflineError(error) || error is SocketTimeoutException) OFFLINE else NETWORK

    private fun isOfflineError(error: Throwable?): Boolean {
        var current: Throwable? = error
        var depth = 0
        while (current != null && depth < 4) {
            val text = (current.message ?: "").lowercase(Locale.US)
            if (OFFLINE_MARKERS.any { text.contains(it) }) return true
            val next = current.cause
            current = if (next === current) null else next
            depth++
        }
        return false
    }

    private fun isStorageError(error: Exception): Boolean {
        val text = (error.message ?: "").lowercase(Locale.US)
        return STORAGE_MARKERS.any { text.contains(it) }
    }
}

/** Internal marker for an I/O failure while writing the downloaded APK to disk. */
class DownloadStorageFailure(message: String, cause: Throwable? = null) : IOException(message, cause)

/** Internal marker for an I/O failure while reading the APK from the network. */
class DownloadNetworkFailure(message: String, cause: Throwable? = null) : IOException(message, cause)

/** Internal marker for an unsuccessful APK download HTTP status. */
class DownloadHttpFailure(val code: Int) : IOException("Download failed with HTTP $code")

/** Internal marker for a completed download that failed APK/integrity validation. */
class DownloadValidationFailure(message: String) : IOException(message)
