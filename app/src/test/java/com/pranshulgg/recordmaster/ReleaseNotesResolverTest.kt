package com.pranshulgg.recordmaster

import com.pranshulgg.recordmaster.core.data.RemoteCleanupRule
import com.pranshulgg.recordmaster.core.data.RemoteConfig
import com.pranshulgg.recordmaster.core.updates.ReleaseNotesResolver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReleaseNotesResolverTest {

    private val raw = "# Flambo v2.1.0\n\n## New Features\n* **Clean notes**\n"
    private val trimmedRaw = raw.trim()

    @Test
    fun defaultModeProducesCleanViewText() {
        val resolved = ReleaseNotesResolver.resolve(raw, "v2.1.0", RemoteConfig.DEFAULT)
        assertEquals(RemoteConfig.MODE_CLEAN_TEXT, resolved.mode)
        assertFalse(resolved.fromOverride)
        assertEquals("New Features\n• Clean notes", resolved.text)
    }

    @Test
    fun rawAndMarkdownModesPreserveSource() {
        val rawConfig = RemoteConfig(releaseNotesMode = RemoteConfig.MODE_RAW)
        assertEquals(trimmedRaw, ReleaseNotesResolver.resolve(raw, "v2.1.0", rawConfig).text)

        val markdownConfig = RemoteConfig(releaseNotesMode = RemoteConfig.MODE_MARKDOWN)
        assertEquals(trimmedRaw, ReleaseNotesResolver.resolve(raw, "v2.1.0", markdownConfig).text)
    }

    @Test
    fun overrideWinsOverModeAndRawNotes() {
        val config = RemoteConfig(
            releaseNotesMode = RemoteConfig.MODE_RAW,
            releaseNotesOverrides = mapOf("v2.1.0" to "Handwritten notes for v2.1.0"),
        )
        val resolved = ReleaseNotesResolver.resolve(raw, "v2.1.0", config)
        assertTrue(resolved.fromOverride)
        assertEquals(RemoteConfig.MODE_CLEAN_TEXT, resolved.mode)
        assertEquals("Handwritten notes for v2.1.0", resolved.text)

        val other = ReleaseNotesResolver.resolve(raw, "v2.0.0", config)
        assertFalse(other.fromOverride)
        assertEquals(trimmedRaw, other.text)
    }

    @Test
    fun cleanupRulesApplyBeforeMode() {
        val config = RemoteConfig(
            releaseNotesMode = RemoteConfig.MODE_RAW,
            releaseNotesCleanupRules = listOf(
                RemoteCleanupRule(regex = "Issue #\\d+", replacement = "issue"),
            ),
        )
        assertEquals(
            "# Flambo v2.1.0\n\nSee issue",
            ReleaseNotesResolver.resolve("# Flambo v2.1.0\n\nSee Issue #42", "v2.1.0", config).text,
        )
    }
}
