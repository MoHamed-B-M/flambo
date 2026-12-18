package com.pranshulgg.recordmaster.core.data

import android.util.Log

/**
 * Phase 1 diagnostics for the remote-config announcement flow.
 *
 * These logs exist to answer one question: when a remote config is fetched,
 * what exactly came back and what did the parser make of it. They are verbose
 * by design and are safe to keep, since they carry no personal data.
 */
internal object RemoteConfigLogging {

    /** Logcat drops messages above roughly 4k chars, so long payloads are cut. */
    fun logRawJson(tag: String, label: String, body: String) {
        val text =
            if (body.length <= MAX_LOG_CHARS) body
            else body.take(MAX_LOG_CHARS) + "…(+${body.length - MAX_LOG_CHARS} chars)"
        Log.d(tag, "$label raw JSON (${body.length} chars): $text")
        if (body.isBlank()) Log.d(tag, "$label raw JSON is blank/empty")
    }

    fun logConfig(tag: String, label: String, config: RemoteConfig) {
        Log.d(
            tag,
            "$label parsed config: configVersion='${config.configVersion}', " +
                "remoteControlEnabled=${config.remoteControlEnabled}, " +
                "featureFlags=${config.featureFlags}, " +
                "announcementPresent=${config.announcement != null}"
        )
        logAnnouncement(tag, label, config.announcement)
    }

    fun logAnnouncement(tag: String, label: String, announcement: RemoteAnnouncement?) {
        if (announcement == null) {
            Log.d(tag, "$label parsed announcement = null")
            return
        }
        Log.d(
            tag,
            "$label parsed announcement: id='${announcement.id}', " +
                "title='${announcement.title}', message='${announcement.message}', " +
                "buttonText='${announcement.buttonText}', actionUrl='${announcement.actionUrl}', " +
                "showOnce=${announcement.showOnce}, " +
                "targetAppVersions='${announcement.targetAppVersions}', " +
                "isEnabled=${announcement.isEnabled}"
        )
    }

    private const val MAX_LOG_CHARS = 3_500
}