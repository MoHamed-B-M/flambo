package com.pranshulgg.recordmaster.core.updates

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import androidx.core.content.FileProvider
import androidx.core.content.edit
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

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .build()
    }

    private val _state = MutableStateFlow(ApkDownloadState())
    val state: StateFlow<ApkDownloadState> = _state.asStateFlow()

    @Volatile
    private var activeJob: Job? = null

    @Volatile
    private var activeCall: Call? = null

    @Volatile
    private var activeFile: File? = null

    /** Restores the last completed download into memory, e.g. on app start. */
    fun restore(context: Context) {
        if (_state.value.status == ApkDownloadStatus.DOWNLOADING ||
            _state.value.status == ApkDownloadStatus.INSTALLING
        ) {
            return
        }
        val file = storedFile(context)
        if (file == null) {
            if (_state.value.status != ApkDownloadStatus.IDLE) resetState()
            return
        }
        _state.value = readyState(
            file = file,
            version = prefs(context).getString(KEY_DOWNLOADED_VERSION, null),
            abi = prefs(context).getString(KEY_DOWNLOADED_ABI, null),
        )
    }

    /** Downloads [update]'s matched APK. Returns null on failure or cancellation. */
    suspend fun download(context: Context, update: AvailableUpdate): File? {
        cancelDownload()
        return withContext(Dispatchers.IO) {
            val thisJob = coroutineContext[Job]
            activeJob = thisJob
            var partial: File? = null
            try {
                val directory = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
                    ?: File(context.filesDir, Environment.DIRECTORY_DOWNLOADS)
                if (!directory.exists() && !directory.mkdirs()) {
                    failDownload("Cannot create the update download folder.")
                    return@withContext null
                }

                val expectedBytes = update.asset.sizeBytes
                if (expectedBytes > 0L && directory.usableSpace < expectedBytes) {
                    failDownload("Not enough free storage to download this update.")
                    return@withContext null
                }

                val fileName = UpdateFileNames.apk(update.asset.abi, update.latestVersion)
                val finalFile = File(directory, fileName)
                val tempFile = File(directory, "$fileName.part")
                partial = tempFile
                activeFile = tempFile
                tempFile.delete()

                val request = Request.Builder()
                    .url(update.asset.url)
                    .header("User-Agent", "Flambo-Android")
                    .build()
                val call = client.newCall(request)
                activeCall = call

                call.execute().use { response ->
                    if (!response.isSuccessful) {
                        failDownload("Download failed with HTTP ${response.code}.")
                        return@withContext null
                    }
                    val body = response.body
                    if (body == null) {
                        failDownload("The update server returned an empty response.")
                        return@withContext null
                    }

                    val totalBytes = when {
                        body.contentLength() > 0L -> body.contentLength()
                        expectedBytes > 0L -> expectedBytes
                        else -> 0L
                    }
                    _state.value = ApkDownloadState(
                        status = ApkDownloadStatus.DOWNLOADING,
                        downloadedBytes = 0L,
                        totalBytes = totalBytes,
                        version = update.latestVersion,
                        abi = update.asset.abi,
                    )

                    val lastEmitMs = AtomicLong(0L)
                    var downloadedBytes = 0L
                    body.source().use { source ->
                        tempFile.sink().buffer().use { sink ->
                            val buffer = ByteArray(CHUNK_SIZE)
                            while (true) {
                                ensureActive()
                                val read = source.read(buffer, 0, buffer.size)
                                if (read == -1) break
                                sink.write(buffer, 0, read)
                                downloadedBytes += read

                                val now = System.currentTimeMillis()
                                if (now - lastEmitMs.get() >= PROGRESS_INTERVAL_MS ||
                                    (totalBytes > 0L && downloadedBytes >= totalBytes)
                                ) {
                                    lastEmitMs.set(now)
                                    _state.value = _state.value.copy(
                                        downloadedBytes = downloadedBytes,
                                        totalBytes = totalBytes,
                                    )
                                }
                            }
                            sink.flush()
                        }
                    }

                    if (finalFile.exists() && !finalFile.delete()) {
                        failDownload("Cannot replace the older downloaded APK.")
                        return@withContext null
                    }
                    if (!tempFile.renameTo(finalFile)) {
                        tempFile.copyTo(finalFile, overwrite = true)
                        tempFile.delete()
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
                _state.value = readyState(
                    file = finalFile,
                    version = update.latestVersion,
                    abi = update.asset.abi,
                )
                finalFile
            } catch (error: CancellationException) {
                if (activeJob === thisJob) {
                    partial?.delete()
                    resetState()
                }
                null
            } catch (error: Exception) {
                if (activeJob === thisJob) {
                    partial?.delete()
                    failDownload(friendlyError(error))
                }
                null
            } finally {
                // A newer download may have replaced this job; don't clear its
                // references when an older, cancelled job unwinds.
                if (activeJob === thisJob) {
                    activeCall = null
                    activeJob = null
                    activeFile = null
                }
            }
        }
    }

    fun cancelDownload() {
        activeCall?.cancel()
        activeJob?.cancel()
        activeFile?.delete()
        activeCall = null
        activeJob = null
        activeFile = null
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
    fun installApk(context: Context, file: File): InstallOutcome {
        if (!file.isFile) {
            failDownload("The downloaded APK no longer exists. Download it again.")
            return InstallOutcome.Failed("The downloaded APK no longer exists.")
        }
        _state.value = _state.value.copy(
            status = ApkDownloadStatus.INSTALLING,
            downloadedBytes = file.length(),
            totalBytes = file.length(),
            file = file,
            error = null,
        )

        return try {
            if (!canInstallUnknownApps(context)) {
                markPendingInstall(context, _state.value.version.orEmpty())
                val settingsIntent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
                    data = Uri.parse("package:${context.packageName}")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(settingsIntent)
                _state.value = _state.value.copy(status = ApkDownloadStatus.DOWNLOADED)
                InstallOutcome.PermissionRequired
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
            val message = error.message?.takeIf { it.isNotBlank() }
                ?: "Could not start the installer."
            _state.value = _state.value.copy(
                status = ApkDownloadStatus.FAILED,
                error = message,
            )
            InstallOutcome.Failed(message)
        }
    }

    /** Completes a pending install after the user returns from system settings. */
    fun resumePendingInstall(context: Context): InstallOutcome {
        val version = pendingInstallVersion(context) ?: return InstallOutcome.NotPending
        val file = _state.value.file?.takeIf { it.isFile } ?: storedFile(context)
        if (file == null) {
            clearPendingInstall(context)
            failDownload("The downloaded APK no longer exists. Download it again.")
            return InstallOutcome.Failed("The downloaded APK no longer exists.")
        }
        if (_state.value.status != ApkDownloadStatus.DOWNLOADED &&
            _state.value.status != ApkDownloadStatus.INSTALLING
        ) {
            _state.value = readyState(file, version, _state.value.abi)
        }
        // If permission is still denied, installApk reopens settings without crashing.
        return installApk(context, file)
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
        _state.value.file?.delete()
        storedFile(context)?.delete()
        prefs(context).edit {
            remove(KEY_DOWNLOADED_PATH)
            remove(KEY_DOWNLOADED_VERSION)
            remove(KEY_DOWNLOADED_ABI)
            remove(KEY_PENDING_VERSION)
        }
        resetState()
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

    private fun friendlyError(error: Exception): String = when (error) {
        is IOException -> "Network error while downloading. Check your connection and try again."
        is SecurityException -> "Flambo cannot write the update file. Check storage permissions."
        else -> error.message?.takeIf { it.isNotBlank() } ?: "Update download failed."
    }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
}
