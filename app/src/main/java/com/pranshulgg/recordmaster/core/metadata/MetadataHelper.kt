package com.pranshulgg.recordmaster.core.metadata

import com.pranshulgg.recordmaster.core.data.AudioFileStore
import com.pranshulgg.recordmaster.core.data.Recording
import org.jaudiotagger.audio.AudioFileIO
import org.jaudiotagger.tag.FieldKey
import org.jaudiotagger.tag.images.ArtworkFactory
import java.io.File
import java.util.logging.Level
import java.util.logging.Logger

/**
 * Writes user-editable metadata into the physical audio file. Text tags are
 * best-effort; editor cover art is explicit and hard-fails when unsupported.
 */
object MetadataHelper {

    init {
        runCatching {
            Logger.getLogger("org.jaudiotagger").level = Level.OFF
        }
    }

    fun writeTags(recording: Recording): Boolean {
        val path = recording.filePath
        if (path.isBlank() || AudioFileStore.isContentUri(path)) return false
        val file = File(path)
        if (!file.exists() || !file.isFile) return false

        return try {
            val audioFile = AudioFileIO.read(file)
            val tag = audioFile.tag ?: audioFile.createDefaultTag().also { audioFile.tag = it }

            val title = recording.customName.ifBlank { recording.title }.ifBlank { recording.displayTitle }
            if (title.isNotBlank()) {
                runCatching { tag.setField(FieldKey.TITLE, title) }
            } else {
                runCatching { tag.deleteField(FieldKey.TITLE) }
            }

            val artist = recording.authorName.trim()
            if (artist.isNotBlank()) {
                runCatching { tag.setField(FieldKey.ARTIST, artist) }
            } else {
                runCatching { tag.deleteField(FieldKey.ARTIST) }
            }

            audioFile.commit()
            true
        } catch (_: Throwable) {
            false
        }
    }

    /** Embeds a JPEG/PNG cover into formats that support artwork. Hard-fails. */
    fun writeCoverArt(file: File, imagePath: String): Boolean {
        if (imagePath.isBlank() || !file.exists() || !file.isFile) return false
        val image = File(imagePath)
        if (!image.exists() || !image.isFile || image.length() <= 0L) return false
        return try {
            val audioFile = AudioFileIO.read(file)
            val tag = audioFile.tag ?: audioFile.createDefaultTag().also { audioFile.tag = it }
            val artwork = ArtworkFactory.createArtworkFromFile(image)
            runCatching { tag.deleteArtworkField() }
            tag.setField(artwork)
            audioFile.commit()
            true
        } catch (_: Throwable) {
            false
        }
    }
}
