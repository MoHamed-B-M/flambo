package com.pranshulgg.recordmaster

import com.pranshulgg.recordmaster.core.data.RemoteCleanupRule
import com.pranshulgg.recordmaster.core.data.RemoteConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RemoteConfigReleaseNotesTest {

    @Test
    fun releaseNotesModeDefaultsToCleanText() {
        assertEquals(RemoteConfig.MODE_CLEAN_TEXT, RemoteConfig.DEFAULT.normalizedReleaseNotesMode)
        assertEquals(RemoteConfig.MODE_CLEAN_TEXT, RemoteConfig.parseReleaseNotesMode(null))
        assertEquals(RemoteConfig.MODE_CLEAN_TEXT, RemoteConfig.parseReleaseNotesMode("  "))
        assertEquals(RemoteConfig.MODE_CLEAN_TEXT, RemoteConfig.parseReleaseNotesMode("unexpected"))
    }

    @Test
    fun releaseNotesModeAcceptsSupportedValuesCaseInsensitively() {
        assertEquals(RemoteConfig.MODE_CLEAN_TEXT, RemoteConfig.parseReleaseNotesMode(" CLEAN_TEXT "))
        assertEquals(RemoteConfig.MODE_RAW, RemoteConfig.parseReleaseNotesMode("RAW"))
        assertEquals(RemoteConfig.MODE_MARKDOWN, RemoteConfig.parseReleaseNotesMode("Markdown"))
    }

    @Test
    fun cleanupRuleAppliesRegexAndIgnoresInvalidPattern() {
        val rule = RemoteCleanupRule(regex = "Issue #\\d+", replacement = "issue")
        assertEquals("See issue for details.", rule.applyTo("See Issue #42 for details."))

        val invalid = RemoteCleanupRule(regex = "[unclosed", replacement = "")
        assertNull(invalid.compileOrNull())
        assertEquals("unchanged", invalid.applyTo("unchanged"))
    }
}
