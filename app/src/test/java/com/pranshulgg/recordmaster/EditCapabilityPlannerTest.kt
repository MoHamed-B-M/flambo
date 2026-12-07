package com.pranshulgg.recordmaster

import com.pranshulgg.recordmaster.core.domain.RecordingFormat
import com.pranshulgg.recordmaster.core.editor.EditCapabilityPlanner
import com.pranshulgg.recordmaster.core.editor.EditSession
import com.pranshulgg.recordmaster.core.editor.EditSource
import com.pranshulgg.recordmaster.core.editor.TimelineClip
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** Pure JVM checks for the hard-fail export matrix. */
class EditCapabilityPlannerTest {

    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private fun session(format: RecordingFormat, coverArt: String? = null): EditSession {
        val file = temporaryFolder.newFile("source.wav")
        val source = EditSource("a", "source.wav", file, 48_000, 1, 1_000L)
        return EditSession(
            sources = listOf(source),
            clips = listOf(TimelineClip("c0", "a", 0L, 0L, 1_000L)),
            output = com.pranshulgg.recordmaster.core.editor.ExportConfig(format = format),
            coverArtPath = coverArt
        )
    }

    @Test
    fun validSessionHasNoErrors() {
        assertTrue(EditCapabilityPlanner.plan(session(RecordingFormat.M4A_AAC), 36).isEmpty())
    }

    @Test
    fun opusHardFailsBelowApi29() {
        val errors = EditCapabilityPlanner.plan(session(RecordingFormat.OGG_OPUS), 28)
        assertEquals(1, errors.size)
        assertTrue(errors.single().contains("Android 10"))
    }

    @Test
    fun unsupportedCoverArtHardFails() {
        val errors = EditCapabilityPlanner.plan(
            session(RecordingFormat.OGG_VORBIS, coverArt = "art.jpg"),
            36
        )
        assertEquals(1, errors.size)
        assertTrue(errors.single().contains("Cover art is not supported"))
    }

    @Test
    fun coverArtSupportIsExplicit() {
        assertTrue(EditCapabilityPlanner.supportsCoverArt(RecordingFormat.M4A_AAC))
        assertTrue(EditCapabilityPlanner.supportsCoverArt(RecordingFormat.FLAC))
        assertFalse(EditCapabilityPlanner.supportsCoverArt(RecordingFormat.WAV_PCM))
        assertFalse(EditCapabilityPlanner.supportsCoverArt(RecordingFormat.OGG_OPUS))
        assertFalse(EditCapabilityPlanner.supportsCoverArt(RecordingFormat.OGG_VORBIS))
    }

    @Test
    fun missingSourceFileAndOutOfRangeClipAreReported() {
        val file = File(temporaryFolder.root, "missing.wav")
        val source = EditSource("a", "missing.wav", file, 48_000, 1, 500L)
        val edit = EditSession(
            sources = listOf(source),
            clips = listOf(TimelineClip("c0", "a", 0L, 400L, 200L))
        )

        val errors = EditCapabilityPlanner.plan(edit, 36)

        assertTrue(errors.any { it.contains("file is missing") })
        assertTrue(errors.any { it.contains("extends past") })
    }
}
