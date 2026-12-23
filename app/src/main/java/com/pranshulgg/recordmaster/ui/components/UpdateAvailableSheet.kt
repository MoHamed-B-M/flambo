package com.pranshulgg.recordmaster.ui.components

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pranshulgg.recordmaster.R
import com.pranshulgg.recordmaster.core.data.RemoteConfig
import com.pranshulgg.recordmaster.core.updates.ApkDownloadState
import com.pranshulgg.recordmaster.core.updates.ApkDownloadStatus
import com.pranshulgg.recordmaster.core.updates.AvailableUpdate
import com.pranshulgg.recordmaster.core.updates.ReleaseNotesResolver
import dev.jeziellago.compose.markdowntext.MarkdownText
import java.util.Locale

/**
 * Material 3 expressive sheet that presents an available GitHub release and
 * exposes the download/install actions.
 *
 * Phase 4 keeps this component purely declarative: the caller owns the manager
 * state and supplies callbacks, so the same sheet can be previewed, driven by
 * a real `ApkDownloadManager`, or driven by a fake in tests.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun UpdateAvailableSheet(
    update: AvailableUpdate,
    downloadState: ApkDownloadState,
    onDismiss: () -> Unit,
    onDownload: () -> Unit,
    onInstall: () -> Unit,
    onDelete: () -> Unit,
    onCancel: () -> Unit = {},
    releaseNotesConfig: RemoteConfig = RemoteConfig.DEFAULT,
) {
    val context = LocalContext.current
    var showReleaseNotes by remember { mutableStateOf(false) }
    val resolvedNotes = remember(update.releaseNotes, update.latestVersion, releaseNotesConfig) {
        ReleaseNotesResolver.resolve(
            rawNotes = update.releaseNotes,
            versionTag = update.latestVersion,
            config = releaseNotesConfig,
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        dragHandle = { UpdateSheetDragHandle() },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(bottom = 28.dp),
        ) {
            UpdateSheetHeader(
                update = update,
                showTrash = downloadState.file != null,
                onDelete = onDelete,
            )

            Spacer(Modifier.height(16.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // ABI chip — informational, so it is a static pill rather than
                // a toggle that looks interactive but does nothing.
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                ) {
                    Text(
                        text = update.asset.abi,
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }

                FilterChip(
                    selected = showReleaseNotes,
                    onClick = { showReleaseNotes = !showReleaseNotes },
                    label = { Text("What's new") },
                    trailingIcon = {
                        Icon(
                            painter = painterResource(R.drawable.chevron_right_24px),
                            contentDescription = null,
                            modifier = Modifier
                                .size(16.dp)
                                .rotate(if (showReleaseNotes) -90f else 90f),
                        )
                    },
                )
            }

            Spacer(Modifier.height(12.dp))

            AnimatedVisibility(visible = showReleaseNotes) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                ) {
                    Column(Modifier.padding(16.dp)) {
                        Text(
                            text = "What changed on ${update.latestVersion}",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(Modifier.height(8.dp))
                        val notes = resolvedNotes.text.ifBlank {
                            "No release notes were provided for this version."
                        }
                        when (resolvedNotes.mode) {
                            RemoteConfig.MODE_MARKDOWN -> MarkdownText(
                                markdown = notes,
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    lineHeight = 22.sp,
                                ),
                                linkColor = MaterialTheme.colorScheme.primary,
                            )
                            RemoteConfig.MODE_RAW -> Text(
                                text = notes,
                                style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 22.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            else -> CleanReleaseNotes(notes)
                        }
                    }
                }
            }

            downloadState.file?.let { file ->
                Spacer(Modifier.height(16.dp))
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.storage_24px),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "To Be Installed -",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = file.name,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = formatUpdateBytes(file.length()),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(20.dp))

            UpdatePrimaryAction(
                state = downloadState,
                onDownload = onDownload,
                onInstall = onInstall,
                onCancel = onCancel,
            )

            if (downloadState.status == ApkDownloadStatus.FAILED &&
                !downloadState.error.isNullOrBlank()
            ) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = downloadState.error.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            Spacer(Modifier.height(8.dp))

            TextButton(
                onClick = {
                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(update.htmlUrl))
                    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    runCatching { context.startActivity(intent) }
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("View release on GitHub")
                Spacer(Modifier.width(6.dp))
                Icon(
                    painter = painterResource(R.drawable.chevron_right_24px),
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

@Composable
private fun UpdateSheetDragHandle() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 22.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .width(32.dp)
                .height(4.dp)
                .background(
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                    shape = RoundedCornerShape(50.dp),
                ),
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun UpdateSheetHeader(
    update: AvailableUpdate,
    showTrash: Boolean,
    onDelete: () -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        // Generous corner radius on a square tile reads as a squircle without
        // pulling in a third-party shape library.
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHighest),
            contentAlignment = Alignment.Center,
        ) {
            // Use the rasterized launcher icon, not R.mipmap.ic_launcher:
            // on API 26+ that resource resolves to an AdaptiveIconDrawable,
            // which Compose's painterResource cannot decode.
            Image(
                painter = painterResource(R.drawable.main_app_icon),
                contentDescription = "Flambo app icon",
                modifier = Modifier.size(56.dp),
            )
        }

        Spacer(Modifier.width(16.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "Update available!",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Flambo ${update.latestVersion} is ready for your device",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        if (showTrash) {
            IconButton(
                onClick = onDelete,
                shapes = IconButtonDefaults.shapes(),
                colors = IconButtonDefaults.iconButtonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
            ) {
                Icon(
                    painter = painterResource(R.drawable.delete_24px),
                    contentDescription = "Delete downloaded update",
                )
            }
        }
    }
}

@Composable
private fun UpdatePrimaryAction(
    state: ApkDownloadState,
    onDownload: () -> Unit,
    onInstall: () -> Unit,
    onCancel: () -> Unit,
) {
    val buttonModifier = Modifier
        .fillMaxWidth()
        .height(56.dp)
    val buttonShape = RoundedCornerShape(28.dp)

    when (state.status) {
        ApkDownloadStatus.DOWNLOADING -> {
            val progressPercent = (state.progress * 100).toInt()
            val contentColor = MaterialTheme.colorScheme.onPrimaryContainer
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(72.dp),
                shape = buttonShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                contentColor = contentColor,
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(
                        text = "Downloading $progressPercent%",
                        style = MaterialTheme.typography.labelLarge,
                        color = contentColor,
                    )
                    Spacer(Modifier.height(8.dp))
                    LinearProgressIndicator(
                        progress = { (progressPercent / 100f).coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(50.dp)),
                        color = contentColor,
                        trackColor = contentColor.copy(alpha = 0.22f),
                    )
                }
            }
            TextButton(
                onClick = onCancel,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Cancel download")
            }
        }

        ApkDownloadStatus.INSTALLING -> {
            Button(
                onClick = {},
                enabled = false,
                modifier = buttonModifier,
                shape = buttonShape,
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    strokeWidth = 2.dp,
                )
                Spacer(Modifier.width(12.dp))
                Text("Installing…")
            }
        }

        ApkDownloadStatus.DOWNLOADED -> {
            Button(
                onClick = onInstall,
                modifier = buttonModifier,
                shape = buttonShape,
            ) {
                Text("Install update")
            }
        }

        ApkDownloadStatus.FAILED -> {
            Button(
                onClick = onDownload,
                modifier = buttonModifier,
                shape = buttonShape,
            ) {
                Text("Retry download")
            }
        }

        ApkDownloadStatus.IDLE -> {
            Button(
                onClick = onDownload,
                modifier = buttonModifier,
                shape = buttonShape,
            ) {
                Text("Download update")
            }
        }
    }
}

private fun formatUpdateBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    val units = arrayOf("B", "KB", "MB", "GB")
    var value = bytes.toDouble()
    var unit = 0
    while (value >= 1024.0 && unit < units.lastIndex) {
        value /= 1024.0
        unit++
    }
    return if (unit == 0) {
        "${value.toLong()} ${units[unit]}"
    } else {
        String.format(Locale.US, "%.1f %s", value, units[unit])
    }
}

/** Clean view-mode release notes with readable line height, paragraph gaps, and hanging bullets. */
@Composable
private fun CleanReleaseNotes(notes: String) {
    val bodyStyle = MaterialTheme.typography.bodyMedium.copy(
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        lineHeight = 22.sp,
    )
    val paragraphs = remember(notes) {
        notes.split(Regex("\\n\\s*\\n"))
            .map { it.trim() }
            .filter { it.isNotEmpty() }
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        paragraphs.forEach { paragraph ->
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                paragraph.lines().filter { it.isNotBlank() }.forEach { line ->
                    if (line.startsWith("• ")) {
                        Row(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = "•",
                                style = bodyStyle,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(start = 2.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = line.removePrefix("• ").trim(),
                                style = bodyStyle,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    } else {
                        Text(text = line.trim(), style = bodyStyle)
                    }
                }
            }
        }
    }
}
