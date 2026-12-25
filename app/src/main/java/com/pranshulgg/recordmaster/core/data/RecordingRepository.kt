package com.pranshulgg.recordmaster.core.data

import android.content.ContentUris
import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import android.webkit.MimeTypeMap
import androidx.annotation.RequiresApi
import androidx.documentfile.provider.DocumentFile
import com.pranshulgg.recordmaster.core.metadata.MetadataHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Room-backed index over RecordMaster's real file tree.
 *
 * The file system remains the physical truth: folders and `garbage/` keep
 * their existing meaning, and the database caches metadata plus feature state.
 * A sync only adds/repairs rows; it never renames, moves or deletes user files.
 */
class RecordingRepository(
    private val dao: RecordingDao,
    private val dirProvider: () -> File,
    private val garbageDirProvider: () -> File,
    private val appContext: Context,
    /** SAF tree URI of the user's selected folder (used for shared storage on Android 11+). */
    private val safFolderUriProvider: (() -> String)? = null
) {
    fun observeRecordings(): Flow<List<Recording>> = dao.observeAll()
    fun observeTrash(): Flow<List<Recording>> = dao.observeTrash()
    fun observeById(id: Long): Flow<Recording?> = dao.observeById(id)

    fun observeWithBookmarks(id: Long): Flow<RecordingWithBookmarks?> = dao.observeWithBookmarks(id)
    fun observeBookmarks(recordingId: Long): Flow<List<Bookmark>> = dao.observeBookmarks(recordingId)

    suspend fun getBookmarks(recordingId: Long): List<Bookmark> = dao.getBookmarks(recordingId)

    suspend fun addBookmark(
        recordingId: Long,
        timestampMs: Long,
        note: String? = null
    ): Bookmark {
        val bookmark = Bookmark(
            recordingId = recordingId,
            timestampMs = timestampMs.coerceAtLeast(0L),
            note = note?.takeIf { it.isNotBlank() }
        )
        val id = dao.insertBookmark(bookmark)
        return bookmark.copy(id = id)
    }

    suspend fun deleteBookmark(bookmark: Bookmark) = dao.deleteBookmark(bookmark)

    suspend fun deleteBookmarks(recordingId: Long) = dao.deleteBookmarks(recordingId)

    suspend fun getById(id: Long): Recording? = dao.getById(id)
    suspend fun getByPath(path: String): Recording? = dao.getByPath(path)
    fun observeByPath(path: String): Flow<Recording?> = dao.observeByPath(path)

    fun search(query: String): Flow<List<Recording>> =
        if (query.isBlank()) observeRecordings() else dao.search(query)

    suspend fun insert(recording: Recording): Long = dao.insert(recording)

    suspend fun update(recording: Recording) = withContext(Dispatchers.IO) {
        dao.update(recording)
        runCatching { MetadataHelper.writeTags(recording) }
    }

    /**
     * Renames the row and the physical file together, preserving the existing
     * extension. Passing a name that already includes the extension is fine.
     */
    suspend fun rename(id: Long, newTitle: String): Boolean = withContext(Dispatchers.IO) {
        val rec = getById(id) ?: return@withContext false
        val trimmed = newTitle.trim()
        if (trimmed.isEmpty()) return@withContext false

        if (AudioFileStore.isContentUri(rec.filePath)) {
            dao.update(rec.copy(title = trimmed))
            return@withContext true
        }

        val src = File(rec.filePath)
        val ext = src.extension
        val inputBase = if (ext.isNotBlank() && trimmed.endsWith(".$ext", ignoreCase = true)) {
            trimmed.dropLast(ext.length + 1)
        } else {
            trimmed
        }
        val safeBase = sanitizeFileName(inputBase)

        var finalPath = rec.filePath
        var renamed = false
        if (src.exists()) {
            val target = uniqueFile(src.parentFile ?: recordingsDir(), safeBase, ext)
            if (target.absolutePath != src.absolutePath) {
                if (!moveTo(src, target)) return@withContext false
                finalPath = target.absolutePath
                renamed = true
            }
        }

        var enhanced = rec.enhancedPath
        if (renamed && enhanced.isNotBlank() && !AudioFileStore.isContentUri(enhanced)) {
            val enhancedFile = File(enhanced)
            if (enhancedFile.exists()) {
                val target = uniqueFile(
                    enhancedFile.parentFile ?: recordingsDir(),
                    safeBase + ENHANCED_SUFFIX,
                    enhancedFile.extension
                )
                if (moveTo(enhancedFile, target)) enhanced = target.absolutePath
            }
        }

        val updated = rec.copy(title = safeBase, filePath = finalPath, enhancedPath = enhanced)
        dao.update(updated)
        runCatching { MetadataHelper.writeTags(updated) }
        true
    }

    suspend fun toggleFavorite(id: Long): Boolean = withContext(Dispatchers.IO) {
        val rec = getById(id) ?: return@withContext false
        val newFavorite = !rec.isFavorite
        val updatedRec = rec.copy(isFavorite = newFavorite)
        val targetDir = when {
            newFavorite -> favoritesDir()
            updatedRec.tagList.isNotEmpty() -> tagsDir()
            else -> recordingsDir()
        }
        val moved = moveRecordingFilesTo(updatedRec, targetDir)
        dao.update(moved)
        newFavorite
    }

    /** Moves the recording (and its enhanced copy) into `garbage/`. */
    suspend fun softDelete(id: Long): Boolean = withContext(Dispatchers.IO) {
        val rec = getById(id) ?: return@withContext false
        val garbage = garbageDir()
        var path = rec.filePath

        if (!AudioFileStore.isContentUri(path) && !isInside(path, garbage)) {
            val src = File(path)
            if (src.exists()) {
                val target = uniqueFile(garbage, src.nameWithoutExtension, src.extension)
                if (!moveTo(src, target)) return@withContext false
                path = target.absolutePath
            }
        }

        var enhanced = rec.enhancedPath
        if (enhanced.isNotBlank() && !AudioFileStore.isContentUri(enhanced) && !isInside(enhanced, garbage)) {
            val src = File(enhanced)
            if (src.exists()) {
                val target = uniqueFile(garbage, src.nameWithoutExtension, src.extension)
                if (moveTo(src, target)) enhanced = target.absolutePath
            }
        }

        dao.update(
            rec.copy(
                filePath = path,
                enhancedPath = enhanced,
                isTrashed = true,
                trashedAt = System.currentTimeMillis()
            )
        )
        true
    }

    suspend fun softDeleteAll(ids: Collection<Long>) {
        for (id in ids) softDelete(id)
    }

    /** Moves a trashed recording back to the library root and clears its flags. */
    suspend fun restore(id: Long, targetDir: File? = null): Boolean = withContext(Dispatchers.IO) {
        val rec = getById(id) ?: return@withContext false
        val target = targetDir ?: recordingsDir()
        target.mkdirs()
        val garbage = garbageDir()
        var path = rec.filePath

        if (!AudioFileStore.isContentUri(path) && isInside(path, garbage)) {
            val src = File(path)
            if (src.exists()) {
                val dest = uniqueFile(target, src.nameWithoutExtension, src.extension)
                if (!moveTo(src, dest)) return@withContext false
                path = dest.absolutePath
            }
        }

        var enhanced = rec.enhancedPath
        if (enhanced.isNotBlank() && !AudioFileStore.isContentUri(enhanced) && isInside(enhanced, garbage)) {
            val src = File(enhanced)
            if (src.exists()) {
                val dest = uniqueFile(target, src.nameWithoutExtension, src.extension)
                if (moveTo(src, dest)) enhanced = dest.absolutePath
            }
        }

        dao.update(rec.copy(filePath = path, enhancedPath = enhanced, isTrashed = false, trashedAt = null))
        true
    }

    suspend fun moveToDirectory(ids: Collection<Long>, targetDir: File): Int =
        withContext(Dispatchers.IO) {
            targetDir.mkdirs()
            var moved = 0
            for (id in ids) {
                val rec = getById(id) ?: continue
                if (AudioFileStore.isContentUri(rec.filePath)) continue
                val src = File(rec.filePath)
                if (!src.exists()) continue
                if (src.parentFile?.absolutePath == targetDir.absolutePath) continue

                val dest = uniqueFile(targetDir, src.nameWithoutExtension, src.extension)
                if (!moveTo(src, dest)) continue

                var enhanced = rec.enhancedPath
                if (enhanced.isNotBlank() && !AudioFileStore.isContentUri(enhanced)) {
                    val enhancedFile = File(enhanced)
                    if (enhancedFile.exists()) {
                        val enhancedDest = uniqueFile(
                            targetDir,
                            enhancedFile.nameWithoutExtension,
                            enhancedFile.extension
                        )
                        if (moveTo(enhancedFile, enhancedDest)) enhanced = enhancedDest.absolutePath
                    }
                }

                dao.update(rec.copy(filePath = dest.absolutePath, enhancedPath = enhanced))
                moved++
            }
            moved
        }

    suspend fun addTagToAll(ids: Collection<Long>, tag: String): Int {
        val clean = tag.trim().trim(',')
        if (clean.isEmpty()) return 0
        var tagged = 0
        for (id in ids) {
            val rec = getById(id) ?: continue
            if (clean !in rec.tagList) {
                dao.update(rec.copy(tags = (rec.tagList + clean).joinToString(",")))
            }
            tagged++
        }
        return tagged
    }

    /** Removes a tag from every active recording; returns affected ids for undo. */
    suspend fun removeTagFromAll(tag: String): Set<Long> {
        val clean = tag.trim().trim(',')
        if (clean.isEmpty()) return emptySet()
        val touched = mutableSetOf<Long>()
        for (rec in observeRecordings().first()) {
            if (clean in rec.tagList) {
                dao.update(rec.copy(tags = (rec.tagList - clean).joinToString(",")))
                touched += rec.id
            }
        }
        return touched
    }

    suspend fun updateTags(id: Long, tags: List<String>) = withContext(Dispatchers.IO) {
        val rec = getById(id) ?: return@withContext
        val cleanTags = tags.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        val updatedRec = rec.copy(tags = cleanTags.joinToString(","))
        val targetDir = when {
            cleanTags.isNotEmpty() -> tagsDir()
            updatedRec.isFavorite -> favoritesDir()
            else -> recordingsDir()
        }
        val moved = moveRecordingFilesTo(updatedRec, targetDir)
        dao.update(moved)
    }

    suspend fun saveTranscript(id: Long, transcript: String) {
        dao.updateTranscript(id, transcript.trim())
    }

    suspend fun clearTranscript(id: Long) {
        dao.updateTranscript(id, "")
    }

    suspend fun saveEnhanced(id: Long, path: String) {
        dao.updateEnhancedPath(id, path)
    }

    /**
     * Makes the cleaned copy the primary recording (used when "Keep original"
     * is off). Moves the cleaned file into the "Cleaned audio" folder, deletes
     * the old file and clears [Recording.enhancedPath].
     */
    suspend fun replaceWithEnhanced(id: Long): Boolean = withContext(Dispatchers.IO) {
        val rec = getById(id) ?: return@withContext false
        val enhanced = rec.enhancedPath
        if (enhanced.isBlank() || AudioFileStore.isContentUri(enhanced)) {
            return@withContext false
        }
        val enhancedFile = File(enhanced)
        if (!enhancedFile.exists()) return@withContext false

        val originalFile = if (AudioFileStore.isContentUri(rec.filePath)) null else File(rec.filePath)
        val base = originalFile?.nameWithoutExtension
            ?: enhancedFile.nameWithoutExtension.removeSuffix(ENHANCED_SUFFIX)
        val target = uniqueFile(cleanedAudioDir(), base, enhancedFile.extension)
        if (target.absolutePath != enhancedFile.absolutePath && !moveTo(enhancedFile, target)) {
            return@withContext false
        }
        if (originalFile != null && originalFile.absolutePath != target.absolutePath) {
            deleteAudio(originalFile.absolutePath)
        }
        val updated = rec.copy(
            filePath = target.absolutePath,
            enhancedPath = "",
            title = base,
            fileSize = target.length().takeIf { it > 0 } ?: rec.fileSize,
            durationMs = readDuration(target.absolutePath).takeIf { it > 0 } ?: rec.durationMs,
            duration = readDuration(target.absolutePath).takeIf { it > 0 } ?: rec.duration
        )
        dao.update(updated)
        runCatching { MetadataHelper.writeTags(updated) }
        true
    }

    suspend fun clearEnhanced(id: Long) = withContext(Dispatchers.IO) {
        getById(id)?.let { deleteAudio(it.enhancedPath) }
        dao.updateEnhancedPath(id, "")
    }

    suspend fun deletePermanently(id: Long) = withContext(Dispatchers.IO) {
        val rec = getById(id) ?: return@withContext
        deleteAudio(rec.filePath)
        deleteAudio(rec.enhancedPath)
        dao.deletePermanently(id)
    }

    suspend fun emptyTrash() = withContext(Dispatchers.IO) {
        for (rec in dao.getTrash()) {
            deleteAudio(rec.filePath)
            deleteAudio(rec.enhancedPath)
            dao.deletePermanently(rec.id)
        }
    }

    /** Opt-in only (D3): default behaviour keeps garbage until the user deletes it. */
    suspend fun purgeOldTrash(days: Int = 7) = withContext(Dispatchers.IO) {
        val cutoff = System.currentTimeMillis() - days * 24L * 60 * 60 * 1000
        val old = dao.getTrash().filter { (it.trashedAt ?: 0L) < cutoff }
        for (rec in old) {
            deleteAudio(rec.filePath)
            deleteAudio(rec.enhancedPath)
        }
        dao.purgeOldTrash(cutoff)
    }

    suspend fun activeTitles(): List<String> = dao.activeTitles()

    /** IDs whose audio file is gone from disk or SAF. */
    suspend fun findMissingIds(recordings: List<Recording>): Set<Long> =
        withContext(Dispatchers.IO) {
            recordings
                .filter { it.filePath.isNotBlank() && !AudioFileStore.exists(appContext, it.filePath) }
                .map { it.id }
                .toSet()
        }

    /** Bumped after every storage sync so missing-file flags recompute. */
    val storageTick = MutableStateFlow(0)

    /**
     * Indexes existing files and adopts files added outside the app.
     *
     * - Recurses into user folders (excluding `garbage/`) and indexes new files.
     * - Indexes `garbage/` contents as trashed rows.
     * - Repairs trash flags for rows whose file moved in or out of `garbage/`.
     * - Never renames, moves, deletes or re-titles an existing file.
     */
    suspend fun syncExternalFiles(): Int = withContext(Dispatchers.IO) {
        runCatching {
            val root = recordingsDir()
            val garbage = garbageDir()
            val known = knownPaths()
            val treeUri = runCatching { safFolderUriProvider?.invoke() }.getOrNull().orEmpty()
            val canScanFilesystem = StorageAccess.canScanFilesystem(appContext, root)
            val hasAudioPermission = StorageAccess.hasAudioReadPermission(appContext)
            Log.i(TAG, "syncExternalFiles start root=${root.absolutePath} exists=${root.exists()} isDir=${root.isDirectory} canRead=${root.canRead()} filesystemScan=$canScanFilesystem audioPermission=$hasAudioPermission garbage=${garbage.absolutePath} safTreeUri=${if (treeUri.isBlank()) "<none>" else treeUri} knownRows=${known.size}")
            var added = 0

            // A selected SAF tree is the authoritative view of the folder on
            // Android 11+; scanning the same files by File path as well would
            // create duplicate rows with different identifiers.
            if (treeUri.isBlank()) {
                val candidates = mutableListOf<Pair<File, Boolean>>()
                if (canScanFilesystem) {
                    collectAudioFiles(root, trashed = false, out = candidates)
                }
                collectAudioFiles(garbage, trashed = true, out = candidates)
                Log.i(TAG, "syncExternalFiles filesystem candidates=${candidates.size} root=${root.absolutePath} filesystemScan=$canScanFilesystem")

                for ((file, trashed) in candidates) {
                    val ext = file.extension.lowercase()
                    val mime = guessMimeType(file.name)
                    val filePath = stablePath(file.absolutePath)
                    val reason = when {
                        !isSupportedAudio(file.name, mime) -> "skip:unsupported-extension"
                        file.name.startsWith(TEMP_PREFIX) -> "skip:temp-prefix"
                        file.nameWithoutExtension.endsWith(ENHANCED_SUFFIX) -> "skip:enhanced-copy"
                        !known.add(filePath) -> "skip:already-known"
                        else -> null
                    }
                    if (reason != null) {
                        Log.d(TAG, "file name=${file.name} ext=$ext mime=$mime size=${file.length()} trashed=$trashed path=$filePath -> $reason")
                        continue
                    }
                    val imported = runCatching { insertForeignFile(file, filePath, trashed) }
                        .onFailure { Log.w(TAG, "file import failed name=${file.name} path=$filePath", it) }
                        .getOrDefault(false)
                    Log.i(TAG, "file name=${file.name} ext=$ext mime=$mime size=${file.length()} trashed=$trashed path=$filePath -> ${if (imported) "imported" else "insert-failed-or-duplicate"}")
                    if (imported) added++
                }

                // On Android 11+ shared storage cannot be listed with File;
                // MediaStore (with READ_MEDIA_AUDIO) covers the default folder.
                if (!canScanFilesystem && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    if (hasAudioPermission) {
                        val mediaAdded = scanMediaStoreUnder(root, known)
                        Log.i(TAG, "syncExternalFiles MediaStore scan added=$mediaAdded root=${root.absolutePath}")
                        added += mediaAdded
                    } else {
                        Log.w(TAG, "syncExternalFiles shared storage skipped: missing ${StorageAccess.audioReadPermission()}")
                    }
                }
            } else {
                Log.i(TAG, "syncExternalFiles filesystem scan skipped: SAF tree selected uri=$treeUri")
            }

            // Index the picked SAF tree through DocumentFile; required for SD
            // cards and shared folders on Android 11+, and keeps content URIs
            // playable without direct filesystem access.
            if (treeUri.isNotBlank()) {
                val safAdded = syncSafTreeInternal(treeUri, known)
                Log.i(TAG, "syncExternalFiles SAF scan added=$safAdded uri=$treeUri")
                added += safAdded
            } else {
                Log.i(TAG, "syncExternalFiles SAF scan skipped (no SAF tree URI)")
            }

            for (rec in dao.getAll()) {
                if (AudioFileStore.isContentUri(rec.filePath)) continue
                val file = File(rec.filePath)
                val insideGarbage = isInside(rec.filePath, garbage)
                var updated = rec

                if (insideGarbage && !rec.isTrashed) {
                    updated = updated.copy(
                        isTrashed = true,
                        trashedAt = rec.trashedAt
                            ?: file.lastModified().takeIf { it > 0 }
                            ?: System.currentTimeMillis()
                    )
                } else if (!insideGarbage && rec.isTrashed && file.exists()) {
                    updated = updated.copy(isTrashed = false, trashedAt = null)
                }

                if (file.exists()) {
                    val actualSize = file.length().takeIf { it > 0 } ?: 0L
                    val actualDuration = if (updated.durationMs <= 0L || updated.duration <= 0L) {
                        readDuration(updated.filePath)
                    } else {
                        0L
                    }
                    val resolvedDuration = when {
                        actualDuration > 0L -> actualDuration
                        updated.durationMs > 0L -> updated.durationMs
                        updated.duration > 0L -> updated.duration
                        else -> 0L
                    }
                    if (updated.fileSize != actualSize ||
                        updated.durationMs != resolvedDuration ||
                        updated.duration != resolvedDuration
                    ) {
                        updated = updated.copy(
                            fileSize = actualSize,
                            durationMs = resolvedDuration,
                            duration = resolvedDuration
                        )
                    }
                }

                if (updated != rec) {
                    dao.update(updated)
                }
            }

            storageTick.value++
            Log.i(TAG, "syncExternalFiles done added=$added totalKnownAfter=${(dao.getAllPaths()+dao.getAllEnhancedPaths()).toSet().size}")
            added
        }.onFailure { Log.e(TAG, "syncExternalFiles failed", it) }.getOrDefault(0)
    }

    /**
     * Scans a user-selected SAF tree and imports supported audio files that
     * are not already indexed by filePath URI. Existing rows are never renamed
     * or replaced.
     */
    suspend fun syncSafTreeUri(treeUriString: String): Int = withContext(Dispatchers.IO) {
        runCatching {
            if (treeUriString.isBlank()) return@runCatching 0
            val known = knownPaths()
            val added = syncSafTreeInternal(treeUriString, known)
            if (added > 0) storageTick.value++
            added
        }.getOrDefault(0)
    }

    private suspend fun syncSafTreeInternal(treeUriString: String, known: MutableSet<String>): Int {
        val treeUri = Uri.parse(treeUriString)
        val tree = DocumentFile.fromTreeUri(appContext, treeUri)
        val canRead = runCatching {
            appContext.contentResolver.persistedUriPermissions.any { it.uri == treeUri && it.isReadPermission }
        }.getOrDefault(false)
        val canWrite = runCatching {
            appContext.contentResolver.persistedUriPermissions.any { it.uri == treeUri && it.isWritePermission }
        }.getOrDefault(false)
        Log.i(TAG, "SAF scan start uri=$treeUriString treeExists=${tree?.exists() == true} treeName=${tree?.name} persistedRead=$canRead persistedWrite=$canWrite")
        if (tree == null) {
            Log.w(TAG, "SAF scan: DocumentFile.fromTreeUri returned null for $treeUriString")
            return 0
        }
        var added = 0
        var seen = 0

        suspend fun walk(doc: DocumentFile, trashed: Boolean) {
            if (doc.isDirectory) {
                val name = doc.name.orEmpty()
                if (!trashed && (name == GARBAGE_DIR_NAME || name.startsWith("."))) {
                    Log.d(TAG, "SAF skip dir name=$name uri=${doc.uri}")
                    return
                }
                val children = runCatching { doc.listFiles() }
                    .onFailure { Log.w(TAG, "SAF listFiles failed dir=${doc.name} uri=${doc.uri}", it) }
                    .getOrDefault(emptyArray())
                Log.d(TAG, "SAF enter dir name=$name children=${children.size} uri=${doc.uri}")
                for (child in children) {
                    val childTrashed = trashed || (child.isDirectory && child.name == GARBAGE_DIR_NAME)
                    walk(child, childTrashed)
                }
                return
            }
            if (!doc.isFile) {
                Log.d(TAG, "SAF skip non-file name=${doc.name} uri=${doc.uri}")
                return
            }
            val name = doc.name ?: "(unnamed)"
            val ext = name.substringAfterLast('.', "").lowercase()
            val mime = (doc.type ?: guessMimeType(name)).ifBlank { guessMimeType(name) }
            val size = runCatching { doc.length() }.getOrDefault(-1L)
            val path = doc.uri.toString()
            seen++
            val reason = when {
                !isSupportedAudio(name, mime) -> "skip:unsupported-extension"
                name.startsWith(TEMP_PREFIX) -> "skip:temp-prefix"
                name.substringBeforeLast('.', name).endsWith(ENHANCED_SUFFIX) -> "skip:enhanced-copy"
                !known.add(path) -> "skip:already-known"
                else -> null
            }
            if (reason != null) {
                Log.d(TAG, "SAF file name=$name ext=$ext mime=$mime size=$size trashed=$trashed uri=$path -> $reason")
                return
            }
            val imported = runCatching { insertForeignDocument(doc, path, trashed) }
                .onFailure { Log.w(TAG, "SAF import failed name=$name uri=$path", it) }
                .getOrDefault(false)
            Log.i(TAG, "SAF file name=$name ext=$ext mime=$mime size=$size trashed=$trashed uri=$path -> ${if (imported) "imported" else "insert-failed-or-duplicate"}")
            if (imported) added++
        }

        val roots = runCatching { tree.listFiles() }
            .onFailure { Log.w(TAG, "SAF root listFiles failed uri=$treeUriString", it) }
            .getOrDefault(emptyArray())
        Log.i(TAG, "SAF root children=${roots.size} uri=$treeUriString")
        for (child in roots) {
            val trashed = child.isDirectory && child.name == GARBAGE_DIR_NAME
            walk(child, trashed)
        }
        Log.i(TAG, "SAF scan done uri=$treeUriString seenFiles=$seen added=$added")
        return added
    }

    private suspend fun insertForeignDocument(doc: DocumentFile, path: String, trashed: Boolean): Boolean {
        val name = doc.name ?: "Recording"
        val modified = runCatching { doc.lastModified() }.getOrDefault(0L).takeIf { it > 0 } ?: System.currentTimeMillis()
        val size = runCatching { doc.length() }.getOrDefault(0L).takeIf { it > 0 } ?: 0L
        val durationMs = readDurationWithFallback(name, path, size, modified)
        val title = name.substringBeforeLast('.', name).ifBlank { "Recording" }
        val row = Recording(
            title = title,
            filePath = path,
            durationMs = durationMs,
            createdAt = modified,
            isTrashed = trashed,
            trashedAt = if (trashed) modified else null,
            quality = "HIGH",
            fileSize = size,
            duration = durationMs
        )
        return runCatching {
            dao.insertIfAbsent(row) > 0L
        }.onFailure { Log.w(TAG, "insertForeignDocument failed name=$name path=$path mime=${doc.type}", it) }.getOrDefault(false)
    }

    /**
     * MediaStore fallback for shared folders on Android 11+ where plain File
     * listing is blocked. Returns playable content URIs, never File paths.
     */
    @RequiresApi(Build.VERSION_CODES.Q)
    private suspend fun scanMediaStoreUnder(root: File, known: MutableSet<String>): Int {
        val externalRoot = runCatching { Environment.getExternalStorageDirectory().absolutePath }
            .getOrDefault("")
        val rel = root.absolutePath.removePrefix(externalRoot)
            .trimStart(File.separatorChar, '/')
            .replace(File.separatorChar, '/')
        val relPrefix = if (rel.isBlank()) "" else "$rel/"
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media._DISPLAY_NAME,
            MediaStore.Audio.Media.MIME_TYPE,
            MediaStore.Audio.Media.SIZE,
            MediaStore.Audio.Media.DATE_MODIFIED,
        )
        val selection = if (relPrefix.isBlank()) null else "${MediaStore.Audio.Media.RELATIVE_PATH} LIKE ?"
        val selectionArgs = if (relPrefix.isBlank()) null else arrayOf("$relPrefix%")
        val cursor = runCatching {
            appContext.contentResolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                projection,
                selection,
                selectionArgs,
                null,
            )
        }.onFailure { Log.w(TAG, "MediaStore query failed root=${root.absolutePath}", it) }
            .getOrNull() ?: return 0

        var added = 0
        cursor.use { rows ->
            val idCol = rows.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val nameCol = rows.getColumnIndex(MediaStore.Audio.Media._DISPLAY_NAME)
            val mimeCol = rows.getColumnIndex(MediaStore.Audio.Media.MIME_TYPE)
            val sizeCol = rows.getColumnIndex(MediaStore.Audio.Media.SIZE)
            val dateCol = rows.getColumnIndex(MediaStore.Audio.Media.DATE_MODIFIED)
            while (rows.moveToNext()) {
                val name = if (nameCol >= 0) rows.getString(nameCol).orEmpty() else ""
                val ext = name.substringAfterLast('.', "").lowercase()
                val mime = if (mimeCol >= 0) rows.getString(mimeCol) else null
                val size = if (sizeCol >= 0) rows.getLong(sizeCol) else 0L
                val modifiedSec = if (dateCol >= 0) rows.getLong(dateCol) else 0L
                val uri = ContentUris.withAppendedId(
                    MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                    rows.getLong(idCol),
                )
                val path = uri.toString()
                val reason = when {
                    name.isBlank() -> "skip:no-name"
                    !isSupportedAudio(name, mime) -> "skip:unsupported-extension"
                    name.startsWith(TEMP_PREFIX) -> "skip:temp-prefix"
                    name.substringBeforeLast('.', name).endsWith(ENHANCED_SUFFIX) -> "skip:enhanced-copy"
                    !known.add(path) -> "skip:already-known"
                    else -> null
                }
                if (reason != null) {
                    Log.d(TAG, "MediaStore file name=$name ext=$ext mime=$mime size=$size uri=$path -> $reason")
                    continue
                }
                val imported = runCatching {
                    val createdAt = modifiedSec.takeIf { it > 0 }?.let { it * 1000L }
                        ?: System.currentTimeMillis()
                    val durationMs = readDurationWithFallback(
                        name, path, size.coerceAtLeast(0L), createdAt
                    )
                    val title = name.substringBeforeLast('.', name).ifBlank { "Recording" }
                    dao.insertIfAbsent(
                        Recording(
                            title = title,
                            filePath = path,
                            durationMs = durationMs,
                            createdAt = createdAt,
                            isTrashed = false,
                            quality = "HIGH",
                            fileSize = size.coerceAtLeast(0L),
                            duration = durationMs,
                        )
                    ) > 0L
                }.onFailure { Log.w(TAG, "MediaStore import failed name=$name uri=$path", it) }
                    .getOrDefault(false)
                Log.i(TAG, "MediaStore file name=$name ext=$ext mime=$mime size=$size uri=$path -> ${if (imported) "imported" else "insert-failed-or-duplicate"}")
                if (imported) added++
            }
        }
        return added
    }

    private fun collectAudioFiles(dir: File, trashed: Boolean, out: MutableList<Pair<File, Boolean>>) {
        val children = dir.listFiles() ?: return
        for (file in children) {
            if (file.isDirectory) {
                if (!trashed && (file.name == GARBAGE_DIR_NAME || file.name.startsWith("."))) continue
                collectAudioFiles(file, trashed, out)
            } else if (file.isFile) {
                out += file to trashed
            }
        }
    }

    private suspend fun insertForeignFile(file: File, path: String, trashed: Boolean): Boolean {
        val modified = file.lastModified().takeIf { it > 0 } ?: System.currentTimeMillis()
        val size = file.length().takeIf { it > 0 } ?: 0L
        val durationMs = readDurationWithFallback(file.name, path, size, modified)
        return runCatching {
            dao.insertIfAbsent(
                Recording(
                    title = file.nameWithoutExtension.ifBlank { "Recording" },
                    filePath = path,
                    durationMs = durationMs,
                    createdAt = modified,
                    isTrashed = trashed,
                    trashedAt = if (trashed) modified else null,
                    quality = "HIGH",
                    fileSize = size,
                    duration = durationMs
                )
            ) > 0L
        }.getOrDefault(false)
    }

    /**
     * Stable identifier for a filesystem path: canonical path when the file
     * can be resolved, otherwise the absolute path. Content URIs are already
     * stable and are kept verbatim.
     */
    private fun stablePath(path: String): String =
        if (path.isBlank() || AudioFileStore.isContentUri(path)) {
            path
        } else {
            runCatching { File(path).canonicalPath }.getOrDefault(File(path).absolutePath)
        }

    /** All indexed identifiers normalized for canonical-path / content-URI dedup. */
    private suspend fun knownPaths(): MutableSet<String> =
        (dao.getAllPaths() + dao.getAllEnhancedPaths())
            .mapTo(mutableSetOf()) { stablePath(it) }

    /**
     * Reads duration when MediaMetadataRetriever can decode the file; when it
     * cannot, the file is still imported using DocumentFile/File metadata
     * (name without extension, size, lastModified) instead of being skipped.
     */
    private fun readDurationWithFallback(
        name: String,
        path: String,
        size: Long,
        modified: Long
    ): Long {
        val durationMs = readDuration(path)
        if (durationMs <= 0L) {
            Log.i(
                TAG,
                "metadata fallback name=$name size=$size lastModified=$modified " +
                    "title=${name.substringBeforeLast('.', name)} (duration unavailable)"
            )
        }
        return durationMs
    }

    /**
     * Accepts any supported audio file regardless of Flambo naming convention
     * or DB history. DocumentFile/MediaStore may report a generic MIME type for
     * valid `.m4a` files, so MIME is considered in addition to the extension.
     */
    private fun isSupportedAudio(name: String, mime: String? = null): Boolean {
        val ext = name.substringAfterLast('.', "").lowercase()
        val normalizedMime = mime?.trim()?.lowercase().orEmpty()
        return ext in AUDIO_EXTENSIONS ||
            normalizedMime.startsWith("audio/") ||
            normalizedMime == "application/ogg" ||
            (ext == "m4a" && normalizedMime == "video/mp4")
    }

    private fun readDuration(path: String): Long {
        val retriever = MediaMetadataRetriever()
        return try {
            if (AudioFileStore.isContentUri(path)) {
                retriever.setDataSource(appContext, Uri.parse(path))
            } else {
                retriever.setDataSource(path)
            }
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 0L
        } catch (e: Exception) {
            Log.w(TAG, "readDuration failed path=$path", e)
            0L
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun guessMimeType(name: String): String {
        val ext = name.substringAfterLast('.', "").lowercase()
        val fromMap = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext).orEmpty()
        if (fromMap.isNotBlank()) return fromMap
        return when (ext) {
            "m4a" -> "audio/mp4"
            "aac" -> "audio/aac"
            "mp3" -> "audio/mpeg"
            "wav" -> "audio/wav"
            "ogg", "opus" -> "audio/ogg"
            "flac" -> "audio/flac"
            "amr" -> "audio/amr"
            "3gp" -> "audio/3gpp"
            else -> ""
        }
    }

    private fun deleteAudio(path: String) {
        if (path.isBlank()) return
        runCatching { AudioFileStore.delete(appContext, path) }
    }

    private fun moveTo(src: File, dest: File): Boolean = try {
        if (src.renameTo(dest)) {
            true
        } else {
            src.copyTo(dest, overwrite = true)
            src.delete()
            true
        }
    } catch (_: Exception) {
        false
    }

    private fun uniqueFile(dir: File, baseName: String, ext: String): File {
        val safeExt = if (ext.isBlank()) "" else ".$ext"
        var candidate = File(dir, baseName + safeExt)
        if (!candidate.exists()) return candidate
        var index = 2
        while (File(dir, "$baseName ($index)$safeExt").exists()) index++
        return File(dir, "$baseName ($index)$safeExt")
    }

    private fun sanitizeFileName(name: String): String =
        name.replace(Regex("[/\\\\:*?\"<>|]"), "_").trim().take(80).ifBlank { "Recording" }

    private fun isInside(path: String, dir: File): Boolean {
        val dirPath = runCatching { dir.canonicalPath }.getOrElse { dir.absolutePath }
        val filePath = runCatching { File(path).canonicalPath }.getOrElse { path }
        return filePath == dirPath || filePath.startsWith(dirPath + File.separator)
    }

    /** Public helpers used by the UI and the recorder. */
    fun recordingsDir(): File = dirProvider()
    fun garbageDir(): File = garbageDirProvider()
    fun tempChunksDir(): File = File(appContext.filesDir, TEMP_CHUNKS_DIR_NAME).apply { mkdirs() }
    fun cleanedAudioDir(): File = File(recordingsDir(), CLEANED_AUDIO_DIR_NAME).apply { mkdirs() }
    fun favoritesDir(): File = File(recordingsDir(), FAVORITES_DIR_NAME).apply { mkdirs() }
    fun tagsDir(): File = File(recordingsDir(), TAGS_DIR_NAME).apply { mkdirs() }

    private fun moveRecordingFilesTo(rec: Recording, targetDir: File): Recording {
        if (AudioFileStore.isContentUri(rec.filePath)) return rec
        val src = File(rec.filePath)
        if (!src.exists()) return rec

        val dest = uniqueFile(targetDir, src.nameWithoutExtension, src.extension)
        if (dest.absolutePath == src.absolutePath) return rec
        if (!moveTo(src, dest)) return rec

        val path = dest.absolutePath
        var enhanced = rec.enhancedPath
        if (enhanced.isNotBlank() && !AudioFileStore.isContentUri(enhanced)) {
            val eSrc = File(enhanced)
            val keepInCleanedDir = runCatching {
                eSrc.parentFile?.canonicalPath == cleanedAudioDir().canonicalPath
            }.getOrDefault(false)
            if (eSrc.exists() && !keepInCleanedDir && eSrc.parentFile?.absolutePath != targetDir.absolutePath) {
                val eDest = uniqueFile(targetDir, eSrc.nameWithoutExtension, eSrc.extension)
                if (moveTo(eSrc, eDest)) enhanced = eDest.absolutePath
            }
        }
        return rec.copy(filePath = path, enhancedPath = enhanced)
    }

    companion object {
        private const val TAG = "FolderScan"
        const val GARBAGE_DIR_NAME = "garbage"
        const val TEMP_CHUNKS_DIR_NAME = ".tmp_chunks"
        const val TEMP_PREFIX = "REC_"
        const val ENHANCED_SUFFIX = "_enhanced"
        const val CLEANED_AUDIO_DIR_NAME = "Cleaned audio"
        const val FAVORITES_DIR_NAME = "Favorites"
        const val TAGS_DIR_NAME = "Tags"

        private val AUDIO_EXTENSIONS = setOf(
            "m4a", "wav", "mp3", "ogg", "opus", "aac", "flac", "3gp", "amr"
        )
    }
}
