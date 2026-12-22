package com.pranshulgg.recordmaster.core.updates

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import androidx.core.content.FileProvider
import androidx.core.content.edit
import com.pranshulgg.recordmaster.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import okio.buffer
import okio.sink
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

/**
 * Downloads the selected release APK and launches Android's installer.
 *
 * The state flow is process-scoped so the downloaded file remains the visible
 * "To Be Installed" item when the update sheet is dismissed and reopened.
 * A monotonic generation counter keeps a cancelled or superseded download from
 * clobbering the state of a newer one.
 */
object ApkDownloadManager {

    private const val PREFS_NAME = "flambo_apk_updates"
    private const val KEY_DOWNLOADED_PATH = "downloaded_apk_path"
    private const val KEY_DOWNLOADED_VERSION = "downloaded_apk_version"
    private const val KEY_DOWNLOADED_ABI = "downloaded_apk_abi"
    private const val KEY_PENDING_VERSION = "pending_install_version"
    private const val APK_MIME = "application/vnd.android.package-archive"
    private const val CHUNK_SIZE = 64 * 1024
    private const val PROGRESS_INTERVAL_MS = 100L
    private const val MIN_APK_BYTES = 22L // ZIP end-of-central-directory record

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .build()
    }

    private val _state = MutableStateFlow(ApkDownloadState())
    val state: StateFlow<ApkDownloadState> = _state.asStateFlow()

    private val generation = AtomicLong(0L)

    @Volatile
    private var activeJob: Job? = null

    @Volatile
    private var activeCall: Call? = null

    @Volatile
    private var activeFile: File? = null

    /**
     * Restores the last completed download into memory, e.g. on app start.
     * A downloaded APK that is no longer newer than the installed version is
     * removed instead of offering an already-installed update.
     */
    fun restore(
        context: Context,
        installedVersion: String = BuildConfig.VERSION_NAME,
    ) {
        if (_state.value.status == ApkDownloadStatus.DOWNLOADING ||
            _state.value.status == ApkDownloadStatus.INSTALLING
        ) {
            return
        }
        cleanupIfAlreadyInstalled(context, installedVersion)
        val file = storedFile(context)
        if (file == null) {
            if (_state.value.status != ApkDownloadStatus.IDLE) resetState()
            return
        }
        val prefs = prefs(context)
        _state.value = readyState(
            file = file,
            version = prefs.getString(KEY_DOWNLOADED_VERSION, null),
            abi = prefs.getString(KEY_DOWNLOADED_ABI, null),
        )
    }

    /**
     * Deletes a downloaded APK once the app has been updated to that version
     * (or a newer one). Returns true when a stale file was removed.
     */
    fun cleanupIfAlreadyInstalled(
        context: Context,
        installedVersion: String = BuildConfig.VERSION_NAME,
    ): Boolean {
        if (_state.value.status == ApkDownloadStatus.DOWNLOADING ||
            _state.value.status == ApkDownloadStatus.INSTALLING
        ) {
            return false
        }
        val file = storedFile(context)
        if (file == null) {
            clearDownloadedPrefs(context)
            return false
        }
        val storedVersion = prefs(context).getString(KEY_DOWNLOADED_VERSION, null)
        val isStale = UpdateErrorMessages.isStaleDownloadedVersion(storedVersion, installedVersion) ||
            (storedVersion.isNullOrBlank() &&
                archiveVersion(context, file)?.let {
                    UpdateErrorMessages.isStaleDownloadedVersion(it, installedVersion)
                } == true)
        if (!isStale) return false
        deleteDownloadedApk(context)
        return true
    }

    /** Downloads [update]'s matched APK. Returns null on failure or cancellation. */
    suspend fun download(context: Context, update: AvailableUpdate): File? {
        cancelDownload()
        val myGeneration = generation.incrementAndGet()
        return withContext(Dispatchers.IO) {
            activeJob = coroutineContext[Job]
            var partial: File? = null
            try {
                val directory = try {
                    context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
                        ?: File(context.filesDir, Environment.DIRECTORY_DOWNLOADS)
                } catch (error: Exception) {
                    throw DownloadStorageFailure("Cannot open the update download folder.", error)
                }
                if (!directory.exists() && !directory.mkdirs()) {
                    throw DownloadStorageFailure("Cannot create the update download folder.")
                }

                val expectedBytes = update.asset.sizeBytes
                if (expectedBytes > 0L && directory.usableSpace < expectedBytes) {
                    throw DownloadStorageFailure("Not enough free storage to download this update.")
                }

                val fileName = UpdateFileNames.apk(update.asset.abi, update.latestVersion)
                val finalFile = File(directory, fileName)
                val tempFile = File(directory, "$fileName.part")
                partial = tempFile
                activeFile = tempFile
                try {
                    if (tempFile.exists() && !tempFile.delete()) {
                        throw DownloadStorageFailure("Cannot replace the older temporary update file.")
                    }
                } catch (error: IOException) {
                    throw DownloadStorageFailure("Cannot prepare the update file.", error)
                }

                val request = Request.Builder()
                    .url(update.asset.url)
                    .header("User-Agent", "Flambo-Android")
                    .build()
                val call = client.newCall(request)
                activeCall = call

                call.execute().use { response ->
                    if (!response.isSuccessful) {
                        throw DownloadHttpFailure(response.code)
                    }
                    val body = response.body
                        ?: throw DownloadNetworkFailure("The update server returned an empty response.")

                    val totalBytes = when {
                        body.contentLength() > 0L -> body.contentLength()
                        expectedBytes > 0L -> expectedBytes
                        else -> 0L
                    }
                    if (isCurrent(myGeneration)) {
                        _state.value = ApkDownloadState(
                            status = ApkDownloadStatus.DOWNLOADING,
                            downloadedBytes = 0L,
                            totalBytes = totalBytes,
                            version = update.latestVersion,
                            abi = update.asset.abi,
                        )
                    }

                    val lastEmitMs = AtomicLong(0L)
                    var downloadedBytes = 0L
                    body.source().use { source ->
                        try {
                            tempFile.sink().buffer().use { sink ->
                                val buffer = ByteArray(CHUNK_SIZE)
                                while (true) {
                                    ensureActive()
                                    val read = try {
                                        source.read(buffer, 0, buffer.size)
                                    } catch (error: IOException) {
                                        throw DownloadNetworkFailure("Connection lost while downloading.", error)
                                    }
                                    if (read == -1) break
                                    try {
                                        sink.write(buffer, 0, read)
                                    } catch (error: IOException) {
                                        throw DownloadStorageFailure("Could not write the update file.", error)
                                    }
                                    downloadedBytes += read

                                    val now = System.currentTimeMillis()
                                    if (isCurrent(myGeneration) &&
                                        (now - lastEmitMs.get() >= PROGRESS_INTERVAL_MS ||
                                            (totalBytes > 0L && downloadedBytes >= totalBytes))
                                    ) {
                                        lastEmitMs.set(now)
                                        _state.value = _state.value.copy(
                                            downloadedBytes = downloadedBytes,
                                            totalBytes = totalBytes,
                                        )
                                    }
                                }
                                try {
                                    sink.flush()
                                } catch (error: IOException) {
                                    throw DownloadStorageFailure("Could not finish writing the update file.", error)
                                }
                            }
                        } catch (error: IOException) {
                            // Closing the sink can also fail on a full disk.
                            if (error is DownloadNetworkFailure || error is DownloadStorageFailure) throw error
                            throw DownloadStorageFailure("Could not finish writing the update file.", error)
                        }
                    }

                    if (downloadedBytes < MIN_APK_BYTES ||
                        (expectedBytes > 0L && downloadedBytes < expectedBytes)
                    ) {
                        throw DownloadValidationFailure(UpdateErrorMessages.INCOMPLETE)
                    }
                    if (!isValidApk(tempFile)) {
                        throw DownloadValidationFailure(UpdateErrorMessages.INVALID_APK)
                    }

                    try {
                        if (finalFile.exists() && !finalFile.delete()) {
                            throw DownloadStorageFailure("Cannot replace the older downloaded APK.")
                        }
                        if (!tempFile.renameTo(finalFile)) {
                            tempFile.copyTo(finalFile, overwrite = true)
                            tempFile.delete()
                        }
                    } catch (error: IOException) {
                        throw DownloadStorageFailure("Cannot save the downloaded APK.", error)
                    }
                }

                activeFile = null
                partial = null
                prefs(context).edit {
                    putString(KEY_DOWNLOADED_PATH, finalFile.absolutePath)
                    putString(KEY_DOWNLOADED_VERSION, update.latestVersion)
                    putString(KEY_DOWNLOADED_ABI, update.asset.abi)
                    remove(KEY_PENDING_VERSION)
                }
                if (isCurrent(myGeneration)) {
                    _state.value = readyState(
                        file = finalFile,
                        version = update.latestVersion,
                        abi = update.asset.abi,
                    )
                }
                finalFile
            } catch (error: CancellationException) {
                runCatching { partial?.delete() }
                if (isCurrent(myGeneration)) resetState()
                null
            } catch (error: Exception) {
                runCatching { partial?.delete() }
                if (isCurrent(myGeneration)) {
                    failDownload(UpdateErrorMessages.friendlyDownloadError(error))
                }
                null
            } finally {
                if (isCurrent(myGeneration)) {
                    activeCall = null
                    activeJob = null
                    activeFile = null
                }
            }
        }
    }

    fun cancelDownload() {
        generation.incrementAndGet()
        val call = activeCall
        val job = activeJob
        activeCall = null
        activeJob = null
        activeFile = null
        runCatching { call?.cancel() }
        runCatching { job?.cancel() }
        if (_state.value.status == ApkDownloadStatus.DOWNLOADING) resetState()
    }

    /** True when Android allows this app to install APKs (always true pre-O). */
    fun canInstallUnknownApps(context: Context): Boolean {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.O ||
            context.packageManager.canRequestPackageInstalls()
    }

    /**
     * Starts the installer, or sends the user to "Install unknown apps" and
     * remembers the attempt so [resumePendingInstall] can finish it on return.
     */
    fun installApk(
        context: Context,
        file: File,
        allowSettingsPrompt: Boolean = true,
    ): InstallOutcome {
        if (!file.isFile) {
            clearDownloadedPrefs(context)
            clearPendingInstall(context)
            failDownload("The downloaded APK no longer exists. Download it again.")
            return InstallOutcome.Failed("The downloaded APK no longer exists.")
        }
        if (_state.value.status != ApkDownloadStatus.DOWNLOADING) {
            _state.value = _state.value.copy(
                status = ApkDownloadStatus.INSTALLING,
                downloadedBytes = file.length(),
                totalBytes = file.length(),
                file = file,
                error = null,
            )
        }

        return try {
            if (!canInstallUnknownApps(context)) {
                markPendingInstall(context, _state.value.version.orEmpty())
                if (!allowSettingsPrompt) {
                    _state.value = _state.value.copy(status = ApkDownloadStatus.DOWNLOADED)
                    InstallOutcome.PermissionRequired
                } else {
                    val settingsIntent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
                        data = Uri.parse("package:${context.packageName}")
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(settingsIntent)
                    _state.value = _state.value.copy(status = ApkDownloadStatus.DOWNLOADED)
                    InstallOutcome.PermissionRequired
                }
            } else {
                val uri = FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    file,
                )
                val installIntent = Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(uri, APK_MIME)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(installIntent)
                clearPendingInstall(context)
                InstallOutcome.Launched
            }
        } catch (error: Exception) {
            val message = UpdateErrorMessages.friendlyInstallError(error)
            clearPendingInstall(context)
            failDownload(message)
            InstallOutcome.Failed(message)
        }
    }

    /**
     * Completes a pending install after the user returns from system settings.
     * Never reopens Settings if permission is still denied, so returning from
     * the settings screen cannot loop or crash.
     */
    fun resumePendingInstall(context: Context): InstallOutcome {
        val version = pendingInstallVersion(context) ?: return InstallOutcome.NotPending
        val file = _state.value.file?.takeIf { it.isFile } ?: storedFile(context)
        if (file == null) {
            clearPendingInstall(context)
            clearDownloadedPrefs(context)
            failDownload("The downloaded APK no longer exists. Download it again.")
            return InstallOutcome.Failed("The downloaded APK no longer exists.")
        }
        if (_state.value.status != ApkDownloadStatus.DOWNLOADED &&
            _state.value.status != ApkDownloadStatus.INSTALLING
        ) {
            _state.value = readyState(file, version, _state.value.abi)
        }
        return installApk(context, file, allowSettingsPrompt = false)
    }

    fun pendingInstallVersion(context: Context): String? {
        return prefs(context).getString(KEY_PENDING_VERSION, null)?.takeIf { it.isNotBlank() }
    }

    fun markPendingInstall(context: Context, version: String) {
        prefs(context).edit { putString(KEY_PENDING_VERSION, version) }
    }

    fun clearPendingInstall(context: Context) {
        prefs(context).edit { remove(KEY_PENDING_VERSION) }
    }

    /** Deletes the downloaded APK and clears the flow back to Idle. */
    fun deleteDownloadedApk(context: Context) {
        cancelDownload()
        runCatching { _state.value.file?.delete() }
        runCatching { storedFile(context)?.delete() }
        clearDownloadedPrefs(context)
        resetState()
    }

    private fun isCurrent(expectedGeneration: Long): Boolean =
        generation.get() == expectedGeneration

    private fun isValidApk(file: File): Boolean {
        if (file.length() < MIN_APK_BYTES) return false
        val header = ByteArray(4)
        return try {
            file.inputStream().use { it.read(header) == header.size &&
                UpdateErrorMessages.hasApkSignature(header) }
        } catch (_: IOException) {
            false
        }
    }

    /** Best-effort version lookup for a downloaded APK when metadata is missing. */
    private fun archiveVersion(context: Context, file: File): String? = runCatching {
        @Suppress("DEPRECATION")
        context.packageManager.getPackageArchiveInfo(file.absolutePath, 0)?.versionName
    }.getOrNull()

    private fun clearDownloadedPrefs(context: Context) {
        prefs(context).edit {
            remove(KEY_DOWNLOADED_PATH)
            remove(KEY_DOWNLOADED_VERSION)
            remove(KEY_DOWNLOADED_ABI)
        }
    }

    private fun storedFile(context: Context): File? {
        val path = prefs(context).getString(KEY_DOWNLOADED_PATH, null) ?: return null
        return File(path).takeIf { it.isFile }
    }

    private fun readyState(file: File, version: String?, abi: String?) = ApkDownloadState(
        status = ApkDownloadStatus.DOWNLOADED,
        downloadedBytes = file.length(),
        totalBytes = file.length(),
        file = file,
        version = version,
        abi = abi,
    )

    private fun resetState() {
        _state.value = ApkDownloadState()
    }

    private fun failDownload(message: String) {
        _state.value = ApkDownloadState(
            status = ApkDownloadStatus.FAILED,
            error = message,
        )
    }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
}
