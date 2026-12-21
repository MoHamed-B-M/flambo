package com.pranshulgg.recordmaster.core.updates

/** The release APK chosen for this device. */
data class MatchedAsset(
    val name: String,
    val url: String,
    val sizeBytes: Long,
    /** `arm64-v8a`, `armeabi-v7a`, or `universal`. */
    val abi: String,
)

/** Everything the update sheet needs once an update is available. */
data class AvailableUpdate(
    val currentVersion: String,
    val latestVersion: String,
    val releaseNotes: String,
    val htmlUrl: String,
    val asset: MatchedAsset,
    val isPrerelease: Boolean,
)

/** Result of a release lookup and version comparison. */
sealed interface UpdateCheckResult {
    data class Available(val update: AvailableUpdate) : UpdateCheckResult
    data object UpToDate : UpdateCheckResult
    data class Failed(val message: String) : UpdateCheckResult
}
