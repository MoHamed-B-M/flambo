package com.pranshulgg.recordmaster.core.editor

import kotlin.math.ceil
import kotlin.math.floor

/** Pure JVM timeline operations. No PCM is modified until preview or export. */
object EditTimeline {

    fun durationMs(session: EditSession): Long = session.clips.sumOf { it.durationMs }

    /** Fails fast when a clip points past its source or at a missing source. */
    fun validate(session: EditSession): EditSession {
        val byId = session.sources.associateBy { it.id }
        for (clip in session.clips) {
            val source = byId[clip.sourceId]
                ?: throw IllegalArgumentException(
                    "Clip ${clip.id} references missing source ${clip.sourceId}"
                )
            if (clip.sourceInMs + sourceSpanMs(clip) > source.durationMs) {
                throw IllegalArgumentException(
                    "Clip ${clip.id} extends past the end of ${source.displayName}"
                )
            }
        }
        return session
    }

    /** Keeps clips chronological, contiguous, and free of zero-length fragments. */
    private fun normalize(session: EditSession): EditSession {
        var cursor = 0L
        val clips = session.clips
            .sortedBy { it.startMs }
            .filter { it.durationMs > 0L }
            .map { clip ->
                val adjusted = clip.copy(startMs = cursor)
                cursor += clip.durationMs
                adjusted
            }
        return session.copy(clips = clips)
    }

    /** Source milliseconds consumed by a timeline clip at its current speed. */
    private fun sourceSpanMs(clip: TimelineClip): Long =
        ceil(clip.durationMs.toDouble() * clip.speed).toLong().coerceAtLeast(1L)

    /** Cuts a timeline range out of a clip and returns the remaining piece. */
    private fun slice(clip: TimelineClip, fromMs: Long, toMs: Long): TimelineClip? {
        if (toMs <= fromMs) return null
        val offset = ceil((fromMs - clip.startMs).toDouble() * clip.speed).toLong()
        return clip.copy(
            startMs = fromMs,
            sourceInMs = clip.sourceInMs + offset,
            durationMs = toMs - fromMs
        )
    }

    private fun replaceClip(
        session: EditSession,
        clipId: String,
        replacements: List<TimelineClip>
    ): EditSession {
        val clips = mutableListOf<TimelineClip>()
        for (clip in session.clips) {
            if (clip.id == clipId) clips.addAll(replacements) else clips.add(clip)
        }
        return session.copy(clips = clips)
    }

    private fun uniqueId(existing: Collection<String>, base: String): String {
        if (base !in existing) return base
        var index = 2
        while ("${base}_$index" in existing) index++
        return "${base}_$index"
    }

    /** Changes a clip's visible boundaries without touching its source span rate. */
    fun trim(
        session: EditSession,
        clipId: String,
        newStartMs: Long,
        newEndMs: Long
    ): EditSession {
        val clip = session.clips.firstOrNull { it.id == clipId }
            ?: throw IllegalArgumentException("Unknown clip $clipId")
        require(newStartMs >= clip.startMs && newEndMs <= clip.endMs && newEndMs > newStartMs) {
            "Trim range must be inside ${clip.id}"
        }
        val offset = ceil((newStartMs - clip.startMs).toDouble() * clip.speed).toLong()
        val trimmed = clip.copy(
            sourceInMs = clip.sourceInMs + offset,
            durationMs = newEndMs - newStartMs
        )
        return validate(normalize(replaceClip(session, clipId, listOf(trimmed))))
    }

    /** Ripple delete: removes [startMs, endMs) and closes the gap. */
    fun cut(session: EditSession, startMs: Long, endMs: Long): EditSession {
        require(startMs >= 0L && endMs > startMs && endMs <= durationMs(session)) {
            "Cut range must be inside the timeline"
        }
        val result = mutableListOf<TimelineClip>()
        for (clip in session.clips.sortedBy { it.startMs }) {
            val clipStart = clip.startMs
            val clipEnd = clip.endMs
            if (clipEnd <= startMs || clipStart >= endMs) {
                result += clip
                continue
            }
            slice(clip, clipStart, minOf(clipEnd, startMs))?.let { result += it }
            slice(clip, maxOf(clipStart, endMs), clipEnd)?.let { right ->
                result += right.copy(
                    id = uniqueId(result.map { it.id }, "${clip.id}_r")
                )
            }
        }
        return validate(normalize(session.copy(clips = result)))
    }

    /** Splices a source span into the timeline, splitting a clip if needed. */
    fun insert(
        session: EditSession,
        atMs: Long,
        sourceId: String,
        sourceInMs: Long,
        sourceOutMs: Long
    ): EditSession {
        val base = normalize(session)
        require(atMs in 0L..durationMs(base)) { "Insert point must be inside the timeline" }
        val source = base.sources.firstOrNull { it.id == sourceId }
            ?: throw IllegalArgumentException("Unknown source $sourceId")
        require(sourceInMs >= 0L && sourceOutMs > sourceInMs && sourceOutMs <= source.durationMs) {
            "Insert range must be inside ${source.displayName}"
        }

        val newClip = TimelineClip(
            id = uniqueId(base.clips.map { it.id }, "clip_${sourceId}_${atMs}"),
            sourceId = sourceId,
            startMs = atMs,
            sourceInMs = sourceInMs,
            durationMs = sourceOutMs - sourceInMs
        )

        val result = mutableListOf<TimelineClip>()
        var inserted = false
        for (clip in base.clips) {
            if (!inserted && atMs <= clip.startMs) {
                result += newClip
                inserted = true
            }
            if (clip.startMs < atMs && atMs < clip.endMs) {
                val left = slice(clip, clip.startMs, atMs)!!
                val right = slice(clip, atMs, clip.endMs)!!.copy(
                    id = uniqueId(base.clips.map { it.id } + newClip.id, "${clip.id}_r")
                )
                result += left
                result += newClip
                result += right
                inserted = true
            } else {
                result += clip
            }
        }
        if (!inserted) result += newClip
        return validate(normalize(base.copy(clips = result)))
    }

    /** Concatenates another session's clips after this one, remapping sources. */
    fun append(session: EditSession, other: EditSession): EditSession {
        val base = normalize(session)
        val incoming = normalize(other)
        val existingIds = base.sources.map { it.id }.toSet()
        var prefix = "merged_"
        while (incoming.sources.any { prefix + it.id in existingIds }) prefix += "_"

        val sourceRemap = incoming.sources.associate { it.id to prefix + it.id }
        val sources = base.sources + incoming.sources.map { source ->
            source.copy(id = sourceRemap[source.id]!!)
        }

        val offset = durationMs(base)
        val usedClipIds = base.clips.map { it.id }.toMutableSet()
        val clips = incoming.clips.map { clip ->
            val sourceId = sourceRemap[clip.sourceId]
                ?: throw IllegalArgumentException(
                    "Clip ${clip.id} references missing source ${clip.sourceId}"
                )
            val id = uniqueId(usedClipIds, prefix + clip.id)
            usedClipIds += id
            clip.copy(
                id = id,
                sourceId = sourceId,
                startMs = offset + clip.startMs
            )
        }
        return validate(
            normalize(
                session.copy(
                    sources = sources,
                    clips = base.clips + clips
                )
            )
        )
    }

    /**
     * Changes playback speed while preserving the consumed source span.
     * The rendered timeline duration shrinks as speed increases.
     */
    fun setSpeed(session: EditSession, clipId: String, speed: Float): EditSession {
        require(speed.isFinite() && speed > 0f) { "Speed must be positive and finite" }
        val clip = session.clips.firstOrNull { it.id == clipId }
            ?: throw IllegalArgumentException("Unknown clip $clipId")
        val span = sourceSpanMs(clip)
        val duration = maxOf(1L, floor(span.toDouble() / speed).toLong())
        val updated = clip.copy(speed = speed, durationMs = duration)
        return validate(normalize(replaceClip(session, clipId, listOf(updated))))
    }

    fun setGain(session: EditSession, clipId: String, gainDb: Float): EditSession {
        require(gainDb.isFinite() && gainDb in -60f..24f) { "Gain must be between -60 and 24 dB" }
        require(session.clips.any { it.id == clipId }) { "Unknown clip $clipId" }
        return session.copy(
            clips = session.clips.map { clip ->
                if (clip.id == clipId) clip.copy(gainDb = gainDb) else clip
            }
        )
    }

    fun setMasterGain(session: EditSession, gainDb: Float): EditSession {
        require(gainDb.isFinite() && gainDb in -60f..24f) { "Gain must be between -60 and 24 dB" }
        return session.copy(output = session.output.copy(masterGainDb = gainDb))
    }
}
