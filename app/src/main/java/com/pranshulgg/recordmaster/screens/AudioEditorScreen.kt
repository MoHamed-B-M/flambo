package com.pranshulgg.recordmaster.screens

import android.content.Context
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pranshulgg.recordmaster.RecordMasterApp
import com.pranshulgg.recordmaster.R
import com.pranshulgg.recordmaster.core.audio.FinalAudioEncoder
import com.pranshulgg.recordmaster.core.audio.WavAudio
import com.pranshulgg.recordmaster.core.data.AudioFileStore
import com.pranshulgg.recordmaster.core.data.Recording
import com.pranshulgg.recordmaster.core.domain.RecordingFormat
import com.pranshulgg.recordmaster.core.editor.AudioDecoder
import com.pranshulgg.recordmaster.core.editor.EditCapabilityPlanner
import com.pranshulgg.recordmaster.core.editor.EditHistory
import com.pranshulgg.recordmaster.core.editor.EditSession
import com.pranshulgg.recordmaster.core.editor.EditSource
import com.pranshulgg.recordmaster.core.editor.EditTimeline
import com.pranshulgg.recordmaster.core.editor.EditorExportPlanner
import com.pranshulgg.recordmaster.core.editor.ExportConfig
import com.pranshulgg.recordmaster.core.editor.PcmTimelineRenderer
import com.pranshulgg.recordmaster.core.editor.TimelineClip
import com.pranshulgg.recordmaster.core.editor.WaveformPeaks
import com.pranshulgg.recordmaster.core.metadata.MetadataHelper
import com.pranshulgg.recordmaster.core.playback.PlaybackController
import com.pranshulgg.recordmaster.ui.components.Symbol
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import kotlin.math.roundToInt

/** Built-in editor for app recordings and files opened from other apps. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AudioEditorScreen(
    path: String,
    onDone: () -> Unit,
    snackbarHostState: SnackbarHostState,
    playback: PlaybackController
) {
    val context = LocalContext.current
    val app = context.applicationContext as RecordMasterApp
    val scope = rememberCoroutineScope()
    val playbackState by playback.state.collectAsState()

    var session by remember { mutableStateOf<EditSession?>(null) }
    var history by remember { mutableStateOf<EditHistory?>(null) }
    var previewFile by remember { mutableStateOf<File?>(null) }
    var peaks by remember { mutableStateOf<FloatArray?>(null) }
    var busy by remember { mutableStateOf(true) }
    var message by remember { mutableStateOf<String?>(null) }

    var selectionStart by remember { mutableLongStateOf(0L) }
    var selectionEnd by remember { mutableLongStateOf(0L) }
    var format by remember { mutableStateOf(RecordingFormat.DEFAULT) }
    var channels by remember { mutableIntStateOf(1) }
    var clipSpeed by remember { mutableFloatStateOf(1f) }
    var clipGain by remember { mutableFloatStateOf(0f) }
    var showAdvanced by remember { mutableStateOf(false) }

    val duration = session?.let(EditTimeline::durationMs) ?: 0L
    val maxMs = maxOf(1L, duration)
    val canEdit = session != null && !busy && duration > 0L
    val coverArtPath = session?.coverArtPath

    fun commit(next: EditSession) {
        val active = history ?: return
        active.commit(next)
        session = active.current
        val newDuration = EditTimeline.durationMs(active.current)
        selectionStart = selectionStart.coerceIn(0L, newDuration)
        selectionEnd = selectionEnd.coerceIn(selectionStart, newDuration)
    }

    val pickAdditional = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val current = session ?: return@rememberLauncherForActivityResult
        scope.launch {
            try {
                val source = stageSource(context, uri, current)
                if (source == null) {
                    message = "Couldn't decode that audio file."
                    return@launch
                }
                val withSource = current.copy(sources = current.sources + source)
                val next = EditTimeline.insert(
                    withSource,
                    atMs = selectionStart.coerceIn(0L, duration),
                    sourceId = source.id,
                    sourceInMs = 0L,
                    sourceOutMs = source.durationMs
                )
                commit(next)
            } catch (e: Exception) {
                message = e.message ?: "Couldn't insert audio."
            }
        }
    }

    val pickMerge = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val current = session ?: return@rememberLauncherForActivityResult
        scope.launch {
            try {
                val source = stageSource(context, uri, current)
                if (source == null) {
                    message = "Couldn't decode that audio file."
                    return@launch
                }
                val incoming = EditSession(
                    sources = listOf(source),
                    clips = listOf(
                        TimelineClip(
                            id = "merge_${source.id}",
                            sourceId = source.id,
                            startMs = 0L,
                            sourceInMs = 0L,
                            durationMs = source.durationMs
                        )
                    ),
                    output = current.output
                )
                commit(EditTimeline.append(current, incoming))
            } catch (e: Exception) {
                message = e.message ?: "Couldn't merge audio."
            }
        }
    }

    val pickArtwork = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val current = session ?: return@rememberLauncherForActivityResult
        scope.launch {
            try {
                val staged = withContext(Dispatchers.IO) { stageArtwork(context, uri) }
                if (staged == null) {
                    message = "Use a JPEG or PNG image for cover art."
                    return@launch
                }
                commit(current.copy(coverArtPath = staged))
            } catch (e: Exception) {
                message = e.message ?: "Couldn't add cover art."
            }
        }
    }

    LaunchedEffect(path) {
        busy = true
        try {
            val loaded = withContext(Dispatchers.IO) {
                val staged = File(path)
                val wav = if (staged.extension.equals("wav", ignoreCase = true)) {
                    staged
                } else {
                    val decoded = File(
                        context.cacheDir,
                        "editor_sessions/${System.currentTimeMillis()}_source.wav"
                    )
                    if (AudioDecoder.decode(staged, decoded) == null) {
                        throw IllegalStateException("This audio format can't be edited on this device.")
                    }
                    decoded
                }
                val info = WavAudio.inspect(wav)
                    ?: throw IllegalStateException("This audio file isn't a supported PCM WAV.")
                val frames = info.dataBytes / (info.channels * 2L)
                val sourceDuration = frames * 1_000L / info.sampleRate
                val source = EditSource(
                    id = "primary",
                    displayName = staged.nameWithoutExtension,
                    file = wav,
                    sampleRate = info.sampleRate,
                    channels = info.channels,
                    durationMs = sourceDuration
                )
                EditSession(
                    sources = listOf(source),
                    clips = listOf(
                        TimelineClip("clip_primary", source.id, 0L, 0L, sourceDuration)
                    ),
                    output = ExportConfig()
                )
            }
            session = loaded
            history = EditHistory(loaded)
            selectionStart = 0L
            selectionEnd = EditTimeline.durationMs(loaded)
            playback.stopIfCurrent(path)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            message = e.message ?: "Couldn't open this audio file."
        } finally {
            busy = false
        }
    }

    LaunchedEffect(session) {
        val current = session ?: return@LaunchedEffect
        busy = true
        try {
            val rendered = withContext(Dispatchers.IO) {
                val file = File(
                    context.cacheDir,
                    "editor_sessions/${System.currentTimeMillis()}_preview.wav"
                )
                PcmTimelineRenderer.render(current, file)
                file to WaveformPeaks.fromWav(file, 120)
            }
            previewFile = rendered.first
            peaks = rendered.second
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            message = e.message ?: "Couldn't render the preview."
        } finally {
            busy = false
        }
    }

    LaunchedEffect(message) {
        val text = message ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(text)
        message = null
    }

    val progress = if (previewFile != null &&
        playbackState.currentPath == previewFile?.absolutePath &&
        playbackState.durationMs > 0L
    ) {
        (playbackState.positionMs.toFloat() / playbackState.durationMs).coerceIn(0f, 1f)
    } else {
        0f
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = session?.sources?.firstOrNull()?.displayName ?: "Audio editor",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                subtitle = { Text(if (busy) "Rendering…" else formatTime(duration)) },
                navigationIcon = {
                    androidx.compose.material3.IconButton(onClick = onDone) {
                        Symbol(
                            R.drawable.arrow_back_24px,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                },
                actions = {
                    androidx.compose.material3.IconButton(
                        enabled = canEdit,
                        onClick = { pickArtwork.launch("image/*") }
                    ) {
                        Symbol(
                            R.drawable.image_24px,
                            desc = "Add cover art",
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(180.dp)
                    .background(
                        MaterialTheme.colorScheme.surfaceContainer,
                        RoundedCornerShape(28.dp)
                    )
            ) {
                Waveform(
                    peaks = peaks,
                    durationMs = duration,
                    selectionStart = selectionStart,
                    selectionEnd = selectionEnd,
                    progress = progress,
                    modifier = Modifier.fillMaxSize()
                )
                if (busy) {
                    CircularProgressIndicator(
                        modifier = Modifier.align(Alignment.Center)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(formatTime(selectionStart), style = MaterialTheme.typography.labelLarge)
                Text("Selection", style = MaterialTheme.typography.labelLarge)
                Text(formatTime(selectionEnd), style = MaterialTheme.typography.labelLarge)
            }

            Slider(
                value = selectionStart.toFloat().coerceIn(0f, maxMs.toFloat()),
                onValueChange = {
                    selectionStart = it.roundToInt().toLong().coerceAtMost(selectionEnd)
                },
                valueRange = 0f..maxMs.toFloat(),
                enabled = canEdit
            )
            Slider(
                value = selectionEnd.toFloat().coerceIn(0f, maxMs.toFloat()),
                onValueChange = {
                    selectionEnd = it.roundToInt().toLong().coerceAtLeast(selectionStart)
                },
                valueRange = 0f..maxMs.toFloat(),
                enabled = canEdit
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    enabled = canEdit,
                    onClick = {
                        val current = session ?: return@Button
                        val clip = clipForRange(current, selectionStart, selectionEnd)
                        if (clip != null) {
                            commit(
                                EditTimeline.trim(
                                    current,
                                    clip.id,
                                    selectionStart,
                                    selectionEnd
                                )
                            )
                        }
                    }
                ) { Text("Trim") }

                OutlinedButton(
                    enabled = canEdit,
                    onClick = {
                        val current = session ?: return@OutlinedButton
                        if (selectionEnd > selectionStart) {
                            commit(EditTimeline.cut(current, selectionStart, selectionEnd))
                        }
                    }
                ) { Text("Cut") }

                OutlinedButton(
                    enabled = history?.canUndo == true,
                    onClick = { history?.undo()?.let { session = it } }
                ) { Text("Undo") }

                OutlinedButton(
                    enabled = history?.canRedo == true,
                    onClick = { history?.redo()?.let { session = it } }
                ) { Text("Redo") }

                OutlinedButton(
                    enabled = canEdit,
                    onClick = { pickAdditional.launch("audio/*") }
                ) { Text("Insert") }

                OutlinedButton(
                    enabled = canEdit,
                    onClick = { pickMerge.launch("audio/*") }
                ) { Text("Merge") }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    enabled = previewFile != null,
                    onClick = {
                        val file = previewFile ?: return@Button
                        if (playbackState.currentPath == file.absolutePath && playbackState.isPlaying) {
                            playback.pause()
                        } else {
                            playback.play(file.absolutePath, "Editor preview")
                        }
                    }
                ) {
                    Text(if (playbackState.isPlaying) "Pause" else "Preview")
                }
                OutlinedButton(onClick = { playback.stop() }) { Text("Stop") }
                Text(
                    text = formatTime(playbackState.positionMs),
                    style = MaterialTheme.typography.labelLarge
                )
            }

            OutlinedButton(onClick = { showAdvanced = !showAdvanced }) {
                Text(if (showAdvanced) "Hide advanced" else "Speed & gain")
            }

            if (showAdvanced) {
                Text("Speed", style = MaterialTheme.typography.titleSmall)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(0.75f, 1f, 1.25f, 1.5f, 2f).forEach { value ->
                        FilterChip(
                            selected = clipSpeed == value,
                            onClick = {
                                clipSpeed = value
                                val current = session ?: return@FilterChip
                                val clip = clipForRange(current, selectionStart, selectionEnd)
                                if (clip != null) {
                                    commit(EditTimeline.setSpeed(current, clip.id, value))
                                }
                            },
                            label = { Text("${value}x") }
                        )
                    }
                }

                Text("Gain", style = MaterialTheme.typography.titleSmall)
                Slider(
                    value = clipGain,
                    onValueChange = {
                        clipGain = it
                        val current = session ?: return@Slider
                        val clip = clipForRange(current, selectionStart, selectionEnd)
                        if (clip != null) {
                            commit(EditTimeline.setGain(current, clip.id, it))
                        }
                    },
                    valueRange = -12f..12f,
                    enabled = canEdit
                )
                val gainLabel = "${if (clipGain >= 0f) "+" else ""}${"%.1f".format(Locale.US, clipGain)} dB"
                Text(
                    text = gainLabel,
                    style = MaterialTheme.typography.labelMedium
                )
            }

            Text("Output", style = MaterialTheme.typography.titleSmall)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                RecordingFormat.entries.forEach { option ->
                    FilterChip(
                        selected = format == option,
                        onClick = { format = option },
                        label = { Text(option.shortLabel) }
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = channels == 1,
                    onClick = { channels = 1 },
                    label = { Text("Mono") }
                )
                FilterChip(
                    selected = channels == 2,
                    onClick = { channels = 2 },
                    label = { Text("Stereo") }
                )
            }

            if (coverArtPath != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Cover art: ${File(coverArtPath).name}",
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedButton(
                        enabled = canEdit,
                        onClick = {
                            val current = session ?: return@OutlinedButton
                            commit(current.copy(coverArtPath = null))
                        }
                    ) { Text("Remove") }
                }
            }

            Button(
                modifier = Modifier.fillMaxWidth(),
                enabled = canEdit,
                onClick = {
                    val current = session ?: return@Button
                    scope.launch {
                        try {
                            busy = true
                            val saved = withContext(Dispatchers.IO) {
                                export(context, app, current.copy(output = current.output.copy(format = format, channels = channels)))
                            }
                            app.syncStorage()
                            message = "Saved ${saved.name}"
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            message = e.message ?: "Couldn't export this edit."
                        } finally {
                            busy = false
                        }
                    }
                }
            ) {
                Text("Save copy as ${format.shortLabel}")
            }
        }
    }
}

@Composable
private fun Waveform(
    peaks: FloatArray?,
    durationMs: Long,
    selectionStart: Long,
    selectionEnd: Long,
    progress: Float,
    modifier: Modifier = Modifier
) {
    val primary = MaterialTheme.colorScheme.primary
    val onSurfaceVariant = MaterialTheme.colorScheme.onSurfaceVariant
    Canvas(modifier = modifier) {
        val bars = peaks ?: return@Canvas
        if (bars.isEmpty() || durationMs <= 0L) return@Canvas
        val barWidth = size.width / bars.size
        val startFraction = selectionStart.toFloat() / durationMs
        val endFraction = selectionEnd.toFloat() / durationMs

        drawRect(
            color = primary.copy(alpha = 0.12f),
            topLeft = Offset(size.width * startFraction, 0f),
            size = Size(size.width * (endFraction - startFraction), size.height)
        )

        bars.forEachIndexed { index, amplitude ->
            val x = index * barWidth + barWidth / 2f
            val height = size.height * amplitude.coerceIn(0.02f, 1f) * 0.82f
            val selected = index.toFloat() / bars.size in startFraction..endFraction
            drawLine(
                color = if (selected) primary else onSurfaceVariant.copy(alpha = 0.55f),
                start = Offset(x, (size.height - height) / 2f),
                end = Offset(x, (size.height + height) / 2f),
                strokeWidth = (barWidth * 0.62f).coerceAtLeast(1f)
            )
        }

        drawLine(
            color = primary,
            start = Offset(size.width * progress, 0f),
            end = Offset(size.width * progress, size.height),
            strokeWidth = 2.dp.toPx()
        )
    }
}

private fun formatTime(ms: Long): String {
    val total = ms.coerceAtLeast(0L)
    return String.format(
        Locale.US,
        "%02d:%02d.%03d",
        total / 60_000L,
        (total / 1_000L) % 60L,
        total % 1_000L
    )
}

private fun clipForRange(session: EditSession, startMs: Long, endMs: Long): TimelineClip? =
    session.clips.firstOrNull { startMs >= it.startMs && endMs <= it.endMs }
        ?: session.clips.firstOrNull { startMs >= it.startMs && startMs < it.endMs }

private suspend fun stageSource(
    context: Context,
    uri: Uri,
    session: EditSession
): EditSource? = withContext(Dispatchers.IO) {
    val local = AudioFileStore.ensureLocalFile(context, uri.toString()) ?: return@withContext null
    val wav = if (local.extension.equals("wav", ignoreCase = true)) {
        local
    } else {
        val decoded = File(
            context.cacheDir,
            "editor_sessions/${System.currentTimeMillis()}_extra.wav"
        )
        if (AudioDecoder.decode(local, decoded) == null) return@withContext null
        decoded
    }
    val info = WavAudio.inspect(wav) ?: return@withContext null
    val frames = info.dataBytes / (info.channels * 2L)
    var id = "src_${System.currentTimeMillis()}"
    while (session.sources.any { it.id == id }) id += "_"
    EditSource(
        id = id,
        displayName = AudioFileStore.displayName(context, uri.toString()),
        file = wav,
        sampleRate = info.sampleRate,
        channels = info.channels,
        durationMs = frames * 1_000L / info.sampleRate
    )
}

private suspend fun stageArtwork(context: Context, uri: Uri): String? = withContext(Dispatchers.IO) {
    val mime = context.contentResolver.getType(uri)
    val extension = when (mime) {
        "image/png" -> "png"
        "image/jpeg", "image/jpg" -> "jpg"
        else -> return@withContext null
    }
    val name = AudioFileStore.displayName(context, uri.toString())
        .substringBeforeLast('.')
        .ifBlank { "cover" }
        .replace(Regex("[/\\\\:*?\"<>|]"), "_")
    val dir = File(context.cacheDir, "editor_sessions").apply { mkdirs() }
    val target = File(dir, "cover_${System.currentTimeMillis()}_$name.$extension")
    context.contentResolver.openInputStream(uri)?.use { input ->
        target.outputStream().use { output -> input.copyTo(output) }
    } ?: return@withContext null
    target.absolutePath.takeIf { target.length() > 0L }
}

private suspend fun export(context: Context, app: RecordMasterApp, session: EditSession): File {
    val errors = EditCapabilityPlanner.plan(session, Build.VERSION.SDK_INT)
    if (errors.isNotEmpty()) throw IllegalStateException(errors.first())

    val rendered = File(
        context.cacheDir,
        "editor_sessions/${System.currentTimeMillis()}_export.wav"
    )
    PcmTimelineRenderer.render(session, rendered)

    val name = EditorExportPlanner.outputName(
        "edit_${System.currentTimeMillis()}",
        session.output.format
    )
    val target = File(app.repository.recordingsDir(), name)
    val encoding = EditorExportPlanner.finalEncoding(session.output.format)
    if (encoding == com.pranshulgg.recordmaster.core.record.FinalAudioEncoding.NONE) {
        rendered.copyTo(target, overwrite = true)
    } else if (!FinalAudioEncoder.encode(rendered, target, encoding, session.output.bitRate)) {
        throw IllegalStateException("Couldn't encode ${session.output.format.label}.")
    }

    if (!target.exists() || target.length() <= 0L) {
        throw IllegalStateException("Export produced an empty file.")
    }
    val artwork = session.coverArtPath
    if (artwork != null && !MetadataHelper.writeCoverArt(target, artwork)) {
        throw IllegalStateException("Couldn't add cover art to ${session.output.format.label}.")
    }
    app.repository.insert(
        Recording(
            title = target.nameWithoutExtension,
            filePath = target.absolutePath,
            durationMs = EditTimeline.durationMs(session),
            duration = EditTimeline.durationMs(session),
            createdAt = System.currentTimeMillis(),
            fileSize = target.length(),
            amplitudePeaks = ""
        )
    )
    return target
}
