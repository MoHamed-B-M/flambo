package com.pranshulgg.recordmaster.core.updates

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** The subset of the GitHub Releases API response used by Flambo's updater. */
@Serializable
data class GitHubRelease(
    @SerialName("tag_name") val tagName: String = "",
    val body: String? = null,
    @SerialName("html_url") val htmlUrl: String = "",
    val prerelease: Boolean = false,
    val draft: Boolean = false,
    @SerialName("published_at") val publishedAt: String? = null,
    val assets: List<ReleaseAsset> = emptyList(),
)

/** A downloadable asset attached to a GitHub release. */
@Serializable
data class ReleaseAsset(
    val name: String = "",
    @SerialName("browser_download_url") val browserDownloadUrl: String = "",
    val size: Long = 0L,
)
