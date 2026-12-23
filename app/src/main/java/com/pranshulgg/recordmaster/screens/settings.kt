package com.pranshulgg.recordmaster.screens

import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.pranshulgg.recordmaster.BuildConfig
import com.pranshulgg.recordmaster.R
import com.pranshulgg.recordmaster.RecordMasterApp
import com.pranshulgg.recordmaster.core.data.StorageVolumes
import com.pranshulgg.recordmaster.core.data.AppName
import com.pranshulgg.recordmaster.core.domain.AnimationSpeed
import com.pranshulgg.recordmaster.core.domain.AutoSaveInterval
import com.pranshulgg.recordmaster.core.domain.RecordingFormat
import com.pranshulgg.recordmaster.helpers.PreferencesHelper
import com.pranshulgg.recordmaster.ui.components.SettingSection
import com.pranshulgg.recordmaster.ui.components.SettingTile
import com.pranshulgg.recordmaster.ui.components.SettingsTileIcon
import com.pranshulgg.recordmaster.ui.components.Symbol
import com.pranshulgg.recordmaster.ui.expressive.rememberSystemReducedMotion
import com.pranshulgg.recordmaster.ui.theme.AppThemeMode
import com.pranshulgg.recordmaster.ui.theme.AppearancePreferences

/**
 * Settings is an index of category cards. Each card opens a dedicated
 * sub-screen (see [settingsCategories.kt]) so the top level stays short.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsPage(
    navController: NavController,
    context: Context,
    currentTheme: AppThemeMode,
    snackbarHostState: SnackbarHostState,
    onRerunAnnouncement: () -> Unit,
    onManualUpdateCheck: () -> Unit = {}
) {
    val app = context.applicationContext as RecordMasterApp
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val volumes = remember { StorageVolumes.list(context) }

    val format by app.prefs.recordingFormatFlow.collectAsState(initial = RecordingFormat.DEFAULT)
    val stereoRecording by app.prefs.stereoRecordingFlow.collectAsState(initial = false)
    val volumeId by app.prefs.recordingsVolumeFlow.collectAsState(initial = StorageVolumes.ID_DEFAULT)
    val folderUri by app.prefs.recordingsFolderUriFlow.collectAsState(initial = "")
    val speed by app.prefs.playbackSpeedFlow.collectAsState(initial = 1f)
    val autoSaveInterval by app.prefs.autoSaveIntervalFlow.collectAsState(
        initial = AutoSaveInterval.Default
    )
    val languageTag by app.prefs.sttLanguageFlow.collectAsState(initial = "")
    val reduceAnimations by app.prefs.reduceAnimationsFlow.collectAsState(initial = false)
    val animationSpeed by app.prefs.animationSpeedFlow.collectAsState(initial = AnimationSpeed.Default)
    val appName by app.prefs.appNameFlow.collectAsState(initial = AppName.FLAMBO)
    val remoteControlEnabled by app.prefs.remoteControlEnabledFlow.collectAsState(initial = false)
    val autoUpdateCheck by app.prefs.autoUpdateCheckFlow.collectAsState(initial = false)
    val includePrereleases by app.prefs.includePrereleasesFlow.collectAsState(initial = false)
    val systemReducedMotion = rememberSystemReducedMotion()

    // SharedPreferences has no flow. Reading it without `remember` means the
    // row refreshes when this screen recomposes on the way back from a detail.
    val wallpaperColor = PreferencesHelper.getBool("useDynamicColors") ?: false
    val customColor = PreferencesHelper.getBool("useCustomColor") ?: false
    val blackAndWhite = AppearancePreferences.blackAndWhite
    val amoledMode = AppearancePreferences.amoledMode

    var debugTapCount by rememberSaveable { mutableIntStateOf(0) }
    var debugUnlocked by rememberSaveable { mutableStateOf(BuildConfig.DEBUG) }

    val colorSource = when {
        blackAndWhite -> if (amoledMode) "Black and white \u00B7 AMOLED" else "Black and white"
        wallpaperColor -> "Wallpaper colors"
        customColor -> "Custom color"
        else -> "Default color"
    }
    val appNameLabel = appName.labelRes?.let { context.getString(it) } ?: "Flambo"
    val volumeLabel = if (folderUri.isNotBlank()) {
        StorageVolumes.folderDisplayName(context, folderUri)
    } else {
        volumes.firstOrNull { it.id == volumeId }?.label ?: "Phone storage (Recorder)"
    }
    val motionLabel = when {
        systemReducedMotion -> "Android reduced motion"
        reduceAnimations -> "Reduced motion"
        else -> "Full motion \u00B7 ${animationSpeed.label}"
    }

    val personalizationSummary = "${currentTheme.storageValue} theme \u00B7 $colorSource \u00B7 $appNameLabel \u00B7 $motionLabel"
    val recordingAudioSummary = "${format.shortLabel} \u00B7 ${if (stereoRecording) "Stereo" else "Mono"} \u00B7 ${playbackSpeedLabel(speed)} \u00B7 ${whisperLanguageLabel(languageTag)}"
    val dataReliabilitySummary = "$volumeLabel \u00B7 Auto-backup ${autoSaveInterval.label}"
    val systemAboutSummary = when {
        autoUpdateCheck && includePrereleases -> "Auto-check on \u00B7 Including betas \u00B7 ${if (remoteControlEnabled) "Remote control on" else "Remote control off"}"
        autoUpdateCheck -> "Auto-check on \u00B7 ${if (remoteControlEnabled) "Remote control on" else "Remote control off"}"
        else -> "Manual updates \u00B7 ${if (remoteControlEnabled) "Remote control on" else "Remote control off"}"
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            LargeTopAppBar(
                title = {
                    Text(
                        "Settings",
                        modifier = Modifier.clickable {
                            if (!debugUnlocked) {
                                debugTapCount += 1
                                if (debugTapCount >= 7) {
                                    debugUnlocked = true
                                }
                            }
                        }
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = { navController.popBackStack() }
                    ) {
                        Symbol(
                            R.drawable.arrow_back_24px,
                            desc = "Back",
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                },
                scrollBehavior = scrollBehavior,
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .padding(top = innerPadding.calculateTopPadding())
                .fillMaxSize()
                .nestedScroll(scrollBehavior.nestedScrollConnection),
            contentPadding = PaddingValues(
                top = 8.dp,
                bottom = innerPadding.calculateBottomPadding() + 16.dp
            ),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                SettingSection(
                    tiles = listOf(
                        SettingTile.NavigationTile(
                            leading = { SettingsTileIcon(R.drawable.routine_24px) },
                            title = "Personalization",
                            description = personalizationSummary,
                            onClick = { navController.navigate("SettingsPersonalization") }
                        ),
                        SettingTile.NavigationTile(
                            leading = { SettingsTileIcon(R.drawable.graphic_eq_24px) },
                            title = "Recording & Audio",
                            description = recordingAudioSummary,
                            onClick = { navController.navigate("SettingsRecordingAudio") }
                        ),
                        SettingTile.NavigationTile(
                            leading = { SettingsTileIcon(R.drawable.storage_24px) },
                            title = "Data & Reliability",
                            description = dataReliabilitySummary,
                            onClick = { navController.navigate("SettingsDataReliability") }
                        ),
                        SettingTile.NavigationTile(
                            leading = { SettingsTileIcon(R.drawable.info_24px) },
                            title = "System & About",
                            description = systemAboutSummary,
                            onClick = { navController.navigate("SettingsSystemAbout") }
                        )
                    )
                )
            }

            if (debugUnlocked) {
                item {
                    SettingSection(
                        title = "Debug",
                        tiles = listOf(
                            SettingTile.NavigationTile(
                                leading = { SettingsTileIcon(R.drawable.bug_report_24px) },
                                title = "Debug tools",
                                description = "Announcement replay and remote config tools",
                                onClick = { navController.navigate("SettingsDebug") }
                            )
                        )
                    )
                }
            }
        }
    }
}
