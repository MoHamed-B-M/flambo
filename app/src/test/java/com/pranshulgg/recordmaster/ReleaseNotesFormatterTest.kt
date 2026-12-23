package com.pranshulgg.recordmaster

import com.pranshulgg.recordmaster.core.updates.ReleaseNotesFormatter
import org.junit.Assert.assertEquals
import org.junit.Test

class ReleaseNotesFormatterTest {

    @Test
    fun stripsHeadingsAndDuplicateTopTitle() {
        val raw = """
            # Flambo 2.1.0

            ## New Features
            ### In-App Updates

            Install directly from GitHub Releases.
        """.trimIndent()

        assertEquals(
            "New Features\n\nIn-App Updates\n\nInstall directly from GitHub Releases.",
            ReleaseNotesFormatter.toViewMode(raw),
        )
    }

    @Test
    fun convertsListMarkersAndRemovesEmphasis() {
        val raw = """
            * **Redesigned Onboarding:** A five-step setup flow.
            - __Faster Startup:* Loads in the `background`.
        """.trimIndent()

        assertEquals(
            "• Redesigned Onboarding: A five-step setup flow.\n• Faster Startup: Loads in the background.",
            ReleaseNotesFormatter.toViewMode(raw),
        )
    }

    @Test
    fun convertsLinksAndKeepsUrlsIntact() {
        val raw = "See [release_notes](https://github.com/MoHamed-B-M/flambo/releases/v2.1.0) for details."
        assertEquals(
            "See release_notes (https://github.com/MoHamed-B-M/flambo/releases/v2.1.0) for details.",
            ReleaseNotesFormatter.toViewMode(raw),
        )
    }

    @Test
    fun collapsesBlankLinesAndHandlesBlankInput() {
        val raw = "First paragraph.\n\n\n\n\nSecond paragraph."
        assertEquals("First paragraph.\n\nSecond paragraph.", ReleaseNotesFormatter.toViewMode(raw))
        assertEquals("", ReleaseNotesFormatter.toViewMode("   \n  "))
    }
}
