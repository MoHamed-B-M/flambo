package com.pranshulgg.recordmaster.core.editor

import com.pranshulgg.recordmaster.core.domain.RecordingFormat
import java.io.File

/** A decoded, read-only audio file available to an edit session. */
data class EditSource(
    val id: String,
    val displayName: String,
    val file: File,
    val sampleRate: Int,
    val channels: Int,
    val durationMs: Long
) {
    init {
        require(id.isNotBlank()) { "Source id must not be blank" }
        require(sampleRate > 0) { "Sample rate must be positive" }
        require(channels > 0) { "Channel count must be positive" }
        require(durationMs >= 0L) { "Source duration must not be negative" }
    }
}

/** One source span placed on the edit timeline. */
data class TimelineClip(
    val id: String,
    val sourceId: String,
    val startMs: Long,
    val sourceInMs: Long,
    val durationMs: Long,
    val speed: Float = 1f,
    val gainDb: Float = 0f
) {
    init {
        require(id.isNotBlank()) { "Clip id must not be blank" }
        require(sourceId.isNotBlank()) { "Clip source id must not be blank" }
        require(startMs >= 0L) { "Clip start must not be negative" }
        require(sourceInMs >= 0L) { "Clip source in-point must not be negative" }
        require(durationMs > 0L) { "Clip duration must be positive" }
        require(speed.isFinite() && speed > 0f) { "Speed must be a positive finite number" }
        require(gainDb.isFinite() && gainDb in -60f..24f) { "Gain must be between -60 and 24 dB" }
    }

    val endMs: Long get() = startMs + durationMs
}

/** Export settings. Defaults preserve Flambo's M4A/AAC, mono behavior. */
data class ExportConfig(
    val format: RecordingFormat = RecordingFormat.DEFAULT,
    val bitRate: Int = 128_000,
    val channels: Int = 1,
    val masterGainDb: Float = 0f
) {
    init {
        require(bitRate in 16_000..320_000) { "Bit rate must be between 16 and 320 kbps" }
        require(channels in 1..2) { "Export must be mono or stereo" }
        require(masterGainDb.isFinite() && masterGainDb in -60f..24f) {
            "Master gain must be between -60 and 24 dB"
        }
    }
}

/**
 * Immutable, non-destructive edit state. Sources are never modified; the
 * timeline describes how they are played and exported.
 */
data class EditSession(
    val sources: List<EditSource> = emptyList(),
    val clips: List<TimelineClip> = emptyList(),
    val output: ExportConfig = ExportConfig(),
    val coverArtPath: String? = null
) {
    init {
        require(sources.map { it.id }.toSet().size == sources.size) {
            "Source ids must be unique"
        }
    }
}
