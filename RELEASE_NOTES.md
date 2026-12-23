# Flambo 2.0.3 (unreleased)

## What's new

- **Redesigned onboarding:** A dark Material 3 Expressive five-step flow with a welcome screen, privacy & terms summary, community links, permission setup, and an all-set recap. It adds segmented step progress, expressive pill buttons, toggles, and an opt-in automatic update check.
- **Update checks:** **Check for updates** now looks up the latest stable release and opens its GitHub release page instead of pointing to GitHub Actions artifacts.
- **About & update redesign:** Reworked the About screen with a hero card, version/build pills, animated update states (checking / up to date / available / error), a changelog bottom sheet, and expressive grouped link cards, inspired by PixelMusic while keeping Flambo's links and content.
- **README:** Added an in-action GIF of Flambo 2.0.
- **Remote config foundation:** Added a `RemoteConfig` schema with optional announcements, a safe disabled-by-default bundled config, and local-setting priority for remote control.
- **Remote control settings:** Added **Settings > Advanced > Remote control** with an opt-in switch and safety warning, a manual config check, and last fetch/config version details.
- **Safe remote backup:** Remote changes are now applied only after an automatic backup of local config, active flags, preferences, and the library database into `filesDir/safe_backups/latest_safe`. Backups are always on and remain available when remote control is disabled.
- **Self Recover:** Added a **Self Recover** action in Remote control settings to restore the last safe backup with confirmation, revert remote flags/config, clear remote hotfix/cache files, and confirm success after restart.
- **Remote apply progress UI:** Added a reusable remote-apply progress indicator with a rotating gear, animated wavy progress path, and status texts for backup/apply/recovery.
- **Startup remote apply:** When enabled, Flambo checks the bundled remote config on normal startup, shows the backup/apply progress overlay, applies changes only after a safe backup, and can show a version-matched announcement once (tracked by announcement id). Remote control off means no fetch/apply.
- **Remote hardening:** Failed/unavailable remote config reads no longer trigger the apply overlay or fake fetch stamps, and startup remote flow is gated to enabled + Home. Added JVM tests for announcement version/show-once rules and remote-toggle startup gating; recovery/backup paths keep explicit logs.
- **Remote config source toggle:** Remote config can be fetched from GitHub `main` (stable, default) or `2.0` (beta) via a Settings toggle; manual check and startup apply use the selected source. Failed/offline fetches still show no overlay and do not stamp fake state. A popup example config is included at `app/src/main/assets/remote_config.popup.example.json`.
- **Settings restructure:** Settings are reorganized into clear categories (Personalization, Recording & Audio, Data & Reliability, System & About) with a cleaner index, dynamic subtitles that reflect current values, and a hidden debug/tools entry. Motion controls are labeled **Motion & animation**; existing routes and behaviors remain intact.

### Cold-start loading screen - Phase 1
- **Material 3 Expressive:** Upgraded `material3` to `1.5.0-alpha06` to get `LoadingIndicator` / `ContainedLoadingIndicator`, `ExperimentalMaterial3ExpressiveApi`, `MaterialShapes`, and the transitive `graphics-shapes` dependency.
- **Loading indicators:** Added `LoadingIndicators.kt` with `OfficialExpressiveLoadingIndicator` (material 3 contained indicator tinted with `primary` / `primaryContainer`) and `ExpressiveShapeMorphLoadingIndicator` (140.dp rotating shape with smooth corners morphing between 8.dp and 32.dp).
- **Cold-start loading screen:** Added `ColdStartLoadingScreen` with a solid `MaterialTheme.colorScheme.background` and a single large centered shape-morphing indicator.
- **Async startup gating:** Added `AppStartupState` with `isAppReady` and a cached appearance snapshot. Font/theme preferences, Room warm-up, stale-part cleanup, default-folder indexing + `StorageWatcher`, and the cached remote config load off the main thread; `MainActivity` shows `ColdStartLoadingScreen` until ready, then crossfades into the main UI. Removed the blocking `runBlocking` font read from theme composition.
- **Launch theme:** Aligned `android:windowBackground` (day and night), `windowSplashScreenBackground`, and `postSplashScreenTheme` to the same dark Material You color (`@color/launch_background`), using `androidx.core:core-splashscreen` and `installSplashScreen()` so cold start never flashes white or dark gray.

### In-app direct APK updates - Phase 1
- **Install permission:** Declared `REQUEST_INSTALL_PACKAGES` so the updater can prompt users to allow installs from this app.
- **FileProvider:** The app now uses the `${applicationId}.fileprovider` authority for shared files, with an explicit `apk_updates` path for APKs downloaded into `external-files/Download`. Existing recording shares were migrated to the new authority.
- **Dependencies:** Added OkHttp, kotlinx.serialization JSON, and Coil Compose as the foundation for release lookup, parsing, and release-note imagery.

### In-app direct APK updates — Phase 2
- **Release lookup:** Added `GitHubUpdateService` using the GitHub Releases API with stable-by-default filtering and an option to include pre-releases.
- **Release parsing:** Parses tags, release notes, web links, and APK asset names/URLs/sizes with kotlinx.serialization.
- **ABI matching:** Selects `arm64-v8a` or `armeabi-v7a` APKs from `Build.SUPPORTED_ABIS` (including the older `arm64`/`armv7` names), falling back to a universal or single APK.
- **Version comparison:** Adds semantic version comparison against `BuildConfig.VERSION_NAME` so only newer releases are reported, with JVM tests for tags, prereleases, and asset selection.

### In-app direct APK updates — Phase 3
- **APK download:** Added `ApkDownloadManager` streaming the selected APK to `external-files/Download` with a `StateFlow` for `Idle` / `Downloading` / `Downloaded` / `Installing` / `Failed` states, including byte progress.
- **Persisted download:** The completed file path, version, and ABI are saved so the "To Be Installed" item survives sheet dismissal and app restarts.
- **Install flow:** Handles unknown-app-sources permission (API 26+), resumes a pending install after returning from Settings, and shares the APK via the `${applicationId}.fileprovider` `ACTION_VIEW` intent.
- **Cleanup & cancellation:** Supports cancelling an active download and deleting the downloaded APK, resetting state back to `Idle`. JVM tests cover safe file naming and progress state.

### In-app direct APK updates — Phase 4
- **Update sheet:** Added a Material 3 expressive `UpdateAvailableSheet` with a drag handle, squircle app icon, "Update available!" headline, and "Flambo &lt;version&gt; is ready for your device" subtitle.
- **Chips & notes:** Includes an ABI chip and an expandable "What's new" chip that reveals a "What changed on &lt;version&gt;" card with the release notes.
- **Download file card:** Shows a "To Be Installed -" card with the APK filename and size once a download is ready, plus a circular trash action to delete it.
- **Primary action:** A single primary button morphs between download, live progress (with cancel), install, and retry, and the sheet links out with "View release on GitHub" via `ACTION_VIEW`.

### In-app direct APK updates — Phase 5
- **Coordinator:** Added `InAppUpdateManager` binding release checks to `ApkDownloadManager` state and exposing download, install, cancel, and delete actions to `MainActivity`.
- **Settings → Updates:** Added an Updates settings screen with toggles for automatic startup checks and including pre-releases, plus a "Check for updates now" manual action.
- **Non-intrusive presentation:** Automatic checks run only on Home when opted in, after startup settles, and never stack over the 2.0 welcome, crash recovery, or a remote announcement. Manual checks report up-to-date or errors via snackbar.
- **Pending-install resume:** Returning from unknown-app-sources Settings resumes a pending install without reopening Settings in a loop if permission is still denied.

### Crash fix: update sheet icon
- **Startup crash fix:** The update sheet now uses the rasterized `main_app_icon` instead of `R.mipmap.ic_launcher`, which resolves to an `AdaptiveIconDrawable` on Android 8+ and caused `painterResource` to throw on launch when an update sheet was shown.

### In-app direct APK updates — Phase 6
- **Network loss:** Release checks and APK downloads now report friendly offline/timeout messages instead of raw OkHttp errors. Startup checks stay silent when offline; manual checks surface the message via snackbar, and the update sheet shows retryable download errors.
- **Safe cancellation:** Download cancellation uses a generation counter so a cancelled or superseded download cannot overwrite a newer download's state or leave a stray `.part` file; tapping the progress button no longer cancels accidentally — only **Cancel download** does.
- **Storage & integrity errors:** Disk-full, unwritable folder, and failed rename/copy errors are distinguished from network errors. Downloads are verified for expected size and a valid APK/ZIP signature before they can be installed.
- **Already-installed cleanup:** On startup and on up-to-date checks, a cached APK that is no longer newer than the installed version (including stale files with missing version metadata) is deleted instead of offering an already-installed update.
- **Settings return hardening:** Returning from "Install unknown apps" never reopens Settings if permission is still denied, clears a stuck pending marker when launching Settings or the installer fails, and swallows installer errors safely with a message. JVM tests cover error classification, APK signature checks, and stale-version cleanup decisions.

### Release size optimization
- **Two device-specific APKs:** Release builds now split by ABI into `arm64-v8a` and `armeabi-v7a` only; the universal APK and x86/x86_64 libs are no longer produced. Each APK carries just its own native Whisper libraries.
- **R8 full mode:** Enabled `android.enableR8.fullMode`, release minification, and resource shrinking with `proguard-android-optimize.txt`.
- **Keep rules:** The Whisper JNI bridge (`WhisperEngine` and native method names) and `org.jaudiotagger.**` are preserved so reflection/JNI still work after shrinking; desktop-only AWT/ImageIO/Sound references in those libraries are explicitly suppressed so Android release shrinking succeeds.

### Beta feedback fixes (in progress)
- **Legacy shortcut compatibility (Phase 1):** Added manifest aliases for pre-2.0 shortcut/automation component names (including `com.flambo.recorder.ui.ShortcutHandlerActivity`) so old Key Mapper/launcher shortcuts resolve to the new activities. Automation enable/disable now applies to legacy alias components too.
- **Import existing recordings from selected folder (Phase 2):** Selecting a default recordings folder (including SAF-picked folders) now scans and imports existing supported audio files (`.m4a`, `.mp3`, `.wav`, `.ogg`, `.flac`, `.aac`, etc.) into Room with metadata (name, duration, size, modified time). Already-indexed files are skipped; SAF trees are scanned recursively (excluding `garbage/` and temp/enhanced duplicates).
- **Recording name counter (Phase 3):** Fixed recordings skipping numbers (e.g. jumping to `User_003` with no `User_002`). The next name is now derived from existing recordings: the smallest available number is reused to fill gaps, and the first recording is `User_001`. Custom naming patterns with `{counter}` are handled too.
- **Recording screen title on cold start (Phase 4):** Opening the recorder now immediately shows the next recording name (e.g. `User_001`) instead of a generic "Record" label. Re-entering during an active take still shows that take's title.
- **Empty trash button (Phase 5):** Replaced the "Hold to empty trash" hold-to-confirm action with a standard clickable button. The Recently deleted confirmation dialog still opens first, and a single tap on **Empty trash** now empties the trash.

### Remote announcement popup not showing — diagnostics (Phase 1)
- Added diagnostics for the remote announcement flow: the fetched raw JSON and the parsed config/announcement (id, title, message, buttonText, actionUrl, showOnce, targetAppVersions, isEnabled) are now logged from the fetch path in `RemoteConfigJson.fetchOrNull()` and from `RemoteConfigManager.apply()`.
- The applied config is also logged after round-tripping through `RemoteConfigJson.toJson()`/`fromJson()` to confirm the announcement survives persistence.
- No behaviour change; logging only. Phases 2–4 (gating, showOnce, and UI-observation checks) follow.

### Remote announcement popup not showing — diagnostics (Phase 2)
- **Parsing/key check:** When the JSON announcement object is present but dropped, the log now lists the case-sensitive property names `RemoteAnnouncement` expects (`id`, `title`, `message`, `buttonText`, `actionUrl`, `showOnce`, `targetAppVersions`), the keys actually found in the JSON, the missing ones, and which of `id`/`title`/`message` were blank. A missing `announcement` object logs the top-level keys instead.
- **Version gating:** `targetAppVersions` gating now logs the current app version, the raw target, the parsed tokens, the matched token, and the comparison result. Verified by tests that this gate is an exact token match (`*`/`all` or an exact version string), not a numeric comparator.
- **showOnce gating:** `shouldShow()` now logs every input it decides on — `isEnabled`, version match, `showOnce`, the stored `lastSeenRemoteAnnouncementId`, whether the new id equals it, the final result, and the reason. `MainActivity` logs the stored seen id at startup, and the write of the seen marker is logged with its trigger. The marker is still written only after the user dismisses the dialog — never before it is shown.
- Added JVM tests covering the exact-match version gate, wildcard targets, and showOnce suppression of a repeated id even when the announcement text changes. Unit tests now allow `android.util.Log` defaults so gating tests can run.

### Remote announcement popup not showing — diagnostics (Phase 3)
- **UI observation:** `RemoteConfigManager` is suspend-only (no StateFlow), so the announcement is held in a Compose `mutableStateOf` in `MainActivity`. A `LaunchedEffect` now reacts to that state just like a collector would and logs the moment `pendingRemoteAnnouncement` becomes non-null, with the announcement id.
- The same effect logs exactly which UI gate is holding the popup — the 2.0 welcome dialog and/or a pending crash-recovery session — when `RemoteAnnouncementDialog` is blocked, and logs when it is actually rendered. Confirmed the dialog is rendered in the block reacting to `pendingRemoteAnnouncement`, gated by `!showAnnouncementDialog && recoverySession == null`.
- No behaviour change; logging only. Phase 4 will consolidate all findings into a final diagnosis.

### Remote announcement popup not showing — diagnostics (Phase 4, final report)
- Added `docs/remote-announcement-diagnosis.md` with the consolidated findings: the full fetch → parse → startup → apply → version/showOnce → queue → UI-render chain, the logcat filter to trace it, and the eight places the popup can be stopped.
- Most likely causes: the fetch reads GitHub raw (`main` by default or `2.0` in beta) rather than the bundled asset, so local JSON edits have no effect; the manual Settings check only reports the version and never evaluates announcements; and a failed apply returns before the announcement gate despite the version having been stamped. Also covered: `showOnce` suppression of a previously dismissed id, exact-match version gating, case-sensitive JSON keys, and the welcome/crash-recovery UI blockers.
- No behaviour change; documentation only. Recommended follow-ups are listed in the report.

### Remote announcement popup — follow-up fixes
- **Manual check can show the popup:** **Settings > Advanced > Remote control > Check for remote updates now** now runs the same version/`showOnce` gates as startup and queues a matching announcement for display (only while Remote Config is enabled).
- **Apply failure no longer hides announcements:** A failed safe backup/apply still shows its warning, but the startup flow continues to the announcement gate instead of returning early.
- **Bundled asset source:** The config source toggle now cycles Main → 2.0 → Bundled asset, so local edits to `app/src/main/assets/remote_config.json` can be tested without pushing to GitHub. Fetch logging covers the bundled path too.
- **Reset seen announcement id:** Added a debug action in Remote control settings that clears the `showOnce` marker so the same announcement id can be tested again.
- Updated JVM tests for the third source and its toggle order.

# Flambo 2.0.2 (unreleased)

## What's fixed

- **Key Mapper / automation shortcuts:** Fixed shortcuts failing to open with "error opening this app shortcut" after the launcher app name change. Automation shortcuts now resolve correctly again.
- **Homepage playback scrubbing:** You can now drag the progress bar on a recording card to seek while it's playing, with the position updating live as you drag.
- **Previously recorded files in a selected folder:** Choosing a default recording folder now immediately scans that folder (including SAF document trees) and imports existing audio files, so older recordings show up again in the library.
- **Faster recording open:** Opening a recording no longer shows a blocking loading spinner; the player appears immediately while waveform details load in the background.
- **Empty Recently deleted:** Added an "Empty trash" action in Recently deleted, with confirmation, to permanently remove all trashed recordings at once.

- **Simpler file naming:** File naming settings now use clear presets (Default `User_001`, Date + time, or Custom prefix) with a live filename preview, replacing the confusing prefix/pattern combo.
- **Build/tooling security update:** Updated the Gradle wrapper to 8.14.4 to pick up patched Gradle tooling dependencies.

# Flambo 2.0.1

## What's new

- **Choose your app name:** You can now pick **Flambo** or **Recorder** as the name shown on your home screen. Change it in **Settings > Appearance > App name**.
- **Refreshed paused-recording buttons:** **Resume recording** and **Save & exit** now have a fresh, expressive look with a smoother press animation.
- **Launcher name update note:** After changing the app name, your home screen may take a moment to show the new name.

