package com.pranshulgg.recordmaster.core.editor

import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import com.pranshulgg.recordmaster.core.audio.WavAudio
import java.io.File

/**
 * Decodes a staged audio file into the canonical 16-bit PCM WAV used by the
 * editor. Unsupported PCM layouts hard-fail; nothing is silently converted.
 */
object AudioDecoder {

    data class Result(
        val sampleRate: Int,
        val channels: Int,
        val durationMs: Long
    )

    private const val TIMEOUT_US = 100_000L
    private const val MAX_STALLS = 100
    private const val COPY_BUFFER_SIZE = 64 * 1024
    private const val HEADER_SIZE = 44

    fun decode(source: File, target: File): Result? {
        if (!source.exists()) return null
        val extractor = try {
            MediaExtractor().apply { setDataSource(source.absolutePath) }
        } catch (_: Exception) {
            return null
        }

        val track = (0 until extractor.trackCount).firstOrNull { index ->
            extractor.getTrackFormat(index).getString(MediaFormat.KEY_MIME)
                ?.startsWith("audio/") == true
        } ?: run {
            extractor.release()
            return null
        }

        val format = extractor.getTrackFormat(track)
        val mime = format.getString(MediaFormat.KEY_MIME) ?: run {
            extractor.release()
            return null
        }
        val sampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
        val channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
        val pcmEncoding = if (format.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
            format.getInteger(MediaFormat.KEY_PCM_ENCODING)
        } else {
            AudioFormat.ENCODING_PCM_16BIT
        }

        if (sampleRate <= 0 || channels !in 1..2 || pcmEncoding != AudioFormat.ENCODING_PCM_16BIT) {
            extractor.release()
            return null
        }

        val decoder = try {
            MediaCodec.createDecoderByType(mime)
        } catch (_: Exception) {
            extractor.release()
            return null
        }

        var dataBytes = 0L
        try {
            extractor.selectTrack(track)
            decoder.configure(format, null, null, 0)
            decoder.start()

            if (target.exists() && !target.delete()) return null
            target.parentFile?.mkdirs()
            val info = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            var stalls = 0

            target.outputStream().use { output ->
                output.write(ByteArray(HEADER_SIZE))

                while (!outputDone && stalls < MAX_STALLS) {
                    var submitted = false
                    var wroteOutput = false

                    if (!inputDone) {
                        val inputIndex = decoder.dequeueInputBuffer(TIMEOUT_US)
                        if (inputIndex >= 0) {
                            val input = decoder.getInputBuffer(inputIndex)
                                ?: throw IllegalStateException("No decoder input buffer")
                            input.clear()
                            val size = extractor.readSampleData(input, 0)
                            if (size < 0) {
                                decoder.queueInputBuffer(
                                    inputIndex, 0, 0, 0L,
                                    MediaCodec.BUFFER_FLAG_END_OF_STREAM
                                )
                                inputDone = true
                            } else {
                                decoder.queueInputBuffer(
                                    inputIndex, 0, size, extractor.sampleTime, 0
                                )
                                extractor.advance()
                            }
                            submitted = true
                        }
                    }

                    while (!outputDone) {
                        when (val outputIndex = decoder.dequeueOutputBuffer(info, TIMEOUT_US)) {
                            MediaCodec.INFO_TRY_AGAIN_LATER -> break
                            MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                                val out = decoder.outputFormat
                                if (out.getInteger(MediaFormat.KEY_SAMPLE_RATE) != sampleRate ||
                                    out.getInteger(MediaFormat.KEY_CHANNEL_COUNT) != channels
                                ) throw IllegalStateException("Decoder changed audio format")
                                wroteOutput = true
                            }

                            MediaCodec.INFO_OUTPUT_BUFFERS_CHANGED -> wroteOutput = true

                            else -> {
                                if (outputIndex < 0) break
                                if (info.size > 0) {
                                    val buffer = decoder.getOutputBuffer(outputIndex)
                                        ?: throw IllegalStateException("No decoder output buffer")
                                    buffer.position(info.offset)
                                    buffer.limit(info.offset + info.size)
                                    val bytes = ByteArray(minOf(info.size, COPY_BUFFER_SIZE))
                                    var remaining = info.size
                                    while (remaining > 0) {
                                        val count = minOf(remaining, bytes.size)
                                        buffer.get(bytes, 0, count)
                                        output.write(bytes, 0, count)
                                        dataBytes += count
                                        remaining -= count
                                    }
                                    wroteOutput = true
                                }
                                val endOfStream =
                                    info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                                decoder.releaseOutputBuffer(outputIndex, false)
                                if (endOfStream) outputDone = true
                            }
                        }
                    }

                    stalls = if (submitted || wroteOutput) 0 else stalls + 1
                }
            }

            if (!outputDone || dataBytes <= 0L) {
                runCatching { target.delete() }
                return null
            }

            WavAudio.writeHeader(target, dataBytes, sampleRate, channels)
            val durationMs = dataBytes * 1_000L / (sampleRate * channels * 2L)
            return Result(sampleRate, channels, durationMs)
        } catch (_: Exception) {
            runCatching { target.delete() }
            return null
        } finally {
            runCatching { decoder.stop() }
            runCatching { decoder.release() }
            extractor.release()
        }
    }
}
