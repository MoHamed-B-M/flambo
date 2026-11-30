package com.pranshulgg.recordmaster.core.editor

import com.pranshulgg.recordmaster.core.domain.RecordingFormat
import com.pranshulgg.recordmaster.core.record.FinalAudioEncoding

/** Maps editor export settings onto the app's existing final encoders. */
object EditorExportPlanner {

    fun finalEncoding(format: RecordingFormat): FinalAudioEncoding = when (format) {
        RecordingFormat.M4A_AAC -> FinalAudioEncoding.AAC
        RecordingFormat.WAV_PCM -> FinalAudioEncoding.NONE
        RecordingFormat.OGG_OPUS -> FinalAudioEncoding.OPUS
        RecordingFormat.FLAC -> FinalAudioEncoding.FLAC
        RecordingFormat.OGG_VORBIS -> FinalAudioEncoding.VORBIS
    }

    fun outputName(baseName: String, format: RecordingFormat): String {
        val stem = baseName.substringBeforeLast('.').ifBlank { "edited_audio" }
        return "$stem.${format.extension}"
    }
}
