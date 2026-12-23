package com.pranshulgg.recordmaster.core.updates

import com.pranshulgg.recordmaster.core.data.RemoteConfig

/** Release notes ready for display, including the effective rendering mode. */
data class ResolvedReleaseNotes(
    val mode: String,
    val text: String,
    val fromOverride: Boolean = false,
)

/**
 * Applies Remote Config release-notes controls in priority order:
 * 1. Per-version plain-text override (wins over everything else).
 * 2. Regex cleanup rules (applied to override or raw GitHub notes).
 * 3. Rendering mode (`raw`, `markdown`, or the default `clean_text`).
 *
 * Pure Kotlin so the resolution can be unit tested without Android dependencies.
 */
object ReleaseNotesResolver {

    fun resolve(
        rawNotes: String,
        versionTag: String,
        config: RemoteConfig,
    ): ResolvedReleaseNotes {
        val override = config.releaseNotesOverrides[versionTag]?.takeIf { it.isNotBlank() }
        if (override != null) {
            val cleaned = applyCleanupRules(override.trim(), config)
            return ResolvedReleaseNotes(
                mode = RemoteConfig.MODE_CLEAN_TEXT,
                text = ReleaseNotesFormatter.toViewMode(cleaned),
                fromOverride = true,
            )
        }

        val cleaned = applyCleanupRules(rawNotes, config).trim()
        return when (config.normalizedReleaseNotesMode) {
            RemoteConfig.MODE_RAW -> ResolvedReleaseNotes(RemoteConfig.MODE_RAW, cleaned)
            RemoteConfig.MODE_MARKDOWN -> ResolvedReleaseNotes(RemoteConfig.MODE_MARKDOWN, cleaned)
            else -> ResolvedReleaseNotes(
                mode = RemoteConfig.MODE_CLEAN_TEXT,
                text = ReleaseNotesFormatter.toViewMode(cleaned),
            )
        }
    }

    private fun applyCleanupRules(text: String, config: RemoteConfig): String =
        config.releaseNotesCleanupRules.fold(text) { current, rule -> rule.applyTo(current) }
}
