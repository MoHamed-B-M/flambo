package com.pranshulgg.recordmaster

import com.pranshulgg.recordmaster.core.updates.DownloadHttpFailure
import com.pranshulgg.recordmaster.core.updates.DownloadNetworkFailure
import com.pranshulgg.recordmaster.core.updates.DownloadStorageFailure
import com.pranshulgg.recordmaster.core.updates.DownloadValidationFailure
import com.pranshulgg.recordmaster.core.updates.UpdateErrorMessages
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.FileNotFoundException
import java.io.IOException
import java.net.SocketTimeoutException

class UpdateResilienceTest {

    @Test
    fun offlineAndTimeoutErrorsGetActionableCheckMessages() {
        assertEquals(
            UpdateErrorMessages.OFFLINE,
            UpdateErrorMessages.friendlyCheckError(
                IOException("Unable to resolve host \"api.github.com\": No address associated with hostname")
            )
        )
        assertEquals(
            "The update check timed out. Check your connection and try again.",
            UpdateErrorMessages.friendlyCheckError(SocketTimeoutException("timeout"))
        )
        assertEquals(
            UpdateErrorMessages.NETWORK,
            UpdateErrorMessages.friendlyCheckError(IOException("unexpected end of stream"))
        )
        assertEquals(
            "Could not check for updates right now. Try again later.",
            UpdateErrorMessages.friendlyCheckError(IllegalStateException("boom"))
        )
    }

    @Test
    fun downloadErrorsDistinguishStorageNetworkAndHttp() {
        assertEquals(
            UpdateErrorMessages.STORAGE,
            UpdateErrorMessages.friendlyDownloadError(DownloadStorageFailure("disk full"))
        )
        assertEquals(
            UpdateErrorMessages.STORAGE,
            UpdateErrorMessages.friendlyDownloadError(
                FileNotFoundException("/storage/file.apk: open failed: ENOSPC (No space left on device)")
            )
        )
        assertEquals(
            UpdateErrorMessages.OFFLINE,
            UpdateErrorMessages.friendlyDownloadError(
                DownloadNetworkFailure("Connection lost", IOException("Failed to connect"))
            )
        )
        assertEquals(
            UpdateErrorMessages.NETWORK,
            UpdateErrorMessages.friendlyDownloadError(DownloadNetworkFailure("Connection lost"))
        )
        assertEquals(
            "Download failed with HTTP 404. Try again later.",
            UpdateErrorMessages.friendlyDownloadError(DownloadHttpFailure(404))
        )
        assertEquals(
            UpdateErrorMessages.INCOMPLETE,
            UpdateErrorMessages.friendlyDownloadError(DownloadValidationFailure(UpdateErrorMessages.INCOMPLETE))
        )
        assertEquals(
            UpdateErrorMessages.INVALID_APK,
            UpdateErrorMessages.friendlyDownloadError(DownloadValidationFailure(UpdateErrorMessages.INVALID_APK))
        )
        assertEquals(
            UpdateErrorMessages.PERMISSION_DENIED,
            UpdateErrorMessages.friendlyDownloadError(SecurityException("denied"))
        )
    }

    @Test
    fun installErrorsAreFriendlyAndNeverLeakRawExceptions() {
        assertEquals(
            UpdateErrorMessages.NO_INSTALLER,
            UpdateErrorMessages.friendlyInstallError(
                RuntimeException("No Activity found to handle Intent { act=android.intent.action.VIEW }")
            )
        )
        assertEquals(
            UpdateErrorMessages.SHARE_FAILED,
            UpdateErrorMessages.friendlyInstallError(IllegalArgumentException("Failed to find configured root"))
        )
        assertEquals(
            UpdateErrorMessages.INSTALL_FAILED,
            UpdateErrorMessages.friendlyInstallError(IllegalStateException("unexpected"))
        )
    }

    @Test
    fun detectsApkZipHeader() {
        assertTrue(
            UpdateErrorMessages.hasApkSignature(byteArrayOf(0x50, 0x4B, 0x03, 0x04, 0x14, 0x00))
        )
        assertFalse(UpdateErrorMessages.hasApkSignature(byteArrayOf(0x3C, 0x21, 0x44, 0x4F)))
        assertFalse(UpdateErrorMessages.hasApkSignature(byteArrayOf(0x50, 0x4B)))
    }

    @Test
    fun staleDownloadedVersionDetectionHandlesInstalledAndUnknownVersions() {
        assertFalse(UpdateErrorMessages.isStaleDownloadedVersion("v2.0.6", "2.0.5"))
        assertTrue(UpdateErrorMessages.isStaleDownloadedVersion("v2.0.5", "2.0.5"))
        assertTrue(UpdateErrorMessages.isStaleDownloadedVersion("v2.0.4", "2.0.5"))
        assertTrue(UpdateErrorMessages.isStaleDownloadedVersion("v2.0.5+14", "2.0.5"))
        assertFalse(UpdateErrorMessages.isStaleDownloadedVersion(null, "2.0.5"))
        assertFalse(UpdateErrorMessages.isStaleDownloadedVersion("beta-latest", "2.0.5"))
        assertFalse(UpdateErrorMessages.isStaleDownloadedVersion("v2.0.4", "dev-build"))
    }
}
