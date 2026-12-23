package com.pranshulgg.recordmaster.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.pranshulgg.recordmaster.BuildConfig
import com.pranshulgg.recordmaster.RecordMasterApp
import com.pranshulgg.recordmaster.core.data.RemoteConfig
import com.pranshulgg.recordmaster.core.data.RemoteConfigJson
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

private val MODES = listOf(
    RemoteConfig.MODE_CLEAN_TEXT to "Clean text",
    RemoteConfig.MODE_RAW to "Raw",
    RemoteConfig.MODE_MARKDOWN to "Markdown",
)

/**
 * Debug tool for testing update-sheet release-note formatting without pushing a
 * remote config change or building a new APK. Writes only the active remote
 * config JSON, so feature flags and announcements are untouched.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReleaseNotesDebugDialog(
    app: RecordMasterApp,
    scope: CoroutineScope,
    showMessage: suspend (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val activeJson by app.prefs.activeRemoteConfigJsonFlow.collectAsState(initial = "")
    val activeConfig = remember(activeJson) { RemoteConfigJson.fromJson(activeJson) }
    var mode by remember { mutableStateOf(activeConfig.normalizedReleaseNotesMode) }
    var overrideText by remember {
        mutableStateOf(activeConfig.releaseNotesOverrides[BuildConfig.VERSION_NAME].orEmpty())
    }

    LaunchedEffect(activeConfig.normalizedReleaseNotesMode, activeConfig.releaseNotesOverrides[BuildConfig.VERSION_NAME]) {
        mode = activeConfig.normalizedReleaseNotesMode
        overrideText = activeConfig.releaseNotesOverrides[BuildConfig.VERSION_NAME].orEmpty()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Test release notes formatting") },
        text = {
            Column {
                Text(
                    text = "Apply a preview locally to see how the update sheet renders release notes. " +
                        "The next applied remote config replaces this preview.",
                    style = MaterialTheme.typography.bodySmall,
                )
                Spacer(Modifier.height(12.dp))
                Text("Formatting mode", style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
                    MODES.forEach { (id, label) ->
                        FilterChip(
                            selected = mode == id,
                            onClick = { mode = id },
                            label = { Text(label) },
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = overrideText,
                    onValueChange = { overrideText = it },
                    label = { Text("Override notes for ${BuildConfig.VERSION_NAME} (optional)") },
                    placeholder = { Text("Plain text shown instead of GitHub notes") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Active cleanup rules: ${activeConfig.releaseNotesCleanupRules.size}",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    scope.launch {
                        val overrides = if (overrideText.isBlank()) {
                            activeConfig.releaseNotesOverrides - BuildConfig.VERSION_NAME
                        } else {
                            activeConfig.releaseNotesOverrides + (BuildConfig.VERSION_NAME to overrideText.trim())
                        }
                        val preview = activeConfig.copy(
                            releaseNotesMode = mode,
                            releaseNotesOverrides = overrides,
                        )
                        app.prefs.setActiveRemoteConfigJson(RemoteConfigJson.toJson(preview))
                        showMessage("Release notes preview applied · $mode")
                    }
                    onDismiss()
                }
            ) { Text("Apply preview") }
        },
        dismissButton = {
            TextButton(
                onClick = {
                    scope.launch {
                        app.prefs.setActiveRemoteConfigJson(
                            RemoteConfigJson.toJson(RemoteConfigJson.fromAsset(context))
                        )
                        showMessage("Release notes restored to bundled defaults")
                    }
                    onDismiss()
                }
            ) { Text("Reset") }
        },
    )
}
