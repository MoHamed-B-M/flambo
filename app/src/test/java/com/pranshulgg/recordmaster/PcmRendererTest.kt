package com.pranshulgg.recordmaster

import com.pranshulgg.recordmaster.core.audio.WavAudio
import com.pranshulgg.recordmaster.core.audio.WavPcmReader
import com.pranshulgg.recordmaster.core.editor.EditSession
import com.pranshulgg.recordmaster.core.editor.EditSource
import com.pranshulgg.recordmaster.core.editor.EditTimeline
import com.pranshulgg.recordmaster.core.editor.PcmTimelineRenderer
import com.pranshulgg.recordmaster.core.editor.TimelineClip
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.FileOutputStream

/** Pure JVM checks for PCM timeline rendering. */
class PcmRendererTest {

    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private fun writeWav(
        name: String,
        sampleRate: Int,
        channels: Int,
        frames: ShortArray
    ): File {
        val file = temporaryFolder.newFile(name)
        file.writeBytes(ByteArray(44))
        FileOutputStream(file, true).use { output ->
            for (sample in frames) {
                val value = sample.toInt() and 0xFFFF
                output.write(value and 0xFF)
                output.write((value shr 8) and 0xFF)
            }
        }
        WavAudio.writeHeader(file, frames.size * 2L, sampleRate, channels)
        return file
    }

    private fun source(
        file: File,
        name: String,
        channels: Int,
        durationMs: Long
    ) = EditSource(
        id = name,
        displayName = file.name,
        file = file,
        sampleRate = 1_000,
        channels = channels,
        durationMs = durationMs
    )

    private fun session(
        source: EditSource,
        durationMs: Long,
        channels: Int = 1
    ): EditSession = EditSession(
        sources = listOf(source),
        clips = listOf(
            TimelineClip("c0", source.id, 0L, 0L, durationMs)
        ),
        output = com.pranshulgg.recordmaster.core.editor.ExportConfig(channels = channels)
    )

    private fun renderedFrames(file: File): ShortArray =
        WavPcmReader(file).use { reader ->
            val frames = ShortArray(16_384)
            val count = reader.readFrames(frames, frames.size)
            frames.copyOf(count)
        }

    @Test
    fun trimCutAndInsertProduceTheExpectedRenderedLength() {
        val firstFile = writeWav("first.wav", 1_000, 1, ShortArray(2_000) { it.toShort() })
        val secondFile = writeWav("second.wav", 1_000, 1, ShortArray(500) { 300.toShort() })
        val first = source(firstFile, "first", 1, 2_000L)
        val second = source(secondFile, "second", 1, 500L)
        var edit = session(first, 2_000L)
        edit = EditTimeline.trim(edit, "c0", 500L, 1_500L)
        edit = EditTimeline.cut(edit, 200L, 400L)

        edit = EditTimeline.insert(
            edit.copy(sources = edit.sources + second),
            atMs = 400L,
            sourceId = second.id,
            sourceInMs = 100L,
            sourceOutMs = 300L
        )

        val target = temporaryFolder.newFile("render.wav")
        PcmTimelineRenderer.render(edit, target)

        assertEquals(1_000L, EditTimeline.durationMs(edit))
        assertEquals(1_000, renderedFrames(target).size)
        val info = WavAudio.inspect(target)!!
        assertEquals(1_000, info.sampleRate)
        assertEquals(1, info.channels)
    }

    @Test
    fun stereoToMonoDownmixAveragesEachFrame() {
        val frames = ShortArray(200) { if (it % 2 == 0) 1_000.toShort() else (-1_000).toShort() }
        val source = source(writeWav("stereo.wav", 1_000, 2, frames), "stereo", 2, 100L)
        val target = temporaryFolder.newFile("mono.wav")

        PcmTimelineRenderer.render(session(source, 100L, channels = 1), target)

        val rendered = renderedFrames(target)
        assertEquals(100, rendered.size)
        assertTrue(rendered.take(8).all { it == 0.toShort() })
    }

    @Test
    fun masterGainIsAppliedWithSoftLimiting() {
        val source = source(
            writeWav("loud.wav", 1_000, 1, ShortArray(100) { 10_000.toShort() }),
            "loud",
            1,
            100L
        )
        val edit = EditTimeline.setMasterGain(session(source, 100L), 12f)
        val target = temporaryFolder.newFile("gained.wav")

        PcmTimelineRenderer.render(edit, target)

        val rendered = renderedFrames(target)
        assertEquals(100, rendered.size)
        assertTrue(rendered.all { it > 10_000.toShort() })
        assertTrue(rendered.all { it < Short.MAX_VALUE })
    }

    @Test
    fun speedChangeRendersTheShortenedTimelineDuration() {
        val source = source(
            writeWav("long.wav", 1_000, 1, ShortArray(2_000) { 500.toShort() }),
            "long",
            1,
            2_000L
        )
        val edit = EditTimeline.setSpeed(session(source, 2_000L), "c0", 2f)
        val target = temporaryFolder.newFile("fast.wav")

        PcmTimelineRenderer.render(edit, target)

        assertEquals(1_000L, EditTimeline.durationMs(edit))
        assertEquals(1_000, renderedFrames(target).size)
    }
}
