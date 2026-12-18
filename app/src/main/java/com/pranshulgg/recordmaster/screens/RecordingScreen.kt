package com.pranshulgg.recordmaster.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.pranshulgg.recordmaster.R
import com.pranshulgg.recordmaster.RecordMasterApp
import com.pranshulgg.recordmaster.core.domain.MicrophoneInput
import com.pranshulgg.recordmaster.core.playback.ReviewController
import com.pranshulgg.recordmaster.core.record.PauseReason
import com.pranshulgg.recordmaster.ui.components.ConfirmDialog
import com.pranshulgg.recordmaster.ui.components.Symbol
import com.pranshulgg.recordmaster.ui.expressive.ExpressiveMotion
import com.pranshulgg.recordmaster.ui.expressive.LocalReducedMotion
import com.pranshulgg.recordmaster.ui.expressive.pressSpring
import com.pranshulgg.recordmaster.ui.expressive.standardSpring
import com.pranshulgg.recordmaster.ui.expressive.tapFeedbackDurationMillis
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale


var mainTitle = "Record"

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun RecordingScreen(onDone: () -> Unit) {
    val context = LocalContext.current
    val app = remember(context) { context.applicationContext as RecordMasterApp }
    val controller = app.recorder
    val recorderState by controller.state.collectAsState()
    val reviewState by app.review.state.collectAsState()
    val pendingBookmarks by controller.pendingBookmarks.collectAsState()
    val bookmarkCount = pendingBookmarks.size
    val locationTagging by app.prefs.locationTaggingFlow.collectAsState(initial = false)

    val snackbarHostState = remember { SnackbarHostState() }
    suspend fun showSnack(message: String) {
        snackbarHostState.showSnackbar(
            message = message,
            actionLabel = "✕",
            duration = SnackbarDuration.Short
        )
    }
    val coroutineScope = rememberCoroutineScope()

    val isRecording = recorderState.isRecording
    val isPaused = recorderState.isPaused
    val pausedDueToInterruption =
        isPaused && recorderState.pauseReason == PauseReason.INTERRUPTION
    val elapsedSeconds = recorderState.elapsedMs / 1000L

    var screenTitle by remember { mutableStateOf(mainTitle) }
    var isStarting by remember { mutableStateOf(false) }
    var showConfirmDeleteDialog by remember { mutableStateOf(false) }
    var showMicrophonePicker by remember { mutableStateOf(false) }
    var microphoneOptions by remember { mutableStateOf(listOf(MicrophoneInput.DEFAULT)) }
    var selectedMicrophoneId by remember { mutableStateOf(MicrophoneInput.DEFAULT_ID) }

    val maxSamples = 40
    val amplitudes = remember(recorderState.peaks, recorderState.isRecording) {
        if (!recorderState.isRecording) {
            emptyList()
        } else {
            val recent = recorderState.peaks.takeLast(maxSamples)
            List(maxSamples - recent.size) { 0f } + recent
        }
    }

    fun startNow() {
        if (isStarting) return
        isStarting = true
        coroutineScope.launch {
            try {
                val started = controller.startHeadless()
                if (started) {
                    val title = runCatching { controller.peekNextTitle() }
                        .getOrDefault(mainTitle)
                    screenTitle = title
                    mainTitle = title
                } else {
                    showSnack("Could not start recorder")
                }
            } finally {
                isStarting = false
            }
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { granted ->
            if (!granted) {
                coroutineScope.launch {
                    showSnack("Notification permission is needed to show recording status in the background.")
                }
            }
            startNow()
        }
    )

    fun startAfterNotificationPermission() {
        val needsNotificationPermission =
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED
        if (needsNotificationPermission) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            startNow()
        }
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { granted ->
            if (granted) {
                startAfterNotificationPermission()
            } else {
                coroutineScope.launch {
                    showSnack("Location permission denied. Turn off Location tagging in Settings to record.")
                }
            }
        }
    )

    fun startAfterLocationPermission() {
        val needsLocation = locationTagging &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_FINE_LOCATION
            ) != PackageManager.PERMISSION_GRANTED
        if (needsLocation) {
            locationPermissionLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION)
        } else {
            startAfterNotificationPermission()
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { granted ->
            if (granted) {
                startAfterLocationPermission()
            } else {
                coroutineScope.launch {
                    showSnack("Mic permission is required to record")
                }
            }
        }
    )

    val refreshMicrophoneOptions: suspend () -> Unit = {
        microphoneOptions = runCatching { controller.availableMicrophones() }
            .getOrDefault(listOf(MicrophoneInput.DEFAULT))
        selectedMicrophoneId = controller.state.value.input.id
        showMicrophonePicker = true
    }

    val bluetoothPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { granted ->
            if (granted) {
                coroutineScope.launch { refreshMicrophoneOptions() }
            } else {
                coroutineScope.launch {
                    showSnack("Bluetooth permission is required to list Bluetooth microphones")
                }
            }
        }
    )

    fun openMicrophonePicker() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.BLUETOOTH_CONNECT
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            bluetoothPermissionLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT)
        } else {
            coroutineScope.launch { refreshMicrophoneOptions() }
        }
    }

    // Cold start used to show a generic "Record" label until the first take was
    // started. Resolve the next derived name as soon as the screen is entered;
    // peekNextTitle() also returns the cached title when a take is already active.
    LaunchedEffect(Unit) {
        val title = runCatching { controller.peekNextTitle() }
            .getOrDefault(screenTitle)
        screenTitle = title
        mainTitle = title
    }

    // Re-entering the screen while a background recording is active keeps the
    // same title and live state the user left behind.
    LaunchedEffect(recorderState.isRecording) {
        if (recorderState.isRecording) {
            val title = runCatching { controller.peekNextTitle() }
                .getOrDefault(screenTitle)
            screenTitle = title
            mainTitle = title
        }
    }

    val reducedMotion = LocalReducedMotion.current

    Scaffold(
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars)
            )
        },
        topBar = {
            TopAppBar(
                title = {Text(screenTitle)},
                subtitle = {Text(SimpleDateFormat("MMM dd 'at' h:mm a", Locale.getDefault()).format(Date()))},
                navigationIcon = {
                    IconButton(
                        onClick = {onDone()}
                    ) {
                        Symbol(R.drawable.arrow_back_24px, color = MaterialTheme.colorScheme.onSurface)
                    }
                },
                actions = {
                    if (isRecording) {
                        IconButton(
                            shapes = IconButtonDefaults.shapes(),
                            onClick = { openMicrophonePicker() }
                        ) {
                            Symbol(
                                R.drawable.graphic_eq_24px,
                                desc = "Switch microphone"
                            )
                        }

                        IconButton(
                            shapes = IconButtonDefaults.shapes(),
                            onClick = {
                                val timestamp = controller.addBookmark()
                                coroutineScope.launch {
                                    showSnack(
                                        if (timestamp != null) {
                                            "Bookmark added at ${formatElapsed(timestamp / 1000L)}"
                                        } else {
                                            "Couldn't add bookmark"
                                        }
                                    )
                                }
                            }
                        ) {
                            Symbol(
                                R.drawable.bookmark_24px,
                                desc = "Add bookmark at current recording position"
                            )
                        }
                    }

                    IconButton(shapes = IconButtonDefaults.shapes(), onClick = {
                        showConfirmDeleteDialog = true
                    }) {
                        Symbol(R.drawable.delete_forever_24px, desc = "Delete recording")
                    }

                    if (showConfirmDeleteDialog) {
                        ConfirmDialog(
                            title = "Delete recording",
                            message = "This recording will be permanently deleted. This cannot be undone",
                            confirmText = "Delete",
                            cancelText = "Cancel",
                            holdToConfirm = true,
                            onConfirm = {
                                controller.cancel()
                                showConfirmDeleteDialog = false
                                onDone()
                            },
                            onDismiss = { showConfirmDeleteDialog = false }
                        )
                    }
                }
            )
        }


    ) { padding ->
        Surface(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {



                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(
                            if (isPaused) Modifier.weight(1f, fill = true).heightIn(min = 140.dp)
                            else Modifier.fillMaxHeight(fraction = 0.7f)
                        )
                        .clip(MaterialTheme.shapes.extraLarge)
                        .background(MaterialTheme.colorScheme.surfaceContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Waveform(amplitudes = amplitudes)
                }


                Spacer(modifier = Modifier.height(15.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    // The dot breathes while a take is live, so the timer reads
                    // as active without adding a second label. Reduced motion
                    // leaves it still and lets the colour carry the state.
                    //
                    // The animated value is kept as state and read inside
                    // graphicsLayer below: reading it here would recompose this
                    // whole screen on every frame of the take, while the device
                    // is also encoding audio.
                    val dotActive = isRecording && !isPaused
                    val dotPulse: State<Float>? = if (dotActive && !reducedMotion) {
                        rememberInfiniteTransition(label = "recordingDot").animateFloat(
                            initialValue = 0f,
                            targetValue = 1f,
                            animationSpec = infiniteRepeatable(
                                animation = tween(
                                    durationMillis = 900,
                                    easing = FastOutSlowInEasing
                                ),
                                repeatMode = RepeatMode.Reverse
                            ),
                            label = "recordingDotPulse"
                        )
                    } else {
                        null
                    }
                    val dotColor by animateColorAsState(
                        targetValue = if (dotActive) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
                        },
                        animationSpec = standardSpring(),
                        label = "recordingDotColor"
                    )

                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .graphicsLayer {
                                val pulse = dotPulse?.value ?: 0f
                                val scale = if (dotActive) 1f + 0.12f * pulse else 1f
                                scaleX = scale
                                scaleY = scale
                                alpha = if (dotActive) 1f - 0.3f * pulse else 1f
                            }
                            .clip(CircleShape)
                            .background(dotColor)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(text = formatElapsed(elapsedSeconds), fontSize = 40.sp, color = MaterialTheme.colorScheme.secondary)
                }
                if (isRecording) {
                    Text(
                        text = "Input: ${recorderState.input.displayName}",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.height(24.dp))


                if (isPaused) {
                    ReviewControls(
                        state = reviewState,
                        bookmarkCount = bookmarkCount,
                        pausedDueToInterruption = pausedDueToInterruption,
                        onTogglePlay = { app.review.toggle() },
                        onSeek = { ms -> app.review.seekTo(ms) },
                        onResume = {
                            controller.resume()
                            coroutineScope.launch {
                                showSnack(
                                    if (!controller.state.value.isPaused) "Resumed"
                                    else "Couldn't resume recording"
                                )
                            }
                        },
                        onSave = {
                            coroutineScope.launch {
                                showSnack("Saving recording…")
                            }
                            controller.stop(
                                onSaved = { recording ->
                                    coroutineScope.launch {
                                        screenTitle = recording.title
                                        mainTitle = recording.title
                                        onDone()
                                    }
                                },
                                onError = { message ->
                                    coroutineScope.launch {
                                        showSnack(message)
                                    }
                                }
                            )
                        }
                    )
                } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(if (reducedMotion) Modifier else Modifier.animateContentSize()),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = if (!isRecording) Arrangement.Center else Arrangement.spacedBy(5.dp)
                ) {


                    val buttonLabel = when {
                        !isRecording -> "Record"
                        isRecording && !isPaused -> "Pause"
                        else -> "Resume"
                    }


                    Box(
                       modifier = Modifier
                           .weight(1f)
                           .then(if (!isRecording) Modifier.padding(horizontal = 24.dp) else Modifier),
                        contentAlignment = Alignment.Center

                    ) {
                                ToggleButton(
                                    checked = isRecording && !isPaused,
                                    colors = ToggleButtonDefaults.toggleButtonColors(
                                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                                        checkedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                                    ),
                                    onCheckedChange = {
                                        when {
                                            !isRecording -> {
                                                val permState = ContextCompat.checkSelfPermission(
                                                    context,
                                                    Manifest.permission.RECORD_AUDIO
                                                )
                                                if (permState == PackageManager.PERMISSION_GRANTED) {
                                                    startAfterLocationPermission()
                                                } else {
                                                    permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                                }
                                            }

                                            isRecording && !isPaused -> {
                                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                                                    controller.pause()
                                                    coroutineScope.launch {
                                                        showSnack(
                                                            if (controller.state.value.isPaused) "Paused"
                                                            else "Pause failed on this device"
                                                        )
                                                    }
                                                } else {
                                                    coroutineScope.launch {
                                                        showSnack(
                                                            "Pause not supported on this device"
                                                        )
                                                    }
                                                }
                                            }

                                            isRecording && isPaused -> {
                                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                                                    controller.resume()
                                                    coroutineScope.launch {
                                                        showSnack(
                                                            if (!controller.state.value.isPaused) "Resumed"
                                                            else "Resume failed on this device"
                                                        )
                                                    }
                                                } else {
                                                    coroutineScope.launch {
                                                        showSnack(
                                                            "Resume not supported on this device"
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    },
                                    modifier = Modifier
                                        .heightIn(ButtonDefaults.LargeContainerHeight)
                                        .fillMaxWidth(if (!isRecording) 0.72f else 1f),
                                    contentPadding = if (!isRecording)  ButtonDefaults.contentPaddingFor(ButtonDefaults.LargeContainerHeight) else PaddingValues(horizontal = 12.dp),

                                    shapes = ToggleButtonDefaults.shapes(),
                                ) {
                                    val iconRes = when {
                                        !isRecording -> R.drawable.fiber_manual_record_24px
                                        isPaused -> R.drawable.play_arrow_24px
                                        else -> R.drawable.pause_24px
                                    }

                                    val contentColor = if(isRecording && !isPaused) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onPrimaryContainer

                                    Symbol(iconRes, size = 28.dp, color = contentColor,)
                                    Spacer(Modifier.width(5.dp))
                                    Text(
                                        text = buttonLabel,
                                        color = contentColor,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 20.sp,
                                        maxLines = 1,
                                        softWrap = false,
                                        autoSize = TextAutoSize.StepBased(
                                            minFontSize = 14.sp,
                                            maxFontSize = 20.sp
                                        )
                                    )
                                }
                    }

                    val stopVisible = isRecording

                    val stopAlpha by animateFloatAsState(
                        if (stopVisible) 1f else 0f,
                        animationSpec = standardSpring()
                    )
                    val stopWeight by animateFloatAsState(
                        if (stopVisible) 1f else 0.001f,
                        animationSpec = standardSpring()
                    )

                    Box(
                        modifier = Modifier
                            .weight(stopWeight)
                            .alpha(stopAlpha)
                    ) {
                                Button(

                                    onClick = {
                                        controller.stop(
                                            onSaved = { recording ->
                                                coroutineScope.launch {
                                                    screenTitle = recording.title
                                                    mainTitle = recording.title
                                                    showSnack("Saved: ${recording.filePath}")
                                                }
                                            },
                                            onError = { message ->
                                                coroutineScope.launch {
                                                    showSnack(message)
                                                }
                                            }
                                        )
                                    },
                                    modifier = Modifier.fillMaxWidth().heightIn(ButtonDefaults.LargeContainerHeight),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.errorContainer
                                    )

                                ) {
                                    Symbol(R.drawable.stop_24px, size = 28.dp, color = MaterialTheme.colorScheme.onErrorContainer)
                                    Spacer(Modifier.width(5.dp))
                                    Text("Stop", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onErrorContainer)
                                }
                    }

                }
                }

            }
                    Spacer(modifier = Modifier.height(16.dp))
                }

                if (showMicrophonePicker) {
                    AlertDialog(
                        onDismissRequest = { showMicrophonePicker = false },
                        title = { Text("Switch microphone") },
                        text = {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 320.dp)
                                    .verticalScroll(rememberScrollState())
                            ) {
                                microphoneOptions.forEach { input ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { selectedMicrophoneId = input.id }
                                            .padding(vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        RadioButton(
                                            selected = selectedMicrophoneId == input.id,
                                            onClick = { selectedMicrophoneId = input.id }
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            text = input.displayName,
                                            style = MaterialTheme.typography.bodyLarge
                                        )
                                    }
                                }
                            }
                        },
                        confirmButton = {
                            TextButton(
                                onClick = {
                                    val selected = microphoneOptions
                                        .firstOrNull { it.id == selectedMicrophoneId }
                                        ?: MicrophoneInput.DEFAULT
                                    coroutineScope.launch {
                                        val error = controller.switchMicrophone(selected)
                                        showMicrophonePicker = false
                                        showSnack(
                                            error ?: "Microphone: ${selected.displayName}"
                                        )
                                    }
                                }
                            ) {
                                Text("Switch")
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = { showMicrophonePicker = false }) {
                                Text("Cancel")
                            }
                        }
                    )
                }
}
}

/**
 * Paused-take controls. The recording itself is already finalized into a
 * review file at this point, so scrubbing never touches the microphone input.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ReviewControls(
    state: ReviewController.ReviewState,
    bookmarkCount: Int,
    pausedDueToInterruption: Boolean = false,
    onTogglePlay: () -> Unit,
    onSeek: (Long) -> Unit,
    onResume: () -> Unit,
    onSave: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.navigationBars)
            .clip(MaterialTheme.shapes.large)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // A take paused by a call / another app says so in words, not just via
        // the paused state or colour. The icon is decorative because the label
        // already carries the meaning for screen readers.
        if (pausedDueToInterruption) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Symbol(
                    R.drawable.info_24px,
                    size = 20.dp,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = stringResource(R.string.recording_paused_interruption),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(
                onClick = onTogglePlay,
                enabled = state.isReady,
                modifier = Modifier.size(48.dp)
            ) {
                Symbol(
                    if (state.isPlaying) R.drawable.pause_24px else R.drawable.play_arrow_24px,
                    desc = if (state.isPlaying) "Pause review playback" else "Play review playback",
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Text(
                text = formatElapsed(state.positionMs / 1000L),
                fontSize = 14.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Slider(
                value = if (state.durationMs > 0L) {
                    (state.positionMs.toFloat() / state.durationMs.toFloat()).coerceIn(0f, 1f)
                } else {
                    0f
                },
                onValueChange = { fraction ->
                    if (state.durationMs > 0L) {
                        onSeek((fraction * state.durationMs.toFloat()).toLong())
                    }
                },
                enabled = state.isReady,
                track = { sliderState ->
                    SliderDefaults.Track(
                        sliderState = sliderState,
                        modifier = Modifier.height(5.dp)
                    )
                },
                modifier = Modifier
                    .weight(1f)
                    .semantics {
                        contentDescription =
                            "Review position ${formatElapsed(state.positionMs / 1000L)} " +
                                "of ${formatElapsed(state.durationMs / 1000L)}"
                    }
            )
            Text(
                text = formatElapsed(state.durationMs / 1000L),
                fontSize = 14.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // Both actions share the available width on normal phones and tablets.
        // On a very narrow window they stack instead, so a label is never
        // squeezed until its glyphs clip or wrap into the icon.
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            if (maxWidth < 320.dp) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ResumeActionButton(Modifier.fillMaxWidth(), onResume)
                    SaveActionButton(Modifier.fillMaxWidth(), onSave)
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ResumeActionButton(Modifier.weight(1f), onResume)
                    SaveActionButton(Modifier.weight(1f), onSave)
                }
            }
        }

        if (bookmarkCount > 0) {
            Text(
                text = "$bookmarkCount bookmark${if (bookmarkCount == 1) "" else "s"} saved",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ExpressiveActionButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    containerColor: androidx.compose.ui.graphics.Color,
    contentColor: androidx.compose.ui.graphics.Color,
    height: androidx.compose.ui.unit.Dp = 56.dp,
    enabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    var tapGeneration by remember { mutableIntStateOf(0) }
    var tapped by remember { mutableStateOf(false) }
    val reducedMotion = LocalReducedMotion.current
    val tapFeedbackMillis = tapFeedbackDurationMillis()
    LaunchedEffect(tapGeneration) {
        if (tapGeneration > 0 && !reducedMotion) {
            tapped = true
            delay(tapFeedbackMillis)
            tapped = false
        }
    }
    val visualPressed = pressed || tapped
    val restCorner = height / 2
    val pressedCorner = (height / 2 - 8.dp).coerceAtLeast(0.dp)
    val cornerRadius by animateDpAsState(
        targetValue = if (visualPressed && enabled) pressedCorner else restCorner,
        animationSpec = standardSpring(),
        label = "expressive button corner radius",
    )
    val contentScale by animateFloatAsState(
        targetValue = ExpressiveMotion.pressScale(visualPressed, enabled),
        animationSpec = pressSpring(),
        label = "expressive button content scale",
    )
    val extraPadding by animateDpAsState(
        targetValue = if (visualPressed && enabled) 16.dp else 0.dp,
        animationSpec = standardSpring(),
        label = "expressive button horizontal padding",
    )

    Button(
        onClick = {
            tapGeneration++
            onClick()
        },
        enabled = enabled,
        shape = RoundedCornerShape(cornerRadius),
        colors = ButtonDefaults.buttonColors(
            containerColor = containerColor,
            contentColor = contentColor,
        ),
        interactionSource = interactionSource,
        contentPadding = PaddingValues(horizontal = 24.dp + extraPadding, vertical = 12.dp),
        modifier = modifier
            .height(height)
            .fillMaxWidth(),
    ) {
        Box(
            modifier = Modifier.graphicsLayer {
                scaleX = contentScale
                scaleY = contentScale
            },
        ) {
            content()
        }
    }
}

@Composable
private fun ResumeActionButton(modifier: Modifier = Modifier, onClick: () -> Unit) {
    ExpressiveActionButton(
        onClick = onClick,
        modifier = modifier.heightIn(min = 56.dp),
        containerColor = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
    ) {
        ReviewActionButtonContent(R.drawable.fiber_manual_record_24px, "Resume recording")
    }
}

@Composable
private fun SaveActionButton(modifier: Modifier = Modifier, onClick: () -> Unit) {
    ExpressiveActionButton(
        onClick = onClick,
        modifier = modifier.heightIn(min = 56.dp),
        containerColor = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
    ) {
        ReviewActionButtonContent(R.drawable.check, "Save & exit")
    }
}

/**
 * Shared icon + label content for the paused-take actions. The icon keeps its
 * size, the label owns the remaining width and may wrap to two lines, and the
 * whole group stays vertically centred even when the button grows taller.
 */
@Composable
private fun ReviewActionButtonContent(icon: Int, label: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(20.dp), contentAlignment = Alignment.Center) {
            Symbol(icon, size = 20.dp)
        }
        Spacer(Modifier.width(8.dp))
        Text(
            text = label,
            modifier = Modifier.weight(1f),
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            softWrap = true,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun Waveform(amplitudes: List<Float>) {
    val display = remember { mutableStateListOf<Float>() }
    val colorBar = MaterialTheme.colorScheme.primary
    val reducedMotion = LocalReducedMotion.current

    LaunchedEffect(amplitudes.size) {
        if (display.size < amplitudes.size) {
            repeat(amplitudes.size - display.size) { display.add(0f) }
        } else if (display.size > amplitudes.size) {
            for (i in display.size - 1 downTo amplitudes.size) display.removeAt(i)
        }
    }

    LaunchedEffect(amplitudes, reducedMotion) {
        if (reducedMotion) {
            // No easing: the bars follow the input level directly.
            if (display.size < amplitudes.size) {
                repeat(amplitudes.size - display.size) { display.add(0f) }
            } else if (display.size > amplitudes.size) {
                for (i in display.size - 1 downTo amplitudes.size) display.removeAt(i)
            }
            for (i in amplitudes.indices) display[i] = amplitudes[i]
            return@LaunchedEffect
        }

        val frameDelay = 16L // 60 fps
        val followFactor = 0.15f

        while (isActive) {
            val target = amplitudes
            if (display.size < target.size) {
                repeat(target.size - display.size) { display.add(0f) }
            }

            for (i in target.indices) {
                val curr = display.getOrNull(i) ?: 0f
                val next = curr * (1 - followFactor) + target[i] * followFactor
                if (i < display.size) display[i] = next else display.add(next)
            }

            delay(frameDelay)
        }
    }

    Canvas(modifier = Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val count = display.size.coerceAtLeast(1)
        val barWidth = (w / count).coerceAtLeast(2f)
        val gap = (barWidth * 0.2f).coerceAtMost(6f)
        val actualBar = barWidth - gap

        for (i in 0 until count) {
            val amp = display.getOrNull(i) ?: 0f
            // Peaks are already normalized to 0..1, so no extra gain is needed.
            // Keep some headroom so loud input does not saturate every bar.
            val scale = 0.72f
            val barHeight = (amp * scale).coerceIn(0f, 1f) * h

            val left = i * barWidth + gap / 2f
            val top = (h - barHeight) / 2f

            drawRoundRect(
                color = colorBar,
                topLeft = Offset(left, top),
                size = Size(actualBar, barHeight),
                cornerRadius = CornerRadius(x = actualBar / 2f, y = actualBar / 2f)
            )
        }
    }
}

private fun formatElapsed(seconds: Long): String {
    val h = seconds / 3600
    val m = (seconds % 3600) / 60
    val s = seconds % 60
    return if (h > 0) String.format("%02d:%02d:%02d", h, m, s) else String.format("%02d:%02d", m, s)
}

