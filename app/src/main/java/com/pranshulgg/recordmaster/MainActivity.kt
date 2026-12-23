package com.pranshulgg.recordmaster

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.PowerManager
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MaterialTheme.motionScheme
import androidx.compose.material3.SnackbarHostState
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
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.lifecycleScope
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.pranshulgg.recordmaster.core.data.PreferencesManager
import com.pranshulgg.recordmaster.core.data.RemoteAnnouncement
import com.pranshulgg.recordmaster.core.data.RemoteApplyPhase
import com.pranshulgg.recordmaster.core.data.RemoteApplyResult
import com.pranshulgg.recordmaster.core.data.RemoteConfigJson
import com.pranshulgg.recordmaster.core.data.RemoteConfigLogging
import com.pranshulgg.recordmaster.core.data.RemoteConfigSource
import com.pranshulgg.recordmaster.core.domain.AnimationSpeed
import com.pranshulgg.recordmaster.core.domain.AppFont
import com.pranshulgg.recordmaster.core.record.RecordingShortcut
import com.pranshulgg.recordmaster.core.recovery.RecoveryOutcome
import com.pranshulgg.recordmaster.core.recovery.SelfRecoveryManager
import com.pranshulgg.recordmaster.core.updates.ApkDownloadManager
import com.pranshulgg.recordmaster.core.updates.InAppUpdateManager
import com.pranshulgg.recordmaster.core.updates.InstallOutcome
import com.pranshulgg.recordmaster.core.updates.UpdateCheckResult
import com.pranshulgg.recordmaster.core.updates.UpdateErrorMessages
import com.pranshulgg.recordmaster.helpers.PreferencesHelper
import com.pranshulgg.recordmaster.helpers.SnackbarManager
import com.pranshulgg.recordmaster.screens.AboutScreen
import com.pranshulgg.recordmaster.screens.AccessibilitySettingsPage
import com.pranshulgg.recordmaster.screens.AppLooksSettingsPage
import com.pranshulgg.recordmaster.screens.AppNameSettingsPage
import com.pranshulgg.recordmaster.screens.PersonalizationSettingsScreen
import com.pranshulgg.recordmaster.screens.RecordingAudioSettingsScreen
import com.pranshulgg.recordmaster.screens.DataReliabilitySettingsScreen
import com.pranshulgg.recordmaster.screens.SystemAboutSettingsScreen
import com.pranshulgg.recordmaster.screens.DebugSettingsScreen
import com.pranshulgg.recordmaster.screens.AutomationSettingsPage
import com.pranshulgg.recordmaster.screens.AudioEditorScreen
import com.pranshulgg.recordmaster.screens.HomeScreen
import com.pranshulgg.recordmaster.screens.OnboardingScreen
import com.pranshulgg.recordmaster.screens.PlayRecordingScreen
import com.pranshulgg.recordmaster.screens.PlaybackSettingsPage
import com.pranshulgg.recordmaster.screens.PolicyPage
import com.pranshulgg.recordmaster.screens.RecordingScreen
import com.pranshulgg.recordmaster.screens.RecordingSettingsPage
import com.pranshulgg.recordmaster.screens.ReliabilitySettingsPage
import com.pranshulgg.recordmaster.screens.RemoteControlSettingsPage
import com.pranshulgg.recordmaster.screens.SettingsPage
import com.pranshulgg.recordmaster.screens.SpeechModelsScreen
import com.pranshulgg.recordmaster.screens.SpeechSettingsPage
import com.pranshulgg.recordmaster.screens.StorageSettingsPage
import com.pranshulgg.recordmaster.screens.TermsPage
import com.pranshulgg.recordmaster.screens.UpdatesSettingsPage
import com.pranshulgg.recordmaster.ui.components.AnnouncementSheet
import com.pranshulgg.recordmaster.ui.components.ColdStartLoadingScreen
import com.pranshulgg.recordmaster.ui.components.CrashRecoveryDialog
import com.pranshulgg.recordmaster.ui.components.RemoteAnnouncementDialog
import com.pranshulgg.recordmaster.ui.components.RemoteApplyProgressIndicator
import com.pranshulgg.recordmaster.ui.components.RemoteApplyStatus
import com.pranshulgg.recordmaster.ui.components.UpdateAvailableSheet
import com.pranshulgg.recordmaster.ui.theme.AppThemeMode
import com.pranshulgg.recordmaster.ui.theme.RecordMasterTheme
import com.pranshulgg.recordmaster.ui.theme.parseSeedColor
import com.pranshulgg.recordmaster.utils.NavTransitions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Numeric dotted-version comparison. Suffixes such as `-beta` are ignored and
 * missing components count as zero, so "1.7.4" < "2.0.0" and "1.10" > "1.9.9".
 */
internal fun isVersionBelow(version: String, target: String): Boolean {
    fun parse(v: String): List<Int> = v.substringBefore('-')
        .split('.')
        .map { part -> part.filter { it.isDigit() }.toIntOrNull() ?: 0 }
    val left = parse(version)
    val right = parse(target)
    val size = maxOf(left.size, right.size)
    for (i in 0 until size) {
        val l = left.getOrElse(i) { 0 }
        val r = right.getOrElse(i) { 0 }
        if (l != r) return l < r
    }
    return false
}

private const val ROUTE_HOME = "Home"
private const val ROUTE_ONBOARDING = "Onboarding"
private const val ROUTE_RECORDING = "Recording"

/** Logcat tag for the startup remote-announcement gate. */
private const val ANNOUNCEMENT_DIAG_TAG = "RemoteAnnouncementStartup"

/** Minimum time the cold-start loading indicator stays visible. */
private const val MIN_COLD_START_LOADING_MS = 2_000L

/** Maps a launcher shortcut action to the nav route it should open. */
internal fun routeForShortcutAction(action: String?): String? = when (action) {
    RecordingShortcut.ACTION_START_RECORDING -> ROUTE_RECORDING
    else -> null
}

internal fun shouldRunRemoteStartup(
    remoteControlEnabled: Boolean,
    startDestination: String?,
): Boolean = remoteControlEnabled && startDestination == ROUTE_HOME

/**
 * The 2.0 welcome is a one-time gate, but it must not appear on a true fresh
 * install. It shows only when an earlier version was already stamped and that
 * version predates 2.0.0; a blank stamp means a brand-new install.
 */
internal fun shouldShowAnnouncement(
    lastRunVersion: String,
    currentVersion: String,
    hasSeen: Boolean,
): Boolean {
    if (hasSeen) return false
    val previous = lastRunVersion.ifBlank { "0.0.0" }
    if (!isVersionBelow(previous, PreferencesManager.ANNOUNCEMENT_VERSION)) return false
    return !isVersionBelow(currentVersion, PreferencesManager.ANNOUNCEMENT_VERSION)
}

class MainActivity : ComponentActivity() {

    private lateinit var app: RecordMasterApp

    /**
     * Route requested by a shortcut. Set before/while the NavHost composes and
     * consumed by [LaunchedEffect] once the graph is ready.
     */
    private var pendingRoute by mutableStateOf<String?>(null)
    /** Show a tip when a shortcut/keymapper action was blocked by automation setting. */
    private var pendingAutomationDisabledTip by mutableStateOf(false)

    @OptIn(ExperimentalMaterial3ExpressiveApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        PreferencesHelper.init(this)
        super.onCreate(savedInstanceState)
        app = application as RecordMasterApp
        val playbackController = app.playback
        runCatching { playbackController.connect() }
        lifecycleScope.launch {
            val speed = runCatching { app.prefs.playbackSpeedFlow.first() }.getOrDefault(1f)
            playbackController.setSpeed(speed)
        }
        enableEdgeToEdge()
        setContent {
            val snackbarHostState = remember { SnackbarHostState() }
            val scope = rememberCoroutineScope()

            val navController = rememberNavController()

            // The installed version drives the 2.0 welcome gate. It is also the
            // value stamped into lastRunVersion once the dialog is closed.
            val currentVersion = BuildConfig.VERSION_NAME
            var showAnnouncementDialog by remember { mutableStateOf(false) }
            var startDestination by remember { mutableStateOf<String?>(null) }

            val remoteControlEnabled by app.prefs.remoteControlEnabledFlow.collectAsState(initial = false)
            var remoteApplyStatus by remember { mutableStateOf<RemoteApplyStatus?>(null) }
            var remoteApplyProgress by remember { mutableStateOf(0f) }
            var pendingRemoteAnnouncement by remember { mutableStateOf<RemoteAnnouncement?>(null) }

            val activeRemoteConfigJson by app.prefs.activeRemoteConfigJsonFlow.collectAsState(initial = "")
            val releaseNotesConfig = remember(activeRemoteConfigJson) {
                RemoteConfigJson.fromJson(activeRemoteConfigJson)
            }

            val updateManager = remember { InAppUpdateManager() }
            val autoUpdateCheck by app.prefs.autoUpdateCheckFlow.collectAsState(initial = false)
            val includePrereleases by app.prefs.includePrereleasesFlow.collectAsState(initial = false)
            val availableUpdate by updateManager.availableUpdate.collectAsState()
            val updateDownloadState by updateManager.downloadState.collectAsState()
            var showUpdateSheet by remember { mutableStateOf(false) }
            var hasRunStartupUpdateCheck by remember { mutableStateOf(false) }
            var isCheckingForUpdates by remember { mutableStateOf(false) }

            fun manualUpdateCheck() {
                if (isCheckingForUpdates) return
                isCheckingForUpdates = true
                scope.launch {
                    try {
                        when (val result = updateManager.checkForUpdate(includePrereleases)) {
                            is UpdateCheckResult.Available -> {
                                updateManager.setAvailableUpdate(result.update)
                                showUpdateSheet = true
                            }
                            UpdateCheckResult.UpToDate -> {
                                updateManager.cleanupStaleDownload(applicationContext, currentVersion)
                                SnackbarManager.showMessage("Flambo is up to date")
                            }
                            is UpdateCheckResult.Failed ->
                                SnackbarManager.showMessage(result.message)
                        }
                    } finally {
                        isCheckingForUpdates = false
                    }
                }
            }

            fun dismissRemoteAnnouncement() {
                val announcement = pendingRemoteAnnouncement ?: return
                pendingRemoteAnnouncement = null
                scope.launch {
                    // The seen marker is written only after the user actually
                    // dismisses the popup, never before it is shown.
                    if (announcement.showOnce) {
                        app.prefs.setLastSeenRemoteAnnouncementId(announcement.id)
                        RemoteConfigLogging.logAnnouncementSeenStamped(
                            ANNOUNCEMENT_DIAG_TAG,
                            announcement.id,
                            "dialog dismissed"
                        )
                    }
                }
            }

            LaunchedEffect(currentVersion, remoteControlEnabled, startDestination) {
                if (!shouldRunRemoteStartup(remoteControlEnabled, startDestination)) {
                    remoteApplyStatus = null
                    remoteApplyProgress = 0f
                    if (!remoteControlEnabled) pendingRemoteAnnouncement = null
                    return@LaunchedEffect
                }

                val seenAnnouncementId = runCatching { app.prefs.lastSeenRemoteAnnouncementId() }
                    .getOrDefault("")
                Log.d(
                    ANNOUNCEMENT_DIAG_TAG,
                    "Startup announcement check: appVersion='${BuildConfig.VERSION_NAME}' · " +
                        "storedLastSeenAnnouncementId='$seenAnnouncementId'"
                )
                val source = runCatching { app.prefs.remoteConfigSource() }
                    .getOrDefault(RemoteConfigSource.DEFAULT)
                val config = withContext(Dispatchers.IO) {
                    RemoteConfigJson.fetchOrNull(applicationContext, source)
                }
                if (config == null) {
                    Log.w("RemoteConfig", "Startup fetch skipped: ${source.label} unavailable")
                    remoteApplyStatus = null
                    remoteApplyProgress = 0f
                    pendingRemoteAnnouncement = null
                    return@LaunchedEffect
                }

                runCatching {
                    app.prefs.setLastRemoteFetchAt(System.currentTimeMillis())
                    app.prefs.setLastRemoteConfigVersion(config.configVersion)
                }
                Log.d("RemoteConfig", "Startup fetch ok from ${source.label} (version ${config.configVersion})")

                val needsApply =
                    runCatching { app.prefs.appliedRemoteConfigVersion() }.getOrDefault("") !=
                        config.configVersion ||
                        runCatching { app.prefs.activeRemoteConfigJson() }.getOrDefault("").isBlank()

                if (needsApply) {
                    remoteApplyStatus = RemoteApplyStatus.CREATING_BACKUP
                    remoteApplyProgress = 0.15f
                    val result = app.remoteConfig.apply(config) { phase ->
                        when (phase) {
                            RemoteApplyPhase.CREATING_BACKUP -> {
                                remoteApplyStatus = RemoteApplyStatus.CREATING_BACKUP
                                remoteApplyProgress = 0.35f
                            }
                            RemoteApplyPhase.APPLYING_CHANGES -> {
                                remoteApplyStatus = RemoteApplyStatus.APPLYING_CHANGES
                                remoteApplyProgress = 0.8f
                            }
                        }
                    }
                    remoteApplyStatus = null
                    remoteApplyProgress = 0f
                    if (result is RemoteApplyResult.Failed) {
                        SnackbarManager.showMessage("Remote update skipped: ${result.message}")
                        // A failed backup/apply must not silently hide an
                        // announcement: the version is already stamped, so keep
                        // going through the same version/showOnce gates below.
                    }
                }

                val announcement = config.announcement
                RemoteConfigLogging.logAnnouncement(
                    ANNOUNCEMENT_DIAG_TAG,
                    "Startup gate",
                    announcement
                )
                if (announcement != null && announcement.shouldShow(currentVersion, seenAnnouncementId)) {
                    pendingRemoteAnnouncement = announcement
                    Log.d(
                        ANNOUNCEMENT_DIAG_TAG,
                        "Announcement queued for display: id='${announcement.id}'"
                    )
                } else {
                    Log.d(
                        ANNOUNCEMENT_DIAG_TAG,
                        "Announcement not queued for display (null or gates rejected)"
                    )
                }
            }

            val showRemoteApplyOverlay = remoteControlEnabled && remoteApplyStatus != null


            LaunchedEffect(currentVersion) {
                val lastRun = runCatching { app.prefs.lastRunVersion() }.getOrDefault("")
                val seen = runCatching { app.prefs.hasSeen2_0Announcement() }.getOrDefault(false)
                val seenOnboarding = runCatching { app.prefs.hasSeenOnboarding() }.getOrDefault(false)
                val needsOnboarding = !seenOnboarding &&
                    (lastRun.isBlank() || isVersionBelow(lastRun, PreferencesManager.ANNOUNCEMENT_VERSION))

                startDestination = if (needsOnboarding) ROUTE_ONBOARDING else ROUTE_HOME
                showAnnouncementDialog = !needsOnboarding &&
                    shouldShowAnnouncement(lastRun, currentVersion, seen)
            }

            // Every exit path stamps the current version; otherwise the welcome
            // returns on the next launch. A ticked checkbox is honoured on
            // dismissal too (Back / outside tap / swipe), not just on "Let's Go".
            fun closeAnnouncement(dontShowAgain: Boolean) {
                showAnnouncementDialog = false
                scope.launch {
                    app.prefs.setLastRunVersion(currentVersion)
                    if (dontShowAgain) app.prefs.setHasSeen2_0Announcement(true)
                }
            }

            // Debug-only replay: restore the pre-2.0 state and show the welcome
            // immediately. Dismissing it re-stamps the current version as usual.
            fun rerunAnnouncement() {
                showAnnouncementDialog = true
                scope.launch {
                    app.prefs.setHasSeen2_0Announcement(false)
                    app.prefs.setLastRunVersion(PreferencesManager.DEBUG_RESET_VERSION)
                }
            }

            LaunchedEffect(Unit) {
                SnackbarManager.init(snackbarHostState, scope)
                updateManager.restore(applicationContext, currentVersion)
                val marker = java.io.File(applicationContext.filesDir, SelfRecoveryManager.RECOVERY_SUCCESS_MARKER)
                if (marker.exists()) {
                    runCatching { marker.delete() }
                    SnackbarManager.showMessage("Restored last safe backup successfully.")
                }
            }

            LaunchedEffect(pendingAutomationDisabledTip, startDestination) {
                if (!pendingAutomationDisabledTip) return@LaunchedEffect
                if (startDestination == null) return@LaunchedEffect
                pendingAutomationDisabledTip = false
                SnackbarManager.showMessage(
                    message = "Enable Automation triggers in Settings to use shortcuts/Key Mapper",
                    actionLabel = "Settings",
                    duration = androidx.compose.material3.SnackbarDuration.Long,
                    onAction = {
                        runCatching {
                            navController.navigate("SettingsAutomation") {
                                launchSingleTop = true
                            }
                        }
                    }
                )
            }

            val cachedAppearance by app.startupState.cachedAppearance.collectAsState()
            val isAppReady by app.startupState.isAppReady.collectAsState()
            // Record when the cold-start loading screen first appears and enforce a
            // minimum 2s display so the indicator doesn't flash away on fast devices.
            val loadingShownAtMs = remember { android.os.SystemClock.elapsedRealtime() }
            var minColdStartElapsed by remember { mutableStateOf(false) }
            LaunchedEffect(isAppReady) {
                if (isAppReady) {
                    val remaining =
                        MIN_COLD_START_LOADING_MS -
                            (android.os.SystemClock.elapsedRealtime() - loadingShownAtMs)
                    if (remaining > 0) delay(remaining)
                    minColdStartElapsed = true
                }
            }
            val showMainUi = isAppReady && minColdStartElapsed

            var themeMode by remember(cachedAppearance) {
                mutableStateOf(cachedAppearance?.themeMode ?: AppThemeMode.SYSTEM)
            }
            val systemInDarkTheme = isSystemInDarkTheme()
            val darkTheme = themeMode.isDark(systemInDarkTheme)
            var colorSeed by remember(cachedAppearance) {
                mutableStateOf(cachedAppearance?.colorSeed ?: AppStartupState.DEFAULT_SEED_COLOR)
            }
            var useDynamicColor by remember(cachedAppearance) {
                mutableStateOf(cachedAppearance?.useDynamicColor ?: false)
            }
            var useExpressiveColor by remember(cachedAppearance) {
                mutableStateOf(cachedAppearance?.useExpressiveColor ?: true)
            }
            var useBlackAndWhite by remember(cachedAppearance) {
                mutableStateOf(cachedAppearance?.useBlackAndWhite ?: false)
            }
            var useAmoledMode by remember(cachedAppearance) {
                mutableStateOf(cachedAppearance?.useAmoledMode ?: false)
            }
            val reduceAnimations by app.prefs.reduceAnimationsFlow.collectAsState(initial = false)
            val animationSpeed by app.prefs.animationSpeedFlow.collectAsState(
                initial = AnimationSpeed.Default
            )
            val selectedFont by app.fontPrefs.selectedFontFlow.collectAsState(
                initial = cachedAppearance?.selectedFont ?: AppFont.DEFAULT
            )
            val customFontName by app.fontPrefs.customFontNameFlow.collectAsState(
                initial = cachedAppearance?.customFontName
            )

            val context = LocalContext.current;

            RecordMasterTheme(
                darkTheme = darkTheme,
                seedColor = parseSeedColor(colorSeed),
                dynamicColor = useDynamicColor,
                blackAndWhite = useBlackAndWhite,
                amoledMode = useAmoledMode,
                useExpressive = useExpressiveColor,
                reduceAnimations = reduceAnimations,
                motionSpeed = animationSpeed.multiplier,
                initialFont = cachedAppearance?.selectedFont ?: AppFont.DEFAULT,
                initialCustomFontName = cachedAppearance?.customFontName,
            ) {
                // Read the scheme inside the theme so NavHost transitions follow
                // the reduced-motion scheme when "Remove animations" is on.
                val motionScheme = MaterialTheme.motionScheme

                Crossfade(
                    targetState = showMainUi,
                    label = "ColdStart",
                    modifier = Modifier.fillMaxSize(),
                ) { ready ->
                    if (!ready) {
                        ColdStartLoadingScreen()
                    } else {
                    val resolvedStartDestination = startDestination ?: return@Crossfade

                    // Non-intrusive automatic check: only on Home, once per process,
                    // and only when the user opted in. A short delay lets startup
                    // settle before the sheet appears.
                    LaunchedEffect(resolvedStartDestination, autoUpdateCheck, includePrereleases) {
                        if (hasRunStartupUpdateCheck) return@LaunchedEffect
                        if (resolvedStartDestination != ROUTE_HOME || !autoUpdateCheck) {
                            return@LaunchedEffect
                        }
                        hasRunStartupUpdateCheck = true
                        val result = updateManager.checkForUpdate(includePrereleases)
                        when (result) {
                            is UpdateCheckResult.Available -> {
                                delay(1_500L)
                                updateManager.setAvailableUpdate(result.update)
                                showUpdateSheet = true
                            }
                            UpdateCheckResult.UpToDate ->
                                updateManager.cleanupStaleDownload(applicationContext, currentVersion)
                            is UpdateCheckResult.Failed -> Unit // Offline on startup: stay silent.
                        }
                    }

                    // A shortcut (launcher long-press, Key Mapper, Tasker) must land
                    // on the recorder page, otherwise the take is only visible in
                    // the notification. Wait for the graph/start destination, then
                    // navigate once and clear the pending request.
                    LaunchedEffect(pendingRoute, resolvedStartDestination) {
                        val route = pendingRoute ?: return@LaunchedEffect
                        runCatching {
                            navController.navigate(route) {
                                launchSingleTop = true
                                popUpTo(ROUTE_HOME) { inclusive = false }
                            }
                        }.onSuccess {
                            pendingRoute = null
                        }
                    }
                    NavHost(
                        modifier = Modifier.background(MaterialTheme.colorScheme.surface),
                        navController = navController, startDestination = resolvedStartDestination,
                        enterTransition = {
                            NavTransitions.enter(motionScheme)
                        },
                        exitTransition = {
                            NavTransitions.exit(motionScheme)

                        },
                        popEnterTransition = {
                            NavTransitions.popEnter(motionScheme)

                        },
                        popExitTransition = {
                            NavTransitions.popExit(motionScheme)
                        }
                    ) {
                        composable(ROUTE_ONBOARDING) {
                            OnboardingScreen(
                                onFinished = {
                                    scope.launch {
                                        app.prefs.setHasSeenOnboarding(true)
                                        app.prefs.setLastRunVersion(currentVersion)
                                        navController.navigate(ROUTE_HOME) {
                                            popUpTo(ROUTE_ONBOARDING) { inclusive = true }
                                            launchSingleTop = true
                                        }
                                    }
                                }
                            )
                        }
                        composable(ROUTE_HOME) { HomeScreen(navController, snackbarHostState = snackbarHostState, playback = playbackController) }
                        composable("record") { RecordingScreen(onDone = { navController.popBackStack() }) }
                        composable("OpenSettings") { SettingsPage(
                            navController = navController,
                            context = context,
                            currentTheme = themeMode,
                            snackbarHostState = snackbarHostState,
                            onRerunAnnouncement = { rerunAnnouncement() },
                            onManualUpdateCheck = { manualUpdateCheck() },
                        ) }
                        composable("SettingsPersonalization") {
                            PersonalizationSettingsScreen(
                                navController = navController,
                                context = context,
                                currentTheme = themeMode,
                                snackbarHostState = snackbarHostState,
                            )
                        }
                        composable("SettingsRecordingAudio") {
                            RecordingAudioSettingsScreen(
                                navController = navController,
                                context = context,
                                snackbarHostState = snackbarHostState,
                            )
                        }
                        composable("SettingsDataReliability") {
                            DataReliabilitySettingsScreen(
                                navController = navController,
                                context = context,
                                snackbarHostState = snackbarHostState,
                            )
                        }
                        composable("SettingsSystemAbout") {
                            SystemAboutSettingsScreen(
                                navController = navController,
                                context = context,
                                snackbarHostState = snackbarHostState,
                            )
                        }
                        composable("SettingsDebug") {
                            DebugSettingsScreen(
                                navController = navController,
                                snackbarHostState = snackbarHostState,
                                onRerunAnnouncement = { rerunAnnouncement() },
                            )
                        }
                        composable("SettingsUpdates") {
                            UpdatesSettingsPage(
                                navController = navController,
                                snackbarHostState = snackbarHostState,
                                onManualCheck = { manualUpdateCheck() },
                                isCheckingForUpdates = isCheckingForUpdates,
                            )
                        }
                        composable("SettingsAppName") {
                            AppNameSettingsPage(
                                navController = navController,
                                snackbarHostState = snackbarHostState
                            )
                        }
                        composable("SettingsAppLooks") { AppLooksSettingsPage(
                            navController = navController,
                            currentTheme = themeMode,
                            snackbarHostState = snackbarHostState,
                            onThemeChanged = { mode ->
                                themeMode = mode
                            },
                            onSeedChanged = { color ->
                                colorSeed = color
                            },
                            onDynamicColorChanged = { useDynamicColors ->
                                useDynamicColor = useDynamicColors
                            },
                            onExpressiveColorChanged = { useExpressiveColors ->
                                useExpressiveColor = useExpressiveColors
                            },
                            onBlackAndWhiteChanged = { enabled ->
                                useBlackAndWhite = enabled
                            },
                            onAmoledModeChanged = { enabled ->
                                useAmoledMode = enabled
                            },
                            currentFont = selectedFont,
                            customFontName = customFontName,
                            onFontSelected = { font ->
                                scope.launch { app.fontPrefs.setSelectedFont(font) }
                            },
                            onCustomFontSelected = { name ->
                                scope.launch { app.fontPrefs.setCustomFont(name) }
                            },
                        ) }
                        composable("SettingsAccessibility") {
                            AccessibilitySettingsPage(
                                navController = navController,
                                snackbarHostState = snackbarHostState
                            )
                        }
                        composable("SettingsRecording") {
                            RecordingSettingsPage(
                                navController = navController,
                                snackbarHostState = snackbarHostState
                            )
                        }
                        composable("SettingsReliability") {
                            ReliabilitySettingsPage(
                                navController = navController,
                                snackbarHostState = snackbarHostState
                            )
                        }
                        composable("SettingsAutomation") {
                            AutomationSettingsPage(
                                navController = navController,
                                snackbarHostState = snackbarHostState
                            )
                        }
                        composable("SettingsRemoteControl") {
                            RemoteControlSettingsPage(
                                navController = navController,
                                snackbarHostState = snackbarHostState,
                                onAnnouncementFound = { announcement ->
                                    pendingRemoteAnnouncement = announcement
                                },
                            )
                        }
                        composable("SettingsStorage") {
                            StorageSettingsPage(
                                navController = navController,
                                snackbarHostState = snackbarHostState
                            )
                        }
                        composable("SettingsPlayback") {
                            PlaybackSettingsPage(
                                navController = navController,
                                snackbarHostState = snackbarHostState
                            )
                        }
                        composable("SettingsSpeech") {
                            SpeechSettingsPage(
                                navController = navController,
                                snackbarHostState = snackbarHostState
                            )
                        }
                        composable("play/{path}") { backStackEntry ->
                            val encoded = backStackEntry.arguments?.getString("path")

                            val path = encoded?.let { android.net.Uri.decode(it) }
                            path?.let { PlayRecordingScreen(filePath = it, onDone = { navController.popBackStack() }, navController = navController, playback = playbackController) }
                        }
                        composable("edit/{path}") { backStackEntry ->
                            val encoded = backStackEntry.arguments?.getString("path")
                            val path = encoded?.let { android.net.Uri.decode(it) }
                            path?.let {
                                AudioEditorScreen(
                                    path = it,
                                    onDone = { navController.popBackStack() },
                                    snackbarHostState = snackbarHostState,
                                    playback = playbackController
                                )
                            }
                        }
                        composable(
                            "OpenAboutScreen",

                            ) {
                            AboutScreen(
                                snackbarHostState = snackbarHostState,
                                navController = navController
                            )
                        }
                        composable(
                            "OpenSpeechModels",
                        ) {
                            SpeechModelsScreen(
                                snackbarHostState = snackbarHostState,
                                navController = navController
                            )
                        }
                        composable(
                            "OpenTermsConditionScreen",
                        ) {
                            TermsPage(navController = navController)
                        }
                        composable(
                            "OpenPrivacyPolicyScreen",
                        ) {
                            PolicyPage(navController = navController)
                        }
                    }

                    // Crash recovery is offered once per staged take on launch.
                    // Dismissing keeps the chunks; Recover/Discard clear them.
                    val recoverySession by app.crashRecovery.pending.collectAsState()
                    if (recoverySession != null) {
                        CrashRecoveryDialog(
                            onRecover = {
                                scope.launch {
                                    when (val outcome = app.crashRecovery.recover()) {
                                        is RecoveryOutcome.Recovered ->
                                            SnackbarManager.showMessage("Recovered \"${outcome.title}\"")
                                        is RecoveryOutcome.Failed ->
                                            SnackbarManager.showMessage(outcome.message)
                                    }
                                }
                            },
                            onDiscard = {
                                scope.launch {
                                    app.crashRecovery.discard()
                                    SnackbarManager.showMessage("Discarded the unfinished recording")
                                }
                            },
                            onDismiss = { app.crashRecovery.dismiss() }
                        )
                    }

                    // Phase 3 UI observation: RemoteConfigManager is a suspend-only
                    // class (no StateFlow to collect), so the announcement state is a
                    // Compose mutableStateOf in MainActivity. This effect reacts to
                    // that state exactly as a collector would and logs the moment it
                    // becomes non-null, plus whichever dialog gate is holding it.
                    LaunchedEffect(
                        pendingRemoteAnnouncement,
                        showAnnouncementDialog,
                        recoverySession
                    ) {
                        val announcement = pendingRemoteAnnouncement ?: return@LaunchedEffect
                        RemoteConfigLogging.logAnnouncement(
                            ANNOUNCEMENT_DIAG_TAG,
                            "UI observed state change",
                            announcement
                        )
                        val blockers = buildList<String> {
                            if (showAnnouncementDialog) add("2.0 welcome dialog")
                            if (recoverySession != null) add("pending crash recovery")
                        }
                        if (blockers.isEmpty()) {
                            Log.d(
                                ANNOUNCEMENT_DIAG_TAG,
                                "RemoteAnnouncementDialog rendered for id='${announcement.id}'"
                            )
                        } else {
                            Log.w(
                                ANNOUNCEMENT_DIAG_TAG,
                                "RemoteAnnouncementDialog NOT rendered for id='${announcement.id}' · " +
                                    "blockedBy=$blockers"
                            )
                        }
                    }

                    // The 2.0 welcome is topmost, but never stacked on the crash
                    // prompt: recovery takes priority, the welcome returns after it.
                    if (showAnnouncementDialog && recoverySession == null && pendingRemoteAnnouncement == null) {
                        AnnouncementSheet(
                            onStart = { dontShowAgain -> closeAnnouncement(dontShowAgain) },
                            onDismiss = { dontShowAgain -> closeAnnouncement(dontShowAgain) },
                        )
                    }

                    if (!showAnnouncementDialog && recoverySession == null) {
                        pendingRemoteAnnouncement?.let { announcement ->
                            RemoteAnnouncementDialog(
                                announcement = announcement,
                                onDismiss = { dismissRemoteAnnouncement() },
                            )
                        }
                    }

                    // Update sheet never stacks on top of the welcome, crash
                    // recovery, or a remote announcement.
                    if (showUpdateSheet &&
                        !showAnnouncementDialog &&
                        recoverySession == null &&
                        pendingRemoteAnnouncement == null
                    ) {
                        availableUpdate?.let { update ->
                            UpdateAvailableSheet(
                                update = update,
                                downloadState = updateDownloadState,
                                onDismiss = { showUpdateSheet = false },
                                onDownload = {
                                    scope.launch { updateManager.download(applicationContext, update) }
                                },
                                onInstall = {
                                    when (val outcome = updateManager.install(applicationContext)) {
                                        is InstallOutcome.Failed ->
                                            SnackbarManager.showMessage(outcome.message)
                                        InstallOutcome.PermissionRequired ->
                                            SnackbarManager.showMessage(
                                                UpdateErrorMessages.PERMISSION_REQUIRED
                                            )
                                        else -> Unit
                                    }
                                },
                                onDelete = { updateManager.deleteDownloadedApk(applicationContext) },
                                onCancel = { updateManager.cancelDownload() },
                                releaseNotesConfig = releaseNotesConfig,
                            )
                        }
                    }

                    if (showRemoteApplyOverlay) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.35f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            RemoteApplyProgressIndicator(
                                status = remoteApplyStatus ?: RemoteApplyStatus.APPLYING_CHANGES,
                                progress = remoteApplyProgress,
                                modifier = Modifier.padding(horizontal = 24.dp),
                            )
                        }
                    }
                    }
                }
            }
        }
        handleShortcutIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        // Returning from "Install unknown apps" Settings: finish the pending
        // install if permission was granted. ApkDownloadManager never reopens
        // Settings when permission is still denied and cannot crash on a
        // missing/corrupt APK or an unavailable installer.
        runCatching {
            if (::app.isInitialized && ApkDownloadManager.pendingInstallVersion(this) != null) {
                ApkDownloadManager.resumePendingInstall(this)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleShortcutIntent(intent)
    }

    /**
     * Automation entry point (launcher shortcuts, Key Mapper, Tasker). The
     * intent action is cleared so a configuration change cannot replay it.
     */
    private fun handleShortcutIntent(intent: Intent?) {
        val target = intent ?: return
        val action = target.action ?: return

        if (action == ACTION_EDIT_AUDIO) {
            val path = target.getStringExtra(EXTRA_EDITOR_PATH)
            target.action = null
            target.removeExtra(EXTRA_EDITOR_PATH)
            setIntent(target)
            if (!path.isNullOrBlank()) {
                pendingRoute = "edit/${android.net.Uri.encode(path)}"
            }
            return
        }

        if (action == ACTION_AUTOMATION_DISABLED_TIP) {
            target.action = null
            setIntent(target)
            pendingAutomationDisabledTip = true
            return
        }

        val known = setOf(
            RecordingShortcut.ACTION_START_RECORDING, RecordingShortcut.ACTION_PAUSE_RECORDING,
            RecordingShortcut.ACTION_RECORD, RecordingShortcut.ACTION_PAUSE,
            RecordingShortcut.ACTION_STOP, RecordingShortcut.ACTION_TOGGLE_RECORD_PAUSE,
            RecordingShortcut.ACTION_TOGGLE_RECORD_STOP
        )
        if (action !in known) return

        // Clear first so a configuration change cannot replay the action.
        target.action = null
        setIntent(target)
        if (!app.automationTriggersEnabled) {
            pendingAutomationDisabledTip = true
            return
        }

        val isRecordingNow = app.recorder.state.value.isRecording
        // Open recorder UI only for actions that should show/enter recording UI.
        // Discrete STOP is background-friendly and must not force-open recorder page.
        // Toggle actions open recorder only when they will start (not when stopping).
        val opensRecorder = when (action) {
            RecordingShortcut.ACTION_RECORD -> true
            RecordingShortcut.ACTION_START_RECORDING -> !isRecordingNow
            RecordingShortcut.ACTION_TOGGLE_RECORD_STOP -> !isRecordingNow
            RecordingShortcut.ACTION_PAUSE_RECORDING,
            RecordingShortcut.ACTION_PAUSE,
            RecordingShortcut.ACTION_TOGGLE_RECORD_PAUSE -> true
            RecordingShortcut.ACTION_STOP -> false
            else -> false
        }
        if (opensRecorder) pendingRoute = ROUTE_RECORD

        val interactive = isScreenInteractive()
        lifecycleScope.launch {
            when (action) {
                RecordingShortcut.ACTION_START_RECORDING -> startFromExternal()
                RecordingShortcut.ACTION_PAUSE_RECORDING -> pauseFromExternal()
                RecordingShortcut.ACTION_RECORD -> recordOnlyFromExternal()
                RecordingShortcut.ACTION_PAUSE -> pauseOnlyFromExternal()
                RecordingShortcut.ACTION_STOP -> stopFromExternal()
                RecordingShortcut.ACTION_TOGGLE_RECORD_PAUSE -> toggleRecordPauseFromExternal()
                RecordingShortcut.ACTION_TOGGLE_RECORD_STOP -> toggleRecordStopFromExternal()
            }
        }
        // Only move to back for true background actions (e.g. stop when screen is off).
        // Record/start actions should remain visible so the user lands on recorder page.
        if (!interactive && !opensRecorder) moveTaskToBack(true)
    }

    // Explicit Record: no-op if already recording (vs. startFromExternal's toggle-to-stop).
    private suspend fun recordOnlyFromExternal() {
        if (app.recorder.state.value.isRecording) return
        startFromExternal(startOnly = true)
    }

    // Explicit toggle for Record/Stop shortcuts.
    private suspend fun toggleRecordStopFromExternal() {
        val recorder = app.recorder
        if (recorder.state.value.isRecording) {
            recorder.stop()
            RecordingShortcut.refresh(this, false, false)
            return
        }
        startFromExternal(startOnly = true)
    }

    private suspend fun pauseOnlyFromExternal() {
        val s = app.recorder.state.value
        if (s.isRecording && !s.isPaused) app.recorder.pause()
    }

    private suspend fun stopFromExternal() {
        if (app.recorder.state.value.isRecording) {
            app.recorder.stop()
            RecordingShortcut.refresh(this, false, false)
        }
    }

    private suspend fun toggleRecordPauseFromExternal() {
        val s = app.recorder.state.value
        when {
            !s.isRecording -> recordOnlyFromExternal()
            s.isPaused -> app.recorder.resume()
            else -> app.recorder.pause()
        }
    }

    /**
     * @param startOnly when true, do not toggle-stop an active recording. Used by
     * explicit "Record" actions; toggle actions pass false.
     */
    private suspend fun startFromExternal(startOnly: Boolean = false) {
        val recorder = app.recorder
        if (recorder.state.value.isRecording) {
            if (startOnly) return
            recorder.stop()
            RecordingShortcut.refresh(this, false, false)
            return
        }
        val micGranted = ContextCompat.checkSelfPermission(
            this, Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (!micGranted) {
            SnackbarManager.showMessage("Microphone permission is required")
            return
        }
        val started = recorder.startFromPreferences()
        RecordingShortcut.refresh(this, started, false)
    }

    private suspend fun pauseFromExternal() {
        val s = app.recorder.state.value
        if (!s.isRecording) return
        if (s.isPaused) app.recorder.resume() else app.recorder.pause()
    }

    private fun isScreenInteractive(): Boolean = try {
        (getSystemService(POWER_SERVICE) as? PowerManager)?.isInteractive ?: true
    } catch (_: Exception) {
        true
    }

    companion object {
        const val ROUTE_HOME = "homePage"
        const val ROUTE_ONBOARDING = "onboarding"
        /** Must match the `composable("record")` route in [setContent]. */
        const val ROUTE_RECORD = "record"

        /** Sent by the exported Open With trampoline. */
        const val ACTION_EDIT_AUDIO = "com.flambo.recorder.ACTION_EDIT_AUDIO"
        const val EXTRA_EDITOR_PATH = "com.flambo.recorder.EXTRA_EDITOR_PATH"
        const val ACTION_AUTOMATION_DISABLED_TIP = "com.flambo.recorder.ACTION_AUTOMATION_DISABLED_TIP"
    }
}




