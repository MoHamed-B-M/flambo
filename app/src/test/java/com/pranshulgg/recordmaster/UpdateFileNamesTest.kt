package com.pranshulgg.recordmaster

import com.pranshulgg.recordmaster.core.updates.ApkDownloadState
import com.pranshulgg.recordmaster.core.updates.ApkDownloadStatus
import com.pranshulgg.recordmaster.core.updates.UpdateFileNames
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateFileNamesTest {

    @Test
    fun buildsStableNamesForSplitAbis() {
        assertEquals(
            "Flambo-arm64-v8a-v2.0.3.apk",
            UpdateFileNames.apk("arm64-v8a", "v2.0.3"),
        )
        assertEquals(
            "Flambo-armeabi-v7a-2.0.3.apk",
            UpdateFileNames.apk("armeabi-v7a", "2.0.3"),
        )
    }

    @Test
    fun sanitizesUnsafeCharactersInTags() {
        val name = UpdateFileNames.apk("arm64-v8a", "2.0.0-dev(#539)")
        assertEquals("Flambo-arm64-v8a-2.0.0-dev__539.apk", name)
        assertFalse(name.contains('#'))
        assertFalse(name.contains('('))
    }

    @Test
    fun fallsBackForBlankInputs() {
        assertEquals(
            "Flambo-universal-update.apk",
            UpdateFileNames.apk("++", "###"),
        )
    }

    @Test
    fun downloadStateProgressAndReadiness() {
        val idle = ApkDownloadState()
        assertEquals(0f, idle.progress, 0f)
        assertFalse(idle.isReadyToInstall)

        val downloading = ApkDownloadState(
            status = ApkDownloadStatus.DOWNLOADING,
            downloadedBytes = 50L,
            totalBytes = 200L,
        )
        assertEquals(0.25f, downloading.progress, 0f)
        assertFalse(downloading.isReadyToInstall)

        val ready = ApkDownloadState(
            status = ApkDownloadStatus.DOWNLOADED,
            downloadedBytes = 200L,
            totalBytes = 200L,
            file = java.io.File("update.apk"),
        )
        assertEquals(1f, ready.progress, 0f)
        assertTrue(ready.isReadyToInstall)
    }
}
