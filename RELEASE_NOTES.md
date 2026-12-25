![Flambo in action](https://raw.githubusercontent.com/MoHamed-B-M/flambo/2.0/screenshots/flambo.gif)

# Flambo 2.1.1

Flambo 2.1.1 makes update progress easier to follow, simplifies the main Settings screen, and imports existing recordings from your chosen folder.

## New Features
* **Existing folder recordings:** Choosing a default folder now finds and imports supported audio files already stored there, including files from other apps.
* **Folder rescan:** Storage settings include a one-tap rescan action and automatically check the selected folder when opened.

## Design & Experience
* **Update check progress:** "Check for updates now" shows a wavy progress bar and "Checking for updates..." while the check runs.
* **Clearer download progress:** APK downloads show a wavy progress bar with the percentage above it instead of a small spinner.
* **Simpler settings index:** Top-level categories are now "Personalization", "Recording", "Data", and "System" with larger, bolder titles and no subtitle clutter.

## Reliability & Fixes
* **Repeat update checks:** Tapping "Check for updates now" while a check is already running no longer starts duplicate checks.
* **Audio file access:** Flambo requests audio file permission when needed and offers a one-tap grant option in Storage settings.
* **Stable library entries:** Re-scanning a folder keeps existing recording details instead of replacing them.

## Notes
* Requires Android 7.0 (API 24) or newer.
* In-app updates require allowing "Install unknown apps" for Flambo.
* Update from Settings > System > About > Check for updates, or download the APK matching your device architecture (arm64-v8a or armeabi-v7a).

# Flambo 2.1.0

Flambo 2.1.0 introduces direct in-app updates from GitHub, a redesigned onboarding flow, organized settings, and a faster cold-start experience.

## New Features
* **Redesigned Onboarding:** A five-step setup flow shown on first launch covers privacy, community links, permissions, and an initial summary.
* **In-App Updates:** Check, download, and install the correct APK for your device directly from GitHub Releases, including release notes and one-tap installation.
* **Remote Control (Opt-in):** Enable remote configuration to toggle feature flags, display announcements, and apply small fixes without a full update.
* **Self Recover:** Automatically creates a safe backup of settings, flags, and the recording library before applying remote changes, with one-tap restore.
* **Custom App Name:** Choose between Flambo or Recorder for the launcher name under Settings.

## Design & Experience
* **Expressive Cold-Start Screen:** Full-screen loading indicator with matched dark launch and splash backgrounds to prevent white or gray flashes.
* **Redesigned About Screen:** Grouped cards for version details and links, animated update check states, and a changelog bottom sheet.
* **Organized Settings:** Nested categories for Personalization, Recording & Audio, Data & Reliability, and System & About, with live value summaries.
* **Paused Recording Controls:** Updated Resume and Save & exit buttons with smoother press animations.

## Reliability & Fixes
* **Legacy Shortcuts:** Restored compatibility for pre-2.0 automation and Key Mapper shortcuts.
* **Folder Import:** Selecting a default folder now scans and imports existing supported audio files into the library.
* **Recording Name Counter:** Fixed skipped numbers and ensured the next recording title displays immediately on cold start.
* **Faster Recording Open:** Removed the blocking loading spinner when opening a recording; waveform details load in the background.
* **Empty Trash:** Replaced the hold-to-confirm gesture with a standard single-tap button while keeping the confirmation dialog.
* **Update Stability:** Improved handling for offline checks, download cancellation, disk errors, and invalid APK verification.
* **Startup Crash Fix:** Resolved a crash when displaying the update sheet on Android 8 and newer.
* **Clean Release Notes:** Update sheets now show release notes as readable text without raw Markdown symbols, with formatting and per-version notes configurable remotely.

## Performance & Size
* **Smaller APKs:** Release builds are split by device architecture so your download includes only what your device needs.
* **Faster Startup:** Theme and font preferences, database warm-up, and folder indexing now run in the background during launch.

## Notes
* Requires Android 7.0 (API 24) or newer.
* In-app updates require allowing "Install unknown apps" for Flambo.
* Remote control and automatic update checks are opt-in and off by default.
* Download the APK matching your device architecture (arm64-v8a or armeabi-v7a).
