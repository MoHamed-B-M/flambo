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
                "announcementPresent=${config.announcement != null}, " +
                "releaseNotesMode='${config.normalizedReleaseNotesMode}', " +
                "releaseNotesCleanupRules=${config.releaseNotesCleanupRules.size}, " +
                "releaseNotesOverrideVersions=${config.releaseNotesOverrides.keys}"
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

    /**
     * Logs the exact keys the JSON announcement object carried next to the
     * property names [RemoteAnnouncement] expects. A mismatch here (typo or
     * different casing) is the classic reason a valid-looking popup is dropped.
     */
    fun logAnnouncementKeys(
        tag: String,
        expectedKeys: List<String>,
        actualKeys: List<String>,
        blankFields: List<String>,
    ) {
        Log.d(
            tag,
            "Announcement key check: expected (case-sensitive) $expectedKeys · " +
                "found in JSON $actualKeys · " +
                "missingFromJson=${expectedKeys - actualKeys.toSet()} · " +
                "blankRequiredFields=$blankFields"
        )
    }

    /** Logs the version gate decision: current version, target, match result. */
    fun logVersionGate(
        tag: String,
        announcementId: String,
        currentVersion: String,
        rawTarget: String,
        tokens: List<String>,
        matchedToken: String?,
        result: Boolean,
    ) {
        Log.d(
            tag,
            "Version gate: announcementId='$announcementId' · " +
                "currentAppVersion='$currentVersion' · targetAppVersions='$rawTarget' · " +
                "parsedTokens=$tokens · matchedToken=${matchedToken ?: "<none>"} · " +
                "exactMatch=${tokens.any { it == currentVersion }} · result=$result"
        )
    }

    /** Logs the full showOnce/version/enabled decision for one announcement. */
    fun logShowDecision(
        tag: String,
        announcementId: String,
        currentVersion: String,
        lastSeenId: String,
        isEnabled: Boolean,
        versionMatches: Boolean,
        showOnce: Boolean,
        result: Boolean,
        reason: String,
    ) {
        Log.d(
            tag,
            "Announcement show decision: id='$announcementId' · appVersion='$currentVersion' · " +
                "isEnabled=$isEnabled · versionMatches=$versionMatches · showOnce=$showOnce · " +
                "storedLastSeenId='$lastSeenId' · idEqualsLastSeen=${announcementId == lastSeenId} · " +
                "result=$result · reason=$reason"
        )
    }

    /** Logs where the seen marker is written, so a premature stamp is visible. */
    fun logAnnouncementSeenStamped(tag: String, announcementId: String, trigger: String) {
        Log.d(
            tag,
            "Announcement seen marker written: id='$announcementId' · trigger=$trigger"
        )
    }

    private const val MAX_LOG_CHARS = 3_500
}