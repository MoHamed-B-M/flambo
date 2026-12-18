package com.pranshulgg.recordmaster.core.data

import android.content.Context
import android.util.Log
import org.json.JSONObject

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
        if (raw.isBlank()) return true
        return raw.split(',', ';', ' ', '\n', '\t')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .any { token ->
                token == "*" || token.equals("all", ignoreCase = true) || token == currentVersion
            }
    }

    fun shouldShow(currentVersion: String, lastSeenId: String): Boolean {
        if (!isEnabled) return false
        if (!matchesAppVersion(currentVersion)) return false
        return !showOnce || id != lastSeenId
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
            val announcement = if (announcementObject == null) {
                null
            } else {
                RemoteAnnouncement(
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
                ).takeIf { it.isEnabled }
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
        Log.w("RemoteConfigJson", "Could not read bundled remote config", error)
    }.getOrNull()
}
