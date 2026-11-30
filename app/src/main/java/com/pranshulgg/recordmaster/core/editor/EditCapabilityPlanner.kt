package com.pranshulgg.recordmaster.core.editor

import com.pranshulgg.recordmaster.core.domain.RecordingFormat
import kotlin.math.ceil

/**
 * Decides whether an edit session can be rendered and exported. The UI must
 * surface every returned error; nothing here silently switches format.
 */
object EditCapabilityPlanner {

    fun plan(session: EditSession, sdkInt: Int): List<String> {
        val errors = mutableListOf<String>()

        if (session.sources.isEmpty() || session.clips.isEmpty()) {
            errors += "There is no audio to edit."
        }

        session.sources.forEach { source ->
            if (source.sampleRate <= 0) errors += "${source.displayName}: invalid sample rate."
            if (source.channels !in 1..2) {
                errors += "${source.displayName}: only mono and stereo sources are supported."
            }
            if (!source.file.exists()) errors += "${source.displayName}: file is missing."
        }

        val sourceIds = session.sources.map { it.id }.toSet()
        session.clips.forEach { clip ->
            if (clip.sourceId !in sourceIds) {
                errors += "Clip ${clip.id} references an unavailable source."
            }
            val source = session.sources.firstOrNull { it.id == clip.sourceId }
            if (source != null) {
                val consumed = ceil(clip.durationMs.toDouble() * clip.speed).toLong()
                if (clip.sourceInMs + consumed > source.durationMs) {
                    errors += "Clip ${clip.id} extends past ${source.displayName}."
                }
            }
        }

        if (session.output.format.minSdk > sdkInt) {
            errors += "${session.output.format.label} requires Android ${session.output.format.minSdkLabel}."
        }

        if (session.coverArtPath != null && !supportsCoverArt(session.output.format)) {
            errors += "Cover art is not supported in ${session.output.format.label} output."
        }

        return errors
    }

    /** Explicit support matrix. Unlisted containers intentionally hard-fail. */
    fun supportsCoverArt(format: RecordingFormat): Boolean = when (format) {
        RecordingFormat.M4A_AAC,
        RecordingFormat.FLAC -> true
        RecordingFormat.WAV_PCM,
        RecordingFormat.OGG_OPUS,
        RecordingFormat.OGG_VORBIS -> false
    }
}
