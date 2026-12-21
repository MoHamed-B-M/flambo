package com.pranshulgg.recordmaster

import com.pranshulgg.recordmaster.core.updates.GitHubRelease
import com.pranshulgg.recordmaster.core.updates.ReleaseAsset
import com.pranshulgg.recordmaster.core.updates.SemanticVersion
import com.pranshulgg.recordmaster.core.updates.UpdateAssetMatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateDecisionTest {

    @Test
    fun parsesVersionTagsAndIgnoresBuildMetadata() {
        val prerelease = SemanticVersion.parse("v2.0.0-beta.1+meta")
        assertNotNull(prerelease)
        assertEquals(2L, prerelease!!.major)
        assertEquals(0L, prerelease.minor)
        assertEquals(0L, prerelease.patch)
        assertEquals(listOf("beta", "1"), prerelease.prerelease)

        val plain = SemanticVersion.parse("v1.7.4+14")
        assertNotNull(plain)
        assertTrue(plain!!.prerelease.isEmpty())
        assertNull(SemanticVersion.parse("beta-latest"))
    }

    @Test
    fun stableVersionIsNewerThanPrerelease() {
        assertTrue(SemanticVersion.isNewerThan("v2.0.1", "2.0.0-beta.1"))
        assertFalse(SemanticVersion.isNewerThan("v2.0.0-beta.1", "2.0.1"))
        assertTrue(SemanticVersion.isNewerThan("v2.0.0", "v2.0.0-rc.1"))
    }

    @Test
    fun prereleaseIdentifiersCompareNumerically() {
        assertFalse(SemanticVersion.isNewerThan("v2.0.0-beta.2", "v2.0.0-beta.10"))
        assertTrue(SemanticVersion.isNewerThan("v2.0.0-beta.10", "v2.0.0-beta.2"))
        assertFalse(SemanticVersion.isNewerThan("v1.7.4+14", "v1.7.4"))
    }

    @Test
    fun unparseableCurrentVersionIsTreatedAsOlder() {
        assertTrue(SemanticVersion.isNewerThan("v2.0.2", "2.0.0-dev(#534)"))
        assertFalse(SemanticVersion.isNewerThan("beta-latest", "2.0.1"))
    }

    @Test
    fun matchesArm64AssetIgnoringChecksums() {
        val release = releaseWithAllAbis()
        val match = UpdateAssetMatcher.matchApk(release, arrayOf("arm64-v8a", "armeabi-v7a"))

        assertNotNull(match)
        assertEquals("arm64-v8a", match!!.abi)
        assertEquals("app-arm64-v8a-release.apk", match.name)
        assertEquals(8_134_757L, match.sizeBytes)
    }

    @Test
    fun matchesOlderArmv7AssetNameFor32BitDevices() {
        val release = releaseWithAllAbis()
        val match = UpdateAssetMatcher.matchApk(release, arrayOf("armeabi-v7a"))

        assertNotNull(match)
        assertEquals("armeabi-v7a", match!!.abi)
        assertEquals("Flambo-1.7.4-armv7.apk", match.name)
    }

    @Test
    fun fallsBackToUniversalOrOnlyApk() {
        val universal = releaseWithAllAbis().copy(
            assets = listOf(asset("Flambo-1.7.4-universal.apk", 45_996_783L))
        )
        val universalMatch = UpdateAssetMatcher.matchApk(universal, arrayOf("arm64-v8a"))
        assertNotNull(universalMatch)
        assertEquals("universal", universalMatch!!.abi)

        val onlyApk = releaseWithAllAbis().copy(assets = listOf(asset("app-release.apk", 25_615_113L)))
        val onlyMatch = UpdateAssetMatcher.matchApk(onlyApk, arrayOf("riscv64"))
        assertNotNull(onlyMatch)
        assertEquals("universal", onlyMatch!!.abi)
    }

    @Test
    fun returnsNullWhenNoApkAssetExists() {
        val release = releaseWithAllAbis().copy(
            assets = listOf(asset("app-arm64-v8a-release.apk.sha256", 122L))
        )
        assertNull(UpdateAssetMatcher.matchApk(release, arrayOf("arm64-v8a")))
    }

    @Test
    fun reportsPrimaryAbiLabel() {
        assertEquals(
            "arm64-v8a",
            UpdateAssetMatcher.primaryAbi(arrayOf("arm64-v8a", "armeabi-v7a"))
        )
        assertEquals(
            "armeabi-v7a",
            UpdateAssetMatcher.primaryAbi(arrayOf("armeabi-v7a"))
        )
        assertNull(UpdateAssetMatcher.primaryAbi(arrayOf("x86_64")))
    }

    private fun asset(name: String, size: Long) = ReleaseAsset(
        name = name,
        browserDownloadUrl = "https://example.com/$name",
        size = size,
    )

    private fun releaseWithAllAbis() = GitHubRelease(
        tagName = "v2.0.3",
        body = "Release notes",
        htmlUrl = "https://github.com/MoHamed-B-M/flambo/releases/tag/v2.0.3",
        assets = listOf(
            asset("app-arm64-v8a-release.apk", 8_134_757L),
            asset("app-arm64-v8a-release.apk.sha256", 122L),
            asset("Flambo-1.7.4-armv7.apk", 31_233_906L),
            asset("Flambo-1.7.4-universal.apk", 45_996_783L),
        ),
    )
}
