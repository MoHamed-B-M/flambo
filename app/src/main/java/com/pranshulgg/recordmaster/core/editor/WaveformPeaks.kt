package com.pranshulgg.recordmaster.core.editor

import com.pranshulgg.recordmaster.core.audio.WavAudio
import com.pranshulgg.recordmaster.core.audio.WavPcmReader
import java.io.File
import kotlin.math.abs
import kotlin.math.max

/** Extracts display peaks from a canonical PCM WAV without using Android APIs. */
object WaveformPeaks {

    private const val CHUNK_FRAMES = 4_096

    fun fromWav(file: File, barCount: Int): FloatArray {
        require(barCount > 0) { "Bar count must be positive" }
        val info = WavAudio.inspect(file)
            ?: throw IllegalArgumentException("Not a complete 16-bit PCM WAV file")
        val totalFrames = info.dataBytes / (info.channels * 2L)
        if (totalFrames <= 0L) return FloatArray(barCount)

        val peaks = FloatArray(barCount)
        WavPcmReader(file).use { reader ->
            val buffer = ShortArray(CHUNK_FRAMES * info.channels)
            var framesRead = 0L
            var bar = 0
            while (bar < barCount && framesRead < totalFrames) {
                val targetFrame = minOf(totalFrames, (bar + 1L) * totalFrames / barCount)
                val wanted = (targetFrame - framesRead).toInt().coerceAtMost(CHUNK_FRAMES)
                if (wanted <= 0) {
                    bar++
                    continue
                }
                val read = reader.readFrames(buffer, wanted)
                if (read <= 0) {
                    bar++
                    continue
                }
                var peak = 0f
                for (index in 0 until read * info.channels) {
                    peak = max(peak, abs(buffer[index].toFloat() / 32_768f))
                }
                peaks[bar] = peak
                framesRead += read.toLong()
                if (framesRead >= targetFrame) bar++
            }
        }
        return peaks
    }
}
