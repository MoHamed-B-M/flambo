package com.pranshulgg.recordmaster.core.editor

import com.pranshulgg.recordmaster.core.audio.WavAudio
import com.pranshulgg.recordmaster.core.audio.WavPcmReader
import java.io.File
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.tanh

/**
 * Renders an [EditSession] into the canonical 16-bit PCM WAV used by the rest
 * of the app. Sources are read-only; every edit is applied during this render.
 */
object PcmTimelineRenderer {

    private const val HEADER_SIZE = 44
    private const val CHUNK_FRAMES = 4_096
    private const val MAX_RENDER_FRAMES = Int.MAX_VALUE / 2

    fun render(
        session: EditSession,
        target: File,
        onProgress: (Float) -> Unit = {}
    ) {
        val validated = EditTimeline.validate(session)
        val primary = validated.sources.firstOrNull()
            ?: throw IllegalArgumentException("Cannot render an empty edit session")
        val sampleRate = primary.sampleRate
        val outChannels = validated.output.channels
        val totalFrames = AudioFraming.msToFrames(EditTimeline.durationMs(validated), sampleRate)
        require(totalFrames in 1..MAX_RENDER_FRAMES.toLong()) { "Rendered timeline is too long" }
        require(validated.sources.all { it.sampleRate > 0 && it.channels in 1..2 }) {
            "Sources must be mono or stereo with a positive sample rate"
        }

        val sources = validated.sources.associateBy { it.id }
        target.parentFile?.mkdirs()

        var writtenFrames = 0L
        target.outputStream().use { output ->
            output.write(ByteArray(HEADER_SIZE))

            validated.clips.forEachIndexed { index, clip ->
                val source = sources[clip.sourceId]
                    ?: throw IllegalArgumentException(
                        "Clip ${clip.id} references missing source ${clip.sourceId}"
                    )
                val sourceFrames = AudioFraming.msToFrames(
                    clip.durationMs.toDouble() * clip.speed,
                    sampleRate
                )
                val targetFrames = minOf(
                    totalFrames - writtenFrames,
                    AudioFraming.msToFrames(clip.durationMs, sampleRate)
                ).toInt()

                val frames = WavPcmReader(source.file, sampleRate).use { reader ->
                    readSpan(reader, AudioFraming.msToFrames(clip.sourceInMs, sampleRate), sourceFrames, source.channels)
                }
                val stretched = TimeStretch.stretch(frames, source.channels, clip.speed, targetFrames)
                val converted = convertChannels(stretched, source.channels, outChannels)
                applyGain(converted, clip.gainDb + validated.output.masterGainDb)

                var offset = 0
                while (offset < converted.size) {
                    val samples = minOf(CHUNK_FRAMES * outChannels, converted.size - offset)
                    val bytes = ByteArray(samples * 2)
                    for (i in 0 until samples) {
                        val value = converted[offset + i].toInt() and 0xFFFF
                        bytes[i * 2] = (value and 0xFF).toByte()
                        bytes[i * 2 + 1] = ((value shr 8) and 0xFF).toByte()
                    }
                    output.write(bytes)
                    offset += samples
                }

                writtenFrames += targetFrames
                onProgress((index + 1).toFloat() / validated.clips.size)
            }
        }

        val dataBytes = writtenFrames * outChannels * 2L
        if (dataBytes > Int.MAX_VALUE.toLong()) {
            throw IllegalArgumentException("Rendered WAV exceeds the 2 GB RIFF limit")
        }
        WavAudio.writeHeader(target, dataBytes, sampleRate, outChannels)
    }

    private fun msToFrames(ms: Double, sampleRate: Int): Long =
        kotlin.math.ceil(ms * sampleRate / 1_000.0).toLong().coerceAtLeast(0L)

    private fun readSpan(
        reader: WavPcmReader,
        startFrame: Long,
        frameCount: Long,
        channels: Int
    ): ShortArray {
        require(frameCount <= MAX_RENDER_FRAMES) { "Source span is too long" }
        val skipBuffer = ShortArray(CHUNK_FRAMES * channels)
        var skipped = 0L
        while (skipped < startFrame) {
            val wanted = minOf(CHUNK_FRAMES.toLong(), startFrame - skipped).toInt()
            val read = reader.readFrames(skipBuffer, wanted)
            if (read == 0) break
            skipped += read.toLong()
        }

        val result = ShortArray(frameCount.toInt() * channels)
        val buffer = ShortArray(CHUNK_FRAMES * channels)
        var readFrames = 0L
        while (readFrames < frameCount) {
            val wanted = minOf(CHUNK_FRAMES.toLong(), frameCount - readFrames).toInt()
            val read = reader.readFrames(buffer, wanted)
            if (read == 0) break
            System.arraycopy(
                buffer,
                0,
                result,
                (readFrames * channels).toInt(),
                read * channels
            )
            readFrames += read.toLong()
        }
        return if (readFrames == frameCount) result
        else result.copyOf((readFrames * channels).toInt())
    }

    private fun convertChannels(
        frames: ShortArray,
        fromChannels: Int,
        toChannels: Int
    ): ShortArray {
        if (fromChannels == toChannels) return frames
        val frameCount = frames.size / fromChannels
        return when {
            fromChannels == 2 && toChannels == 1 -> ShortArray(frameCount) { frame ->
                ((frames[frame * 2].toInt() + frames[frame * 2 + 1].toInt()) / 2)
                    .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                    .toShort()
            }
            fromChannels == 1 && toChannels == 2 -> ShortArray(frameCount * 2) { index ->
                frames[index / 2]
            }
            else -> throw IllegalArgumentException(
                "Unsupported channel conversion $fromChannels -> $toChannels"
            )
        }
    }

    private fun applyGain(frames: ShortArray, gainDb: Float) {
        if (gainDb == 0f) return
        val linear = 10.0.pow(gainDb.toDouble() / 20.0).toFloat()
        for (index in frames.indices) {
            val scaled = (frames[index].toFloat() / 32_768f) * linear
            frames[index] = (softClip(scaled) * 32_767f)
                .roundToInt()
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                .toShort()
        }
    }

    /** Soft-knee limiter that keeps boosted samples below full scale. */
    private fun softClip(value: Float): Float = when {
        value > 0.8f -> 0.8f + 0.2f * tanh((value - 0.8f) / 0.2f)
        value < -0.8f -> -0.8f + 0.2f * tanh((value + 0.8f) / 0.2f)
        else -> value
    }
}
