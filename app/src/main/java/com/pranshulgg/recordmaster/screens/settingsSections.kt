package com.pranshulgg.recordmaster.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.content.ContextCompat
import com.pranshulgg.recordmaster.BuildConfig
import com.pranshulgg.recordmaster.R
import com.pranshulgg.recordmaster.RecordMasterApp
import com.pranshulgg.recordmaster.core.audio.EnhanceStrength
import com.pranshulgg.recordmaster.core.data.PreferencesManager
import com.pranshulgg.recordmaster.core.data.AppName
import com.pranshulgg.recordmaster.core.data.RemoteAnnouncement
import com.pranshulgg.recordmaster.core.data.RemoteApplyResult
import com.pranshulgg.recordmaster.core.data.RemoteConfigJson
import com.pranshulgg.recordmaster.core.data.RemoteConfigSource
import com.pranshulgg.recordmaster.core.data.SafFolderHelper
import com.pranshulgg.recordmaster.core.data.StorageAccess
import com.pranshulgg.recordmaster.core.data.StorageVolumes
import com.pranshulgg.recordmaster.core.domain.AutoSaveInterval
import com.pranshulgg.recordmaster.core.domain.MicrophoneInput
import com.pranshulgg.recordmaster.core.domain.MicrophoneInputKind
import com.pranshulgg.recordmaster.core.domain.RecordingQuality
import com.pranshulgg.recordmaster.core.domain.RecordingFormat
import com.pranshulgg.recordmaster.core.playback.PlaybackController
import com.pranshulgg.recordmaster.core.record.AutomationTriggers
import com.pranshulgg.recordmaster.core.record.RecordingCapabilities
import com.pranshulgg.recordmaster.core.record.RecordingCapabilityProber
import com.pranshulgg.recordmaster.core.recovery.SelfRecoveryResult
import com.pranshulgg.recordmaster.core.stt.SpeechModelCatalog
import com.pranshulgg.recordmaster.helpers.PreferencesHelper
import com.pranshulgg.recordmaster.ui.components.SettingSection
import com.pranshulgg.recordmaster.ui.components.SettingTile
import com.pranshulgg.recordmaster.ui.components.SettingsTileIcon
import com.pranshulgg.recordmaster.utils.formatBytes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import android.util.Log
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Language choices shared by the Settings summary row and the picker dialog. */
val WhisperLanguages: List<Pair<String, String>> = listOf(
    "" to "Auto-detect",
    "en" to "English",
    "es" to "Spanish",
    "fr" to "French",
    "de" to "German",
    "it" to "Italian",
    "pt" to "Portuguese",
    "ru" to "Russian",
    "ja" to "Japanese",
    "zh" to "Chinese",
    "ko" to "Korean",
    "ar" to "Arabic",
    "hi" to "Hindi",
    "tr" to "Turkish",
    "pl" to "Polish",
    "nl" to "Dutch"
)

fun whisperLanguageLabel(tag: String): String =
    WhisperLanguages.firstOrNull { it.first == tag }?.second ?: "Auto-detect"

fun playbackSpeedLabel(speed: Float): String =
    if (speed == 1f) "1x" else String.format(Locale.US, "%.2fx", speed)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun RecordingSettingsSection(
    app: RecordMasterApp,
    scope: CoroutineScope,
    showMessage: suspend (String) -> Unit
) {
    val quality by app.prefs.qualityFlow.collectAsState(initial = RecordingQuality.HIGH)
    val noiseReduction by app.prefs.noiseReductionFlow.collectAsState(initial = true)
    val keepOriginal by app.prefs.keepOriginalFlow.collectAsState(initial = true)
    val strengthValue by app.prefs.enhanceStrengthFlow.collectAsState(initial = "balanced")
    val prefix by app.prefs.recordingPrefixFlow.collectAsState(initial = PreferencesManager.DEFAULT_PREFIX)
    val namePattern by app.prefs.recordingNamePatternFlow.collectAsState(initial = PreferencesManager.DEFAULT_NAME_PATTERN)
    val format by app.prefs.recordingFormatFlow.collectAsState(initial = RecordingFormat.DEFAULT)
    val stereoRecording by app.prefs.stereoRecordingFlow.collectAsState(initial = false)
    val microphoneInputId by app.prefs.microphoneInputIdFlow.collectAsState(
        initial = MicrophoneInput.DEFAULT_ID
    )
    val locationTagging by app.prefs.locationTaggingFlow.collectAsState(initial = false)
    val context = LocalContext.current

    var supportedFormats by remember {
        mutableStateOf(listOf(RecordingFormat.M4A_AAC, RecordingFormat.WAV_PCM))
    }

    val capabilityProber = remember(context) {
        RecordingCapabilityProber(context.applicationContext)
    }
    var discoveredInputs by remember { mutableStateOf(listOf(MicrophoneInput.DEFAULT)) }
    var bluetoothGranted by remember {
        mutableStateOf(
            Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.BLUETOOTH_CONNECT
                ) == PackageManager.PERMISSION_GRANTED
        )
    }
    var pendingInputId by remember { mutableStateOf<String?>(null) }
    var fineLocationGranted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
        )
    }
    var pendingLocationEnable by remember { mutableStateOf(false) }

    LaunchedEffect(capabilityProber, bluetoothGranted) {
        discoveredInputs = runCatching { capabilityProber.availableInputs() }
            .getOrDefault(listOf(MicrophoneInput.DEFAULT))
        val snapshot = runCatching { capabilityProber.probe() }.getOrNull()
        val available = snapshot?.let(RecordingCapabilities::supportedFormats).orEmpty()
        // Keep a saved but unavailable format visible so the picker never
        // pretends the take will use a different format.
        supportedFormats = RecordingFormat.entries.filter { it == format || it in available }
    }

    fun saveInput(input: MicrophoneInput) {
        scope.launch {
            app.prefs.setMicrophoneInputId(input.id)
            showMessage("Microphone: ${input.displayName}")
        }
    }

    val bluetoothPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { granted ->
            bluetoothGranted = granted
            val pending = pendingInputId
            pendingInputId = null
            if (granted) {
                if (pending != null) {
                    saveInput(MicrophoneInput.fromStoredId(pending))
                }
            } else {
                scope.launch {
                    showMessage("Bluetooth permission is required to use that microphone")
                }
            }
        }
    )

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { granted ->
            fineLocationGranted = granted
            if (granted && pendingLocationEnable) {
                pendingLocationEnable = false
                scope.launch {
                    app.prefs.setLocationTaggingEnabled(true)
                    showMessage("Location tagging on")
                }
            } else if (!granted) {
                pendingLocationEnable = false
                scope.launch {
                    showMessage("Location permission is required for location tagging")
                }
            }
        }
    )

    val savedInput = MicrophoneInput.fromStoredId(microphoneInputId)
    val inputOptions = (listOf(MicrophoneInput.DEFAULT, savedInput) + discoveredInputs)
        .distinctBy { it.id }
    val selectedInput = inputOptions
        .firstOrNull { it.id.equals(microphoneInputId, ignoreCase = true) }
        ?: MicrophoneInput.DEFAULT

    SettingSection(
        tiles = listOfNotNull(
            SettingTile.DialogOptionTile(
                leading = { SettingsTileIcon(R.drawable.graphic_eq_24px) },
                title = "Recording quality",
                description = quality.label,
                options = RecordingQuality.entries.map { it.label },
                selectedOption = quality.label,
                onOptionSelected = { label ->
                    val selected = RecordingQuality.entries.firstOrNull { it.label == label }
                        ?: RecordingQuality.HIGH
                    scope.launch {
                        app.prefs.setQuality(selected)
                        showMessage("Recording quality: ${selected.label}")
                    }
                }
            ),
            SettingTile.SwitchTile(
                leading = { SettingsTileIcon(R.drawable.graphic_eq_24px) },
                title = "Noise reduction",
                description = "Reduce background noise while recording",
                checked = noiseReduction,
                onCheckedChange = { enabled ->
                    scope.launch {
                        app.prefs.setNoiseReduction(enabled)
                        showMessage(if (enabled) "Noise reduction enabled" else "Noise reduction disabled")
                    }
                }
            ),
            SettingTile.SwitchTile(
                leading = { SettingsTileIcon(R.drawable.graphic_eq_24px) },
                title = "Keep original recording",
                description = "Save unprocessed copy alongside enhanced audio",
                checked = keepOriginal,
                onCheckedChange = { enabled ->
                    scope.launch {
                        app.prefs.setKeepOriginal(enabled)
                        showMessage(if (enabled) "Original will be kept" else "Original won't be kept")
                    }
                }
            ),
            SettingTile.DialogOptionTile(
                leading = { SettingsTileIcon(R.drawable.graphic_eq_24px) },
                title = "Enhancement strength",
                description = when (strengthValue) {
                    "light" -> "Light"
                    "strong" -> "Strong"
                    else -> "Balanced"
                },
                options = listOf("Light", "Balanced", "Strong"),
                selectedOption = when (strengthValue) {
                    "light" -> "Light"
                    "strong" -> "Strong"
                    else -> "Balanced"
                },
                onOptionSelected = { label ->
                    val value = when (label) {
                        "Light" -> "light"
                        "Strong" -> "strong"
                        else -> "balanced"
                    }
                    scope.launch {
                        app.prefs.setEnhanceStrength(value)
                        showMessage("Enhancement strength: $label")
                    }
                }
            ),
            SettingTile.DialogOptionTile(
                leading = { SettingsTileIcon(R.drawable.notes_24px) },
                title = "File naming",
                description = fileNamingModeLabel(prefix, namePattern),
                dialogTitle = "File naming",
                options = listOf(
                    "Default (User_001)",
                    "Date + time",
                    "Custom prefix"
                ).let { base ->
                    val current = fileNamingModeLabel(prefix, namePattern)
                    if (current == "Custom pattern (current)") base + current else base
                },
                selectedOption = fileNamingModeLabel(prefix, namePattern),
                onOptionSelected = { selected ->
                    scope.launch {
                        when (selected) {
                            "Date + time" -> {
                                app.prefs.setRecordingNamePattern("{date}_{time}")
                                showMessage("File naming: Date + time")
                            }
                            "Custom prefix" -> {
                                app.prefs.setRecordingNamePattern(PreferencesManager.DEFAULT_NAME_PATTERN)
                                showMessage("File naming: Custom prefix")
                            }
                            "Custom pattern (current)" -> {
                                showMessage("Current custom pattern kept")
                            }
                            else -> {
                                app.prefs.setRecordingPrefix(PreferencesManager.DEFAULT_PREFIX)
                                app.prefs.setRecordingNamePattern(PreferencesManager.DEFAULT_NAME_PATTERN)
                                showMessage("File naming: Default")
                            }
                        }
                    }
                }
            ),
            run {
                val mode = fileNamingModeLabel(prefix, namePattern)
                val showPrefix = mode == "Custom prefix" ||
                    (mode == "Custom pattern (current)" && namePattern.contains("{prefix}", ignoreCase = true))
                if (showPrefix) {
                    SettingTile.DialogTextFieldTile(
                        leading = { SettingsTileIcon(R.drawable.notes_24px) },
                        title = "Custom prefix",
                        description = prefix.ifBlank { PreferencesManager.DEFAULT_PREFIX },
                        placeholderTextField = PreferencesManager.DEFAULT_PREFIX,
                        placeholder = prefix.ifBlank { PreferencesManager.DEFAULT_PREFIX },
                        initialText = prefix,
                        dialogSupportingText = "Used as the start of new recording names. Example: Meeting becomes Meeting_001.",
                        onTextSubmitted = { newPrefix ->
                            scope.launch {
                                app.prefs.setRecordingPrefix(newPrefix.ifBlank { PreferencesManager.DEFAULT_PREFIX })
                                if (mode == "Custom prefix") {
                                    app.prefs.setRecordingNamePattern(PreferencesManager.DEFAULT_NAME_PATTERN)
                                }
                                showMessage("Custom prefix updated")
                            }
                        }
                    )
                } else null
            },
            SettingTile.TextTile(
                leading = { SettingsTileIcon(R.drawable.info_24px) },
                title = "Filename preview",
                description = previewRecordingFileName(prefix, namePattern, format.extension)
            )
        )
    )

    SettingSection(
        title = "Capture",
        tiles = listOf(
            SettingTile.DialogOptionTile(
                leading = { SettingsTileIcon(R.drawable.graphic_eq_24px) },
                title = "Recording format",
                description = format.description,
                options = supportedFormats.map { it.label },
                selectedOption = supportedFormats.firstOrNull { it == format }?.label,
                onOptionSelected = { label ->
                    val selected = supportedFormats.firstOrNull { it.label == label }
                        ?: RecordingFormat.DEFAULT
                    scope.launch {
                        app.prefs.setRecordingFormat(selected)
                        showMessage("Recording format: ${selected.label}")
                    }
                }
            ),
            SettingTile.SwitchTile(
                leading = { SettingsTileIcon(R.drawable.graphic_eq_24px) },
                title = "Stereo recording",
                description = "Record two channels when the microphone supports them",
                checked = stereoRecording,
                onCheckedChange = { enabled ->
                    scope.launch {
                        app.prefs.setStereoRecording(enabled)
                        showMessage(if (enabled) "Stereo requested" else "Mono recording")
                    }
                }
            ),
            SettingTile.DialogOptionTile(
                leading = { SettingsTileIcon(R.drawable.fiber_manual_record_24px) },
                title = "Microphone",
                description = "Used for new recordings \u00B7 ${selectedInput.displayName}",
                options = inputOptions.map { it.id },
                selectedOption = selectedInput.id,
                optionLabel = { id ->
                    inputOptions.firstOrNull { it.id == id }?.displayName ?: id
                },
                onOptionSelected = { id ->
                    val selected = inputOptions.firstOrNull { it.id == id }
                        ?: MicrophoneInput.DEFAULT
                    if (selected.kind == MicrophoneInputKind.BLUETOOTH && !bluetoothGranted) {
                        pendingInputId = selected.id
                        bluetoothPermissionLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT)
                    } else {
                        saveInput(selected)
                    }
                }
            ),
            SettingTile.SwitchTile(
                leading = { SettingsTileIcon(R.drawable.privacy_tip_24px) },
                title = "Location tagging",
                description = if (locationTagging) {
                    "Attach a one-shot coordinate to new recordings"
                } else {
                    "Off \u00B7 Coordinates are never attached to recordings"
                },
                checked = locationTagging,
                onCheckedChange = { enabled ->
                    if (enabled && !fineLocationGranted) {
                        pendingLocationEnable = true
                        locationPermissionLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION)
                    } else {
                        scope.launch {
                            app.prefs.setLocationTaggingEnabled(enabled)
                            showMessage(
                                if (enabled) "Location tagging on" else "Location tagging off"
                            )
                        }
                    }
                }
            )
        )
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ReliabilitySettingsSection(
    app: RecordMasterApp,
    scope: CoroutineScope,
    showMessage: suspend (String) -> Unit
) {
    val interval by app.prefs.autoSaveIntervalFlow.collectAsState(
        initial = AutoSaveInterval.Default
    )

    SettingSection(
        title = "Crash protection",
        tiles = listOf(
            SettingTile.DialogOptionTile(
                leading = { SettingsTileIcon(R.drawable.refresh_24px) },
                title = "Auto-save interval",
                description = interval.description,
                options = AutoSaveInterval.entries.map { it.label },
                selectedOption = interval.label,
                onOptionSelected = { label ->
                    val selected = AutoSaveInterval.entries.firstOrNull { it.label == label }
                        ?: AutoSaveInterval.Default
                    scope.launch {
                        app.prefs.setAutoSaveInterval(selected)
                        showMessage(
                            if (selected.isEnabled) "Auto-save: ${selected.label}"
                            else "Auto-save disabled"
                        )
                    }
                }
            ),
            SettingTile.TextTile(
                leading = { SettingsTileIcon(R.drawable.info_24px) },
                title = "About auto-backup",
                description = "An active recording is checkpointed to a temporary folder at this interval, so an unexpected close can't lose the whole take. Applies to recordings started after the change."
            )
        )
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AutomationSettingsSection(
    app: RecordMasterApp,
    scope: CoroutineScope,
    showMessage: suspend (String) -> Unit
) {
    val context = LocalContext.current
    var enabled by remember { mutableStateOf(app.automationTriggersEnabled) }

    SettingSection(
        tiles = listOf(
            SettingTile.SwitchTile(
                leading = { SettingsTileIcon(R.drawable.fiber_manual_record_24px) },
                title = "Allow automation triggers",
                description = "Let Key Mapper, Tasker and launcher shortcuts start and stop recordings",
                checked = enabled,
                onCheckedChange = { checked ->
                    enabled = checked
                    PreferencesHelper.setBool(AutomationTriggers.PREF_KEY, checked)
                    AutomationTriggers.setEnabled(context, checked)
                    scope.launch {
                        showMessage(
                            if (checked) "Automation triggers enabled"
                            else "Automation triggers disabled"
                        )
                    }
                }
            )
        )
    )
}

const val REMOTE_CONTROL_WARNING: String =
    "This feature is important and powerful: it allows the app to read remote flags, " +
        "announcements, and small fixes on startup without a full update. However, applying " +
        "remote changes may occasionally cause small issues. A safe backup is always created " +
        "before changes are applied, and you can restore it anytime."

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun RemoteControlSettingsSection(
    app: RecordMasterApp,
    scope: CoroutineScope,
    showMessage: suspend (String) -> Unit,
    onAnnouncementFound: (RemoteAnnouncement) -> Unit,
) {
    val context = LocalContext.current
    val enabled by app.prefs.remoteControlEnabledFlow.collectAsState(initial = false)
    val lastFetchAt by app.prefs.lastRemoteFetchAtFlow.collectAsState(initial = 0L)
    val configVersion by app.prefs.lastRemoteConfigVersionFlow.collectAsState(initial = "")
    val remoteSource by app.prefs.remoteConfigSourceFlow.collectAsState(initial = RemoteConfigSource.DEFAULT)
    val lastSeenAnnouncementId by app.prefs.lastSeenRemoteAnnouncementIdFlow.collectAsState(initial = "")
    var pendingSource by remember { mutableStateOf<RemoteConfigSource?>(null) }
    var pendingEnable by remember { mutableStateOf(false) }
    var pendingRecover by remember { mutableStateOf(false) }
    var showReleaseNotesDebug by remember { mutableStateOf(false) }
    var recovering by remember { mutableStateOf(false) }
    var backupSummary by remember { mutableStateOf("Checking for a safe backup…") }

    LaunchedEffect(Unit) {
        backupSummary = withContext(Dispatchers.IO) {
            val metadata = app.safeBackup.readMetadata()
            when {
                metadata == null -> "No safe backup yet · nothing to restore"
                else -> "Ready · version ${metadata.configVersion} · " +
                    SimpleDateFormat("MMM d, yyyy · HH:mm", Locale.getDefault())
                        .format(Date(metadata.timestamp))
            }
        }
    }

    val lastFetchLabel = if (lastFetchAt <= 0L) {
        "Never"
    } else {
        SimpleDateFormat("MMM d, yyyy · HH:mm", Locale.getDefault()).format(Date(lastFetchAt))
    }
    val versionLabel = configVersion.ifBlank { "not checked yet" }
    val sourceLabel = remoteSource.label

    if (pendingEnable) {
        AlertDialog(
            onDismissRequest = { pendingEnable = false },
            title = { Text("Enable remote config?") },
            text = { Text(REMOTE_CONTROL_WARNING) },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingEnable = false
                        scope.launch {
                            app.prefs.setRemoteControlEnabled(true)
                            showMessage("Remote config enabled. Local settings still take priority.")
                        }
                    }
                ) {
                    Text("Enable")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingEnable = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (pendingSource != null) {
        val target = pendingSource ?: RemoteConfigSource.DEFAULT
        AlertDialog(
            onDismissRequest = { pendingSource = null },
            title = { Text("Switch remote config source?") },
            text = {
                Text(
                    "Use ${target.label} for remote config checks?\n\n${target.url}\n\n" +
                        "Main is recommended for most users. 2.0 is for beta/testing. " +
                        "Bundled reads the JSON shipped inside the app, for local testing."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingSource = null
                        scope.launch {
                            app.prefs.setRemoteConfigSource(target)
                            showMessage("Remote config source: ${target.label}")
                        }
                    }
                ) { Text("Switch") }
            },
            dismissButton = {
                TextButton(onClick = { pendingSource = null }) { Text("Cancel") }
            }
        )
    }

    if (pendingRecover) {
        AlertDialog(
            onDismissRequest = { if (!recovering) pendingRecover = false },
            title = { Text("Self Recover?") },
            text = {
                Text(
                    "Restore the last safe backup and discard current remote changes? " +
                        "Your recordings stay on device; flags, settings, and app state " +
                        "return to the saved snapshot."
                )
            },
            confirmButton = {
                TextButton(
                    enabled = !recovering,
                    onClick = {
                        pendingRecover = false
                        recovering = true
                        scope.launch {
                            when (val result = app.selfRecovery.recover()) {
                                is SelfRecoveryResult.Success -> {
                                    backupSummary = "Ready · version ${result.metadata.configVersion} · " +
                                        SimpleDateFormat(
                                            "MMM d, yyyy · HH:mm",
                                            Locale.getDefault()
                                        ).format(Date(result.metadata.timestamp))
                                    val launchIntent =
                                        context.packageManager.getLaunchIntentForPackage(context.packageName)
                                            ?: Intent(context, com.pranshulgg.recordmaster.MainActivity::class.java)
                                    launchIntent.addFlags(
                                        Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                                    )
                                    context.startActivity(launchIntent)
                                    android.os.Process.killProcess(android.os.Process.myPid())
                                }
                                is SelfRecoveryResult.NoBackup -> {
                                    backupSummary = "No safe backup yet · nothing to restore"
                                    showMessage(result.message)
                                    recovering = false
                                }
                                is SelfRecoveryResult.Failure -> {
                                    showMessage("Self Recover failed: ${result.message}")
                                    recovering = false
                                }
                            }
                        }
                    }
                ) {
                    Text("Restore")
                }
            },
            dismissButton = {
                TextButton(
                    enabled = !recovering,
                    onClick = { pendingRecover = false }
                ) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showReleaseNotesDebug) {
        ReleaseNotesDebugDialog(
            app = app,
            scope = scope,
            showMessage = showMessage,
            onDismiss = { showReleaseNotesDebug = false },
        )
    }

    Column {
        SettingSection(
            title = "Remote control",
            tiles = listOf(
                SettingTile.SwitchTile(
                    leading = { SettingsTileIcon(R.drawable.settings_outlined_24px) },
                    title = "Enable Remote Config & Remote Fixes",
                    description = "Read remote flags, announcements, and small fixes on startup",
                    checked = enabled,
                    onCheckedChange = { checked ->
                        if (checked) {
                            pendingEnable = true
                        } else {
                            scope.launch {
                                app.prefs.setRemoteControlEnabled(false)
                                showMessage("Remote config disabled. Local defaults are in use.")
                            }
                        }
                    }
                ),
                SettingTile.TextTile(
                    leading = { SettingsTileIcon(R.drawable.info_24px) },
                    title = "Important safety notice",
                    description = REMOTE_CONTROL_WARNING
                ),
                SettingTile.ActionTile(
                    leading = { SettingsTileIcon(R.drawable.swap_vert_24px) },
                    title = "Config source",
                    description = "Current: $sourceLabel (tap to switch)",
                    onClick = { pendingSource = remoteSource.next() }
                ),
                SettingTile.ActionTile(
                    leading = { SettingsTileIcon(R.drawable.refresh_24px) },
                    title = "Check for remote updates now",
                    description = "Source: $sourceLabel · Last checked: $lastFetchLabel · Config version: $versionLabel",
                    onClick = {
                        scope.launch {
                            val source = app.prefs.remoteConfigSource()
                            val config = RemoteConfigJson.fetchOrNull(
                                context.applicationContext ?: context,
                                source,
                            )
                            if (config == null) {
                                showMessage("Could not fetch remote config from ${source.label}. Check your connection.")
                                return@launch
                            }
                            app.prefs.setLastRemoteFetchAt(System.currentTimeMillis())
                            app.prefs.setLastRemoteConfigVersion(config.configVersion)
                            val summary = "Remote config checked · ${source.label} · version ${config.configVersion}"
                            val announcement = config.announcement
                            when {
                                !enabled -> showMessage("$summary · enable Remote Config to see announcements")
                                announcement != null && announcement.shouldShow(
                                    BuildConfig.VERSION_NAME,
                                    app.prefs.lastSeenRemoteAnnouncementId(),
                                ) -> {
                                    onAnnouncementFound(announcement)
                                    showMessage("$summary · announcement ready")
                                }
                                else -> showMessage("$summary · no new announcement")
                            }
                        }
                    }
                ),
                SettingTile.ActionTile(
                    leading = { SettingsTileIcon(R.drawable.refresh_24px) },
                    title = "Apply remote config now",
                    description = "Fetch and apply $sourceLabel to refresh update-sheet release notes immediately",
                    onClick = {
                        scope.launch {
                            val source = app.prefs.remoteConfigSource()
                            val config = RemoteConfigJson.fetchOrNull(
                                context.applicationContext ?: context,
                                source,
                            )
                            if (config == null) {
                                showMessage("Could not fetch remote config from ${source.label}. Check your connection.")
                                return@launch
                            }
                            app.prefs.setLastRemoteFetchAt(System.currentTimeMillis())
                            when (val result = app.remoteConfig.apply(config)) {
                                is RemoteApplyResult.Applied -> showMessage(
                                    "Applied ${source.label} · version ${result.configVersion} · " +
                                        "notes mode ${config.normalizedReleaseNotesMode}"
                                )
                                is RemoteApplyResult.Skipped -> showMessage(result.reason)
                                is RemoteApplyResult.Failed ->
                                    showMessage("Could not apply remote config: ${result.message}")
                            }
                        }
                    }
                ),
                SettingTile.ActionTile(
                    leading = { SettingsTileIcon(R.drawable.bug_report_24px) },
                    title = "Test release notes formatting",
                    description = "Preview clean text, raw, or markdown mode and a per-version note override",
                    onClick = { showReleaseNotesDebug = true }
                ),
                SettingTile.ActionTile(
                    leading = { SettingsTileIcon(R.drawable.bug_report_24px) },
                    title = "Reset seen announcement id",
                    description = if (lastSeenAnnouncementId.isBlank()) {
                        "No announcement marked as seen"
                    } else {
                        "Current: $lastSeenAnnouncementId · tap to clear"
                    },
                    onClick = {
                        scope.launch {
                            app.prefs.clearLastSeenRemoteAnnouncementId()
                            showMessage("Seen announcement id cleared. A showOnce announcement can appear again.")
                        }
                    }
                )
            )
        )

        SettingSection(
            title = "Self recover",
            tiles = listOf(
                SettingTile.ActionTile(
                    leading = { SettingsTileIcon(R.drawable.restore_from_trash_24px) },
                    title = "Self Recover",
                    description = if (recovering) "Restoring the last safe backup…" else backupSummary,
                    danger = true,
                    onClick = { if (!recovering) pendingRecover = true }
                )
            )
        )
    }
}

private fun fileNamingModeLabel(prefix: String, pattern: String): String {
    val normalizedPattern = pattern.ifBlank { PreferencesManager.DEFAULT_NAME_PATTERN }
    val normalizedPrefix = prefix.ifBlank { PreferencesManager.DEFAULT_PREFIX }
    return when {
        normalizedPattern.equals("{date}_{time}", ignoreCase = true) -> "Date + time"
        normalizedPattern.equals(PreferencesManager.DEFAULT_NAME_PATTERN, ignoreCase = true) &&
            normalizedPrefix == PreferencesManager.DEFAULT_PREFIX -> "Default (User_001)"
        normalizedPattern.equals(PreferencesManager.DEFAULT_NAME_PATTERN, ignoreCase = true) -> "Custom prefix"
        else -> "Custom pattern (current)"
    }
}

private fun previewRecordingFileName(prefix: String, pattern: String, extension: String = "m4a"): String {
    val normalizedPattern = pattern.ifBlank { PreferencesManager.DEFAULT_NAME_PATTERN }
    val normalizedPrefix = prefix.ifBlank { PreferencesManager.DEFAULT_PREFIX }
    val now = java.util.Date()
    fun fmt(p: String) = java.text.SimpleDateFormat(p, java.util.Locale.US).format(now)
    var out = normalizedPattern
    val replacements = linkedMapOf(
        "{prefix}" to normalizedPrefix,
        "{custom_name}" to "",
        "{custom}" to "",
        "{datetime}" to fmt("yyyy-MM-dd_HH-mm-ss"),
        "{date}" to fmt("yyyy-MM-dd"),
        "{time}" to fmt("HH-mm-ss"),
        "{year}" to fmt("yyyy"),
        "{month}" to fmt("MM"),
        "{day}" to fmt("dd"),
        "{weekday}" to fmt("EEE"),
        "{timestamp}" to (now.time / 1000L).toString(),
        "{counter}" to "001"
    )
    replacements.forEach { (key, value) ->
        out = out.replace(key, value, ignoreCase = true)
    }
    out = out.replace(Regex("[-_ ]{2,}"), "_").trim('_', '-', ' ', '.')
    val safe = out.replace(Regex("[/\\\\:*?\"<>|]"), "_").trim().take(80).ifBlank { "Recording" }
    val ext = extension.trim().trimStart('.').ifBlank { "m4a" }
    return "$safe.$ext"
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun StorageSettingsSection(
    app: RecordMasterApp,
    scope: CoroutineScope,
    showMessage: suspend (String) -> Unit
) {
    val context = LocalContext.current
    val volumes = remember { StorageVolumes.list(context) }
    val currentVolume by app.prefs.recordingsVolumeFlow.collectAsState(initial = StorageVolumes.ID_DEFAULT)
    val folderUri by app.prefs.recordingsFolderUriFlow.collectAsState(initial = "")
    var audioGranted by remember { mutableStateOf(StorageAccess.hasAudioReadPermission(context)) }
    var rescanInProgress by remember { mutableStateOf(false) }

    // Rescan whenever the Storage settings screen is opened so files added
    // externally while the app was closed are indexed immediately.
    LaunchedEffect(Unit) {
        scope.launch {
            Log.i("FolderScan", "storageScreenOpen: triggering rescan folderUri=$folderUri")
            app.indexSelectedFolder()
        }
    }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        audioGranted = StorageAccess.hasAudioReadPermission(context)
        Log.i("FolderScan", "settingsAudioPermission: permission=${StorageAccess.audioReadPermission()} granted=$granted")
        if (granted) {
            scope.launch {
                val indexed = app.indexSelectedFolder()
                showMessage("Audio access granted${if (indexed > 0) " - imported $indexed existing recordings" else ""}")
            }
        } else {
            scope.launch { showMessage("Audio access is needed to find existing recordings") }
        }
    }

    val folderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            val uriString = uri.toString()
            val isTreeUri = uriString.startsWith("content://")
            val permissionGranted = SafFolderHelper.takePersistablePermission(context, uri)
            val resolved = StorageVolumes.resolveTreeUriToDir(context, uriString)
            Log.i("FolderScan", "folderPicker: selected uri=$uriString isTreeUri=$isTreeUri resolvedPath=${resolved?.absolutePath ?: "<unresolved>"} permissionGranted=$permissionGranted; triggering scan")
            scope.launch {
                app.prefs.setRecordingsFolderUri(uriString)
                app.recordingsFolderUri = uriString
                // Await the scan so takes already in this folder are in the
                // database before the user returns to the recordings list.
                val indexed = app.indexSelectedFolder()
                Log.i("FolderScan", "folderPicker: scan completed uri=$uriString imported=$indexed")
                val suffix = if (indexed > 0) " - imported $indexed existing recordings" else ""
                val location = resolved?.absolutePath ?: StorageVolumes.folderDisplayName(context, uriString)
                showMessage("Save folder: $location$suffix")
            }
            if (!StorageAccess.hasAudioReadPermission(context)) {
                audioPermissionLauncher.launch(StorageAccess.audioReadPermission())
            }
        } else {
            Log.i("FolderScan", "folderPicker: no folder selected (uri=null)")
        }
    }

    val presetLabel = volumes.firstOrNull { it.id == currentVolume }?.label
        ?: "Phone storage (Recorder)"
    val customLabel = if (folderUri.isBlank()) {
        "Pick a specific folder for recordings"
    } else {
        StorageVolumes.folderDisplayName(context, folderUri)
    }

    SettingSection(
        tiles = buildList {
            if (!audioGranted) {
                add(
                    SettingTile.ActionTile(
                        leading = { SettingsTileIcon(R.drawable.graphic_eq_24px) },
                        title = "Grant audio file access",
                        description = "Find existing recordings in shared storage",
                        onClick = { audioPermissionLauncher.launch(StorageAccess.audioReadPermission()) }
                    )
                )
            }
            add(
                SettingTile.DialogOptionTile(
                    leading = { SettingsTileIcon(R.drawable.storage_24px) },
                    title = "Save location",
                    description = if (folderUri.isBlank()) presetLabel else "Using selected folder",
                    options = volumes.map { it.label },
                    selectedOption = presetLabel,
                    onOptionSelected = { label ->
                        val volume = volumes.firstOrNull { it.label == label } ?: return@DialogOptionTile
                        scope.launch {
                            app.prefs.setRecordingsFolderUri("")
                            app.prefs.setRecordingsVolume(volume.id)
                            app.recordingsFolderUri = ""
                            app.storageVolumeId = volume.id
                            Log.i("FolderScan", "saveLocationPicked: volume=${volume.id} uriCleared; triggering scan")
                            val indexed = app.indexSelectedFolder()
                            Log.i("FolderScan", "saveLocationPicked: scan completed imported=$indexed")
                            val suffix = if (indexed > 0) " • imported $indexed existing recordings" else ""
                            showMessage("Save location: ${volume.label}$suffix")
                        }
                    }
                )
            )
            add(
                SettingTile.ActionTile(
                    leading = { SettingsTileIcon(R.drawable.folder_24px) },
                    title = "Choose exact folder",
                    description = customLabel,
                    onClick = { folderLauncher.launch(null) }
                )
            )
            add(
                SettingTile.ActionTile(
                    leading = { SettingsTileIcon(R.drawable.refresh_24px) },
                    title = "Rescan folder for existing recordings",
                    description = "Import audio files already in the selected folder",
                    onClick = {
                        if (!rescanInProgress) {
                            scope.launch {
                                rescanInProgress = true
                                try {
                                    Log.i("FolderScan", "manualRescan: start folderUri=$folderUri")
                                    val indexed = app.indexSelectedFolder()
                                    Log.i("FolderScan", "manualRescan: done imported=$indexed")
                                    showMessage(
                                        if (indexed > 0) "Rescanned folder - imported $indexed existing recordings"
                                        else "Rescanned folder - no new recordings found"
                                    )
                                } finally {
                                    rescanInProgress = false
                                }
                            }
                        }
                    }
                )
            )
            if (folderUri.isNotBlank()) {
                add(
                    SettingTile.ActionTile(
                        leading = { SettingsTileIcon(R.drawable.storage_24px) },
                        title = "Use default Recorder folder",
                        description = "Save to phone storage in a Recorder folder",
                        onClick = {
                            scope.launch {
                                app.prefs.setRecordingsFolderUri("")
                                app.prefs.setRecordingsVolume(StorageVolumes.ID_DEFAULT)
                                app.recordingsFolderUri = ""
                                app.storageVolumeId = StorageVolumes.ID_DEFAULT
                                Log.i("FolderScan", "saveLocationPicked: volume=${StorageVolumes.ID_DEFAULT} uriCleared; triggering scan")
                                val indexed = app.indexSelectedFolder()
                                Log.i("FolderScan", "saveLocationPicked: scan completed imported=$indexed")
                                val suffix = if (indexed > 0) " • imported $indexed existing recordings" else ""
                                showMessage("Using default Recorder folder$suffix")
                            }
                        }
                    )
                )
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PlaybackSettingsSection(
    app: RecordMasterApp,
    playback: PlaybackController,
    scope: CoroutineScope,
    showMessage: suspend (String) -> Unit
) {
    val speed by app.prefs.playbackSpeedFlow.collectAsState(initial = 1f)
    val label = playbackSpeedLabel(speed)

    SettingSection(
        tiles = listOf(
            SettingTile.DialogOptionTile(
                leading = { SettingsTileIcon(R.drawable.play_arrow_24px) },
                title = "Default speed",
                description = label,
                options = listOf("0.5x", "0.75x", "1x", "1.25x", "1.5x", "1.75x", "2x"),
                selectedOption = playbackSpeedLabel(speed),
                onOptionSelected = { value ->
                    val parsed = value.removeSuffix("x").toFloatOrNull() ?: 1f
                    scope.launch {
                        playback.setSpeed(parsed)
                        app.prefs.setPlaybackSpeed(parsed)
                        showMessage("Playback speed: $value")
                    }
                }
            )
        )
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SpeechSettingsSection(
    app: RecordMasterApp,
    scope: CoroutineScope,
    showMessage: suspend (String) -> Unit,
    onOpenModels: () -> Unit
) {
    val languageTag by app.prefs.sttLanguageFlow.collectAsState(initial = "")
    val selectedModel by app.speechModels.selectedModel.collectAsState(initial = null)
    val modelDescription = run {
        val model = selectedModel ?: SpeechModelCatalog.DEFAULT
        buildString {
            append(model.displayName)
            append(" \u00B7 ")
            append(formatBytes(model.sizeBytes))
            if (!app.transcription.modelManager.isInstalled(model)) append(" \u00B7 not downloaded")
        }
    }
    val whisperLanguages = WhisperLanguages
    val selected = whisperLanguages.firstOrNull { it.first == languageTag } ?: whisperLanguages.first()

    SettingSection(
        tiles = listOf(
            SettingTile.TextTile(
                leading = { SettingsTileIcon(R.drawable.notes_24px) },
                title = "Engine",
                description = "Whisper \u00B7 fully offline (on-device)"
            ),
            SettingTile.DialogOptionTile(
                leading = { SettingsTileIcon(R.drawable.graphic_eq_24px) },
                title = "Transcription language",
                description = selected.second,
                options = whisperLanguages.map { it.second },
                selectedOption = selected.second,
                onOptionSelected = { label ->
                    val lang = whisperLanguages.firstOrNull { it.second == label } ?: whisperLanguages.first()
                    scope.launch {
                        app.prefs.setSttLanguage(lang.first)
                        showMessage(
                            if (lang.first.isEmpty()) "Language: Auto-detect"
                            else "Language: ${lang.second}"
                        )
                    }
                }
            ),
            SettingTile.NavigationTile(
                leading = { SettingsTileIcon(R.drawable.notes_24px) },
                title = "Speech model",
                description = modelDescription,
                onClick = onOpenModels
            )
        )
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AppNameSettingsSection(
    app: RecordMasterApp,
    scope: CoroutineScope,
    showMessage: suspend (String) -> Unit
) {
    val appName by app.prefs.appNameFlow.collectAsState(initial = AppName.FLAMBO)
    val currentName = stringResource(appName.labelRes)
    val options = AppName.entries.map { stringResource(it.labelRes) }
    val labelToAppName = AppName.entries.associateBy { stringResource(it.labelRes) }

    SettingSection(
        title = "Launcher",
        tiles = listOf(
            SettingTile.DialogOptionTile(
                leading = { SettingsTileIcon(R.drawable.label_24px) },
                title = "App name",
                description = currentName,
                options = options,
                selectedOption = currentName,
                onOptionSelected = { label ->
                    val selected = labelToAppName[label] ?: AppName.FLAMBO
                    scope.launch {
                        app.prefs.setAppName(selected)
                        app.prefs.updateAppName(selected == AppName.RECORDER)
                        showMessage("App name updated. It may take a moment to reflect on your home screen.")
                    }
                }
            )
        )
    )
}
