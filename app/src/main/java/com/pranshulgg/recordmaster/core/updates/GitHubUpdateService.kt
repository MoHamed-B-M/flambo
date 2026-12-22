package com.pranshulgg.recordmaster.core.updates

import android.os.Build
import com.pranshulgg.recordmaster.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/**
 * Looks up Flambo releases on GitHub and decides whether a newer APK is
 * available for this device.
 *
 * Phase 2 only performs the lookup and comparison; downloading and installing
 * are handled by later phases.
 */
class GitHubUpdateService(
    private val client: OkHttpClient = DEFAULT_CLIENT,
    private val json: Json = DEFAULT_JSON,
) {

    suspend fun checkForUpdate(
        currentVersion: String = BuildConfig.VERSION_NAME,
        includePrereleases: Boolean = false,
        supportedAbis: Array<String> = Build.SUPPORTED_ABIS,
    ): UpdateCheckResult = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url(RELEASES_URL)
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "Flambo-Android")
            .header("X-GitHub-Api-Version", "2022-11-28")
            .build()

        try {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext UpdateCheckResult.Failed(
                        if (response.code == 429 || response.code >= 500) {
                            "GitHub is temporarily unavailable. Try again later."
                        } else {
                            "GitHub returned HTTP ${response.code}"
                        }
                    )
                }

                val body = response.body?.string().orEmpty()
                if (body.isBlank()) {
                    return@withContext UpdateCheckResult.Failed("GitHub returned an empty response")
                }

                val releases = try {
                    json.decodeFromString<List<GitHubRelease>>(body)
                } catch (_: Exception) {
                    return@withContext UpdateCheckResult.Failed("Could not read GitHub release data")
                }

                val candidates = releases.filter {
                    !it.draft && (includePrereleases || !it.prerelease)
                }
                val latest = candidates.maxWithOrNull(RELEASE_COMPARATOR)
                    ?: return@withContext UpdateCheckResult.Failed(
                        if (includePrereleases) "No releases found" else "No stable releases found"
                    )

                val asset = UpdateAssetMatcher.matchApk(latest, supportedAbis)
                    ?: return@withContext UpdateCheckResult.Failed(
                        "No compatible APK found in ${latest.tagName.ifBlank { "this release" }}"
                    )

                if (!SemanticVersion.isNewerThan(latest.tagName, currentVersion)) {
                    return@withContext UpdateCheckResult.UpToDate
                }

                UpdateCheckResult.Available(
                    AvailableUpdate(
                        currentVersion = currentVersion,
                        latestVersion = latest.tagName,
                        releaseNotes = latest.body?.trim().orEmpty(),
                        htmlUrl = latest.htmlUrl,
                        asset = asset,
                        isPrerelease = latest.prerelease,
                    )
                )
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            UpdateCheckResult.Failed(UpdateErrorMessages.friendlyCheckError(error))
        }
    }

    companion object {
        private const val REPO = "MoHamed-B-M/flambo"
        private const val RELEASES_URL = "https://api.github.com/repos/$REPO/releases"

        private val DEFAULT_JSON = Json {
            ignoreUnknownKeys = true
            coerceInputValues = true
        }

        private val DEFAULT_CLIENT: OkHttpClient by lazy {
            OkHttpClient.Builder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(20, TimeUnit.SECONDS)
                .build()
        }

        private val RELEASE_COMPARATOR = Comparator<GitHubRelease> { left, right ->
            val leftVersion = SemanticVersion.parse(left.tagName)
            val rightVersion = SemanticVersion.parse(right.tagName)
            when {
                leftVersion != null && rightVersion != null -> leftVersion.compareTo(rightVersion)
                leftVersion != null -> 1
                rightVersion != null -> -1
                else -> left.publishedAt.orEmpty().compareTo(right.publishedAt.orEmpty())
            }
        }
    }
}
