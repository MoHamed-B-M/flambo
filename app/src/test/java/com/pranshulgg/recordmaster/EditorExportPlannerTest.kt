package com.pranshulgg.recordmaster

import com.pranshulgg.recordmaster.core.domain.RecordingFormat
import com.pranshulgg.recordmaster.core.editor.EditorExportPlanner
import com.pranshulgg.recordmaster.core.record.FinalAudioEncoding
import org.junit.Assert.assertEquals
import org.junit.Test

/** Pure JVM checks for export dispatch and output naming. */
class EditorExportPlannerTest {

    @Test
    fun everyFormatMapsToAnExplicitEncoder() {
        assertEquals(FinalAudioEncoding.AAC, EditorExportPlanner.finalEncoding(RecordingFormat.M4A_AAC))
        assertEquals(FinalAudioEncoding.NONE, EditorExportPlanner.finalEncoding(RecordingFormat.WAV_PCM))
        assertEquals(FinalAudioEncoding.OPUS, EditorExportPlanner.finalEncoding(RecordingFormat.OGG_OPUS))
        assertEquals(FinalAudioEncoding.FLAC, EditorExportPlanner.finalEncoding(RecordingFormat.FLAC))
        assertEquals(
            FinalAudioEncoding.VORBIS,
            EditorExportPlanner.finalEncoding(RecordingFormat.OGG_VORBIS)
        )
    }

    @Test
    fun outputNameReplacesTheOriginalExtension() {
        assertEquals("take.m4a", EditorExportPlanner.outputName("take.wav", RecordingFormat.M4A_AAC))
        assertEquals("edited_audio.flac", EditorExportPlanner.outputName("", RecordingFormat.FLAC))
    }
}
