package com.pranshulgg.recordmaster.core.data

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.core.content.ContextCompat
import java.io.File

/**
 * Runtime storage access rules for scanning and persisting recordings.
 *
 * On Android 11+ (API 30+) shared storage is governed by scoped storage: plain
 * `File` listing of `/storage/emulated/0/Recorder` is blocked even when the app
 * holds `READ_MEDIA_AUDIO`. Shared folders must therefore be indexed via SAF
 * (`DocumentFile`) or `MediaStore`; only app-specific directories can be read
 * directly through `File`.
 */
object StorageAccess {
    private const val TAG = "FolderScan"

    fun audioReadPermission(): String =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_AUDIO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }

    fun hasAudioReadPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, audioReadPermission()) ==
            PackageManager.PERMISSION_GRANTED

    /** True for `filesDir`, `getExternalFilesDir*` and `externalMediaDirs`. */
    fun isAppSpecificDir(context: Context, dir: File): Boolean {
        val canonical = runCatching { dir.canonicalPath }.getOrDefault(dir.absolutePath)
        val appDirs = buildList {
            add(context.filesDir)
            context.getExternalFilesDir(null)?.let { add(it) }
            context.getExternalFilesDirs(null).filterNotNull().forEach { add(it) }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.KITKAT) {
                context.externalMediaDirs.filterNotNull().forEach { add(it) }
            }
        }.map { runCatching { it.canonicalPath }.getOrDefault(it.absolutePath) }
        return appDirs.any { canonical == it || canonical.startsWith("$it${File.separator}") }
    }

    /** Whether `File.listFiles()` can legitimately be used on this directory. */
    fun canScanFilesystem(context: Context, dir: File): Boolean {
        if (!dir.exists() || !dir.isDirectory) return false
        if (isAppSpecificDir(context, dir)) return true
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            false
        } else {
            hasAudioReadPermission(context)
        }
    }

    /**
     * Persists read/write access to a picked SAF tree, falling back to read-only
     * when the provider does not grant write access.
     */
    fun takePersistablePermission(context: Context, uri: Uri): Boolean {
        val readWrite = Intent.FLAG_GRANT_READ_URI_PERMISSION or
            Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        val readOnly = Intent.FLAG_GRANT_READ_URI_PERMISSION
        val full = runCatching {
            context.contentResolver.takePersistableUriPermission(uri, readWrite)
        }.onFailure {
            Log.w(TAG, "takePersistablePermission: read+write failed for $uri", it)
        }.isSuccess
        if (full) {
            Log.i(TAG, "takePersistablePermission: read+write persisted for $uri")
            return true
        }
        val read = runCatching {
            context.contentResolver.takePersistableUriPermission(uri, readOnly)
        }.onFailure {
            Log.w(TAG, "takePersistablePermission: read-only failed for $uri", it)
        }.isSuccess
        val persisted = runCatching {
            context.contentResolver.persistedUriPermissions.any { it.uri == uri && it.isReadPermission }
        }.getOrDefault(false)
        Log.i(TAG, "takePersistablePermission: readOnly=$read persistedRead=$persisted uri=$uri")
        return read || persisted
    }
}
