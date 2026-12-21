package com.pranshulgg.recordmaster.core.data

import android.content.Context
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** Logcat tag for the announcement gating decisions. */
private const val ANNOUNCEMENT_TAG = "RemoteAnnouncement"

/**
 * Optional announcement delivered by the cloudless remote config.
 *
 * An announcement with a blank [id], [title], or [message] is treated as
 * disabled, so the bundled asset can ship a template without showing a popup.
 */
data class RemoteAnnouncement(
    val id: String = "",
    val title: String = "",
    val message: String = "",
    val buttonText: String? = null,
    val actionUrl: String? = null,
    val showOnce: Boolean = true,
    val targetAppVersions: String? = null,
) {
    val isEnabled: Boolean
        get() = id.isNotBlank() && title.isNotBlank() && message.isNotBlank()

    fun matchesAppVersion(currentVersion: String): Boolean {
        val raw = targetAppVersions?.trim().orEmpty()
        if (raw.isBlank()) {
            RemoteConfigLogging.logVersionGate(
                tag = ANNOUNCEMENT_TAG,
                announcementId = id,
                currentVersion = currentVersion,
                rawTarget = raw,
                tokens = emptyList(),
                matchedToken = "*",
                result = true,
            )
            return true
        }
        val tokens = raw.split(',', ';', ' ', '\n', '\t')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        val matched = tokens.firstOrNull { token ->
            token == "*" || token.equals("all", ignoreCase = true) || token == currentVersion
        }
        val result = matched != null
        RemoteConfigLogging.logVersionGate(
            tag = ANNOUNCEMENT_TAG,
            announcementId = id,
            currentVersion = currentVersion,
            rawTarget = raw,
            tokens = tokens,
            matchedToken = matched,
            result = result,
        )
        return result
    }

    fun shouldShow(currentVersion: String, lastSeenId: String): Boolean {
        val enabled = isEnabled
        val versionMatches = enabled && matchesAppVersion(currentVersion)
        val result: Boolean
        val reason: String
        when {
            !enabled -> {
                result = false
                reason = "disabled: id/title/message must all be non-blank"
            }
            !versionMatches -> {
                result = false
                reason = "targetAppVersions does not match current version"
            }
            showOnce && id == lastSeenId -> {
                result = false
                reason = "showOnce and this id was already dismissed/seen"
            }
            else -> {
                result = true
                reason = "all gates passed"
            }
        }
        RemoteConfigLogging.logShowDecision(
            tag = ANNOUNCEMENT_TAG,
            announcementId = id,
            currentVersion = currentVersion,
            lastSeenId = lastSeenId,
            isEnabled = enabled,
            versionMatches = versionMatches,
            showOnce = showOnce,
            result = result,
            reason = reason,
        )
        return result
    }
}

/**
 * Cloudless remote configuration schema.
 *
 * [remoteControlEnabled] is the remote-side default only. The local DataStore
 * setting introduced later takes priority, so a user can always opt out even
 * if a future config advertises the feature as enabled.
 */
data class RemoteConfig(
    val configVersion: String = "0",
    val remoteControlEnabled: Boolean = false,
    val featureFlags: Map<String, Boolean> = emptyMap(),
    val announcement: RemoteAnnouncement? = null,
) {
    companion object {
        val DEFAULT: RemoteConfig = RemoteConfig()

        const val ASSET_NAME = "remote_config.json"
    }
}

enum class RemoteConfigSource(
    val id: String,
    val label: String,
    val url: String,
) {
    MAIN(
        id = "main",
        label = "Main (stable)",
        url = "https://raw.githubusercontent.com/MoHamed-B-M/flambo/main/app/src/main/assets/remote_config.json",
    ),
    TWO_DOT_ZERO(
        id = "2.0",
        label = "2.0 (beta)",
        url = "https://raw.githubusercontent.com/MoHamed-B-M/flambo/2.0/app/src/main/assets/remote_config.json",
    ),
    /** Reads the JSON shipped inside the app, so local edits can be tested. */
    BUNDLED(
        id = "bundled",
        label = "Bundled asset (local)",
        url = "app/src/main/assets/remote_config.json",
    );

    /** Source order used by the Settings toggle. */
    fun next(): RemoteConfigSource = when (this) {
        MAIN -> TWO_DOT_ZERO
        TWO_DOT_ZERO -> BUNDLED
        BUNDLED -> MAIN
    }

    companion object {
        val DEFAULT: RemoteConfigSource = MAIN

        fun fromId(id: String?): RemoteConfigSource =
            entries.firstOrNull { it.id == id } ?: DEFAULT
    }
}

/**
 * JSON serialization for [RemoteConfig]. Uses `org.json`, already available
 * on Android, so no new dependency is required.
 */
object RemoteConfigJson {

    fun fromJson(json: String?): RemoteConfig {
        if (json.isNullOrBlank()) return RemoteConfig.DEFAULT
        return runCatching {
            val root = JSONObject(json)

            val flags = root.optJSONObject("featureFlags") ?: JSONObject()
            val featureFlags = buildMap<String, Boolean> {
                val keys = flags.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    put(key, flags.optBoolean(key, false))
                }
            }

            val announcementObject = root.optJSONObject("announcement")
            if (announcementObject == null) {
                Log.d(
                    RemoteConfigJson.TAG,
                    "Announcement key check: JSON has no \"announcement\" object · " +
                        "topLevelKeys=${root.keys().asSequence().toList()}"
                )
            }
            val announcement = if (announcementObject == null) {
                null
            } else {
                val parsed = RemoteAnnouncement(
                    id = announcementObject.optString("id").orEmpty(),
                    title = announcementObject.optString("title").orEmpty(),
                    message = announcementObject.optString("message").orEmpty(),
                    buttonText = announcementObject.optString("buttonText")
                        .takeIf { it.isNotBlank() },
                    actionUrl = announcementObject.optString("actionUrl")
                        .takeIf { it.isNotBlank() },
                    showOnce = announcementObject.optBoolean("showOnce", true),
                    targetAppVersions = announcementObject.optString("targetAppVersions")
                        .takeIf { it.isNotBlank() },
                )
                if (!parsed.isEnabled) {
                    val actualKeys = announcementObject.keys().asSequence().toList()
                    RemoteConfigLogging.logAnnouncementKeys(
                        tag = ANNOUNCEMENT_TAG,
                        expectedKeys = listOf(
                            "id", "title", "message",
                            "buttonText", "actionUrl", "showOnce", "targetAppVersions"
                        ),
                        actualKeys = actualKeys,
                        blankFields = buildList {
                            if (parsed.id.isBlank()) add("id")
                            if (parsed.title.isBlank()) add("title")
                            if (parsed.message.isBlank()) add("message")
                        },
                    )
                    null
                } else {
                    parsed
                }
            }

            RemoteConfig(
                configVersion = root.optString("configVersion").ifBlank { "0" },
                remoteControlEnabled = root.optBoolean("remoteControlEnabled", false),
                featureFlags = featureFlags,
                announcement = announcement,
            )
        }.getOrDefault(RemoteConfig.DEFAULT)
    }

    fun toJson(config: RemoteConfig): String {
        val root = JSONObject().apply {
            put("configVersion", config.configVersion)
            put("remoteControlEnabled", config.remoteControlEnabled)
            put(
                "featureFlags",
                JSONObject().apply {
                    config.featureFlags.forEach { (key, value) -> put(key, value) }
                },
            )
        }

        config.announcement?.takeIf { it.isEnabled }?.let { announcement ->
            root.put(
                "announcement",
                JSONObject().apply {
                    put("id", announcement.id)
                    put("title", announcement.title)
                    put("message", announcement.message)
                    announcement.buttonText?.let { put("buttonText", it) }
                    announcement.actionUrl?.let { put("actionUrl", it) }
                    put("showOnce", announcement.showOnce)
                    announcement.targetAppVersions?.let { put("targetAppVersions", it) }
                },
            )
        }

        return root.toString()
    }

    /** Reads the bundled default config; malformed assets fall back to [RemoteConfig.DEFAULT]. */
    fun fromAsset(context: Context): RemoteConfig =
        fromAssetOrNull(context) ?: RemoteConfig.DEFAULT

    /**
     * Reads the bundled config, returning null when the asset is missing or
     * unreadable so callers can avoid applying/fetch-stamping on failure.
     */
    fun fromAssetOrNull(context: Context): RemoteConfig? = runCatching {
        context.assets.open(RemoteConfig.ASSET_NAME).bufferedReader().use { reader ->
            fromJson(reader.readText())
        }
    }.onFailure { error ->
        Log.w(TAG, "Could not read bundled remote config", error)
    }.getOrNull()

    /**
     * Loads config from the selected source. [RemoteConfigSource.BUNDLED] reads
     * the shipped asset; the other sources fetch from GitHub raw. Returns null
     * on a missing/unreadable payload so callers never stamp a fake fetch.
     */
    suspend fun fetchOrNull(
        context: Context,
        source: RemoteConfigSource,
    ): RemoteConfig? = withContext(Dispatchers.IO) {
        if (source == RemoteConfigSource.BUNDLED) {
            val parsed = fromAssetOrNull(context)
            if (parsed == null) {
                Log.w(TAG, "Could not fetch remote config from the bundled asset")
                return@withContext null
            }
            RemoteConfigLogging.logRawJson(TAG, "Fetched from bundled", RemoteConfig.ASSET_NAME)
            RemoteConfigLogging.logConfig(TAG, "Fetched from bundled", parsed)
            return@withContext parsed
        }
        runCatching {
            val connection = (URL(source.url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 10_000
                readTimeout = 10_000
                requestMethod = "GET"
                instanceFollowRedirects = true
                setRequestProperty("Accept", "application/json")
            }
            try {
                val code = connection.responseCode
                val stream = if (code in 200..299) connection.inputStream else connection.errorStream
                val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
                if (code !in 200..299) {
                    error("HTTP $code")
                }
                if (body.isBlank()) error("Empty response")
                // Validate JSON shape before mapping; malformed payloads should not stamp/apply.
                JSONObject(body)
                val parsed = fromJson(body)
                RemoteConfigLogging.logRawJson(TAG, "Fetched from ${source.id}", body)
                RemoteConfigLogging.logConfig(TAG, "Fetched from ${source.id}", parsed)
                parsed
            } finally {
                connection.disconnect()
            }
        }.onFailure { error ->
            Log.w(TAG, "Could not fetch remote config from ${source.id} (${source.url})", error)
        }.getOrNull()
    }

    private const val TAG = "RemoteConfigJson"
}
