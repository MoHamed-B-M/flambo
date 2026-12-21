package com.pranshulgg.recordmaster.core.updates

/**
 * Chooses the APK asset that matches the device's primary ABI.
 *
 * Release assets use both the AGP split names (`arm64-v8a`, `armeabi-v7a`) and
 * the older short names (`arm64`, `armv7`), so both are accepted. Checksum
 * assets are ignored because they do not end in `.apk`.
 */
object UpdateAssetMatcher {

    private val ABI_ALIASES = linkedMapOf(
        "arm64-v8a" to listOf("arm64-v8a", "arm64", "aarch64"),
        "armeabi-v7a" to listOf("armeabi-v7a", "armv7", "armeabi"),
    )

    /** The canonical ABI label for the device's first supported ABI, if known. */
    fun primaryAbi(supportedAbis: Array<String>): String? {
        return supportedAbis.firstNotNullOfOrNull { abi ->
            ABI_ALIASES.keys.firstOrNull { it.equals(abi, ignoreCase = true) }
        }
    }

    fun matchApk(release: GitHubRelease, supportedAbis: Array<String>): MatchedAsset? {
        val apks = release.assets.filter {
            it.name.endsWith(".apk", ignoreCase = true) && it.browserDownloadUrl.isNotBlank()
        }

        for (abi in supportedAbis) {
            val entry = ABI_ALIASES.entries.firstOrNull {
                it.key.equals(abi, ignoreCase = true)
            } ?: continue
            for (alias in entry.value) {
                val asset = apks.firstOrNull { it.name.contains(alias, ignoreCase = true) }
                if (asset != null) {
                    return MatchedAsset(
                        name = asset.name,
                        url = asset.browserDownloadUrl,
                        sizeBytes = asset.size.coerceAtLeast(0L),
                        abi = entry.key,
                    )
                }
            }
        }

        // Graceful fallback: an explicitly universal APK, or the only APK.
        val universal = apks.firstOrNull { it.name.contains("universal", ignoreCase = true) }
            ?: apks.singleOrNull()
        return universal?.let {
            MatchedAsset(
                name = it.name,
                url = it.browserDownloadUrl,
                sizeBytes = it.size.coerceAtLeast(0L),
                abi = "universal",
            )
        }
    }
}
