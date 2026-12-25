package com.pranshulgg.recordmaster.screens.onboarding

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.pranshulgg.recordmaster.RecordMasterApp
import com.pranshulgg.recordmaster.core.data.SafFolderHelper
import com.pranshulgg.recordmaster.core.data.StorageAccess
import com.pranshulgg.recordmaster.core.data.StorageVolumes
import com.pranshulgg.recordmaster.ui.components.onboarding.ExpressiveOnboardingSwitch
import com.pranshulgg.recordmaster.ui.components.onboarding.OnboardingPalette
import kotlinx.coroutines.launch
import android.util.Log

/**
 * Step 4 of the redesigned flow: notification and storage access are granted
 * through real Android system prompts; automatic update checks are a preference.
 */
@Composable
fun PermissionsScreen(
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val app = remember(context) { context.applicationContext as RecordMasterApp }
    val scope = rememberCoroutineScope()

    fun hasNotificationPermission(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }

    fun hasAudioPermission(): Boolean = StorageAccess.hasAudioReadPermission(context)

    var notificationsGranted by remember { mutableStateOf(hasNotificationPermission()) }
    var audioGranted by remember { mutableStateOf(hasAudioPermission()) }
    var autoUpdateCheck by remember { mutableStateOf(false) }
    val folderUri by app.prefs.recordingsFolderUriFlow.collectAsState(initial = "")

    LaunchedEffect(Unit) {
        autoUpdateCheck = app.prefs.autoUpdateCheck()
    }

    val notificationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { notificationsGranted = hasNotificationPermission() }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        audioGranted = hasAudioPermission()
        Log.i("FolderScan", "onboardingAudioPermission: permission=${StorageAccess.audioReadPermission()} granted=$granted")
        scope.launch { app.indexSelectedFolder() }
    }

    val folderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree(),
    ) { uri ->
        if (uri != null) {
            val uriString = uri.toString()
            val permissionGranted = SafFolderHelper.takePersistablePermission(context, uri)
            Log.i("FolderScan", "onboardingFolderPicker: selected uri=$uriString isTreeUri=${uriString.startsWith("content://")} permissionGranted=$permissionGranted; triggering scan")
            scope.launch {
                app.prefs.setRecordingsFolderUri(uriString)
                app.recordingsFolderUri = uriString
                val indexed = app.indexSelectedFolder()
                Log.i("FolderScan", "onboardingFolderPicker: scan completed uri=$uriString imported=$indexed")
            }
            if (!hasAudioPermission()) {
                audioPermissionLauncher.launch(StorageAccess.audioReadPermission())
            }
        } else {
            Log.i("FolderScan", "onboardingFolderPicker: no folder selected (uri=null)")
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 28.dp)
            .padding(top = 16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "Permissions",
                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                color = OnboardingPalette.PrimaryText,
            )
            Text(
                text = "required",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = OnboardingPalette.Gold,
                modifier = Modifier.padding(start = 12.dp),
            )
        }

        Spacer(Modifier.height(8.dp))
        Text(
            text = "These let Flambo record, import, and keep you up to date.",
            style = MaterialTheme.typography.bodyMedium,
            color = OnboardingPalette.Body,
        )

        Spacer(Modifier.height(28.dp))

        Surface(
            shape = RoundedCornerShape(24.dp),
            color = OnboardingPalette.Card,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column {
                PermissionRow(
                    title = "Notifications",
                    subtitle = "Show recording status while Flambo records in the background.",
                    checked = notificationsGranted,
                    onToggle = {
                        if (!hasNotificationPermission() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    },
                )

                HorizontalDivider(
                    modifier = Modifier.padding(horizontal = 18.dp),
                    thickness = 1.dp,
                    color = OnboardingPalette.Divider,
                )

                PermissionRow(
                    title = "Storage access",
                    subtitle = "Choose a folder so existing recordings can be imported.",
                    checked = folderUri.isNotBlank(),
                    onToggle = { folderLauncher.launch(null) },
                )

                HorizontalDivider(
                    modifier = Modifier.padding(horizontal = 18.dp),
                    thickness = 1.dp,
                    color = OnboardingPalette.Divider,
                )

                PermissionRow(
                    title = "Audio file access",
                    subtitle = "Find and play existing audio files in shared storage.",
                    checked = audioGranted,
                    onToggle = {
                        if (!hasAudioPermission()) {
                            audioPermissionLauncher.launch(StorageAccess.audioReadPermission())
                        }
                    },
                )

                HorizontalDivider(
                    modifier = Modifier.padding(horizontal = 18.dp),
                    thickness = 1.dp,
                    color = OnboardingPalette.Divider,
                )

                PermissionRow(
                    title = "Automatic update check",
                    subtitle = "Check GitHub for stable releases.",
                    checked = autoUpdateCheck,
                    onToggle = {
                        val next = !autoUpdateCheck
                        autoUpdateCheck = next
                        scope.launch { app.prefs.setAutoUpdateCheck(next) }
                    },
                )
            }
        }
    }
}

@Composable
private fun PermissionRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onToggle: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onToggle)
            .padding(horizontal = 18.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = OnboardingPalette.PrimaryText,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = OnboardingPalette.Body,
            )
        }

        Spacer(Modifier.width(12.dp))

        ExpressiveOnboardingSwitch(
            checked = checked,
            onCheckedChange = { onToggle() },
        )
    }
}
