# Release Notes - Version 2.1.0

## Welcome / Introduction

- **Welcome to Flambo 2.1.0:** A faster, calmer start, an easier way to update, and a tidier Settings menu.
- **What's inside:** Direct APK updates, refreshed onboarding and About screens, organized settings, and a smooth cold-start screen.
- **Requirements:** Android 7.0 (API 24) or later.

## What's New

### Onboarding & First Impressions

- **Redesigned onboarding:** A dark Material 3 Expressive five-step welcome flow is now shown on first launch, covering privacy, community links, permissions, and an all-set recap.
- **Clearer setup:** Segmented step progress, expressive pill buttons, and an opt-in automatic update check make getting started simpler.
- **Smooth cold start:** A full-screen loading indicator is now shown while Flambo prepares your library, with launch and splash backgrounds matched to the same dark theme so no white or gray flash appears.
- **Parallel startup:** Font and theme preferences, the recording database, and folder indexing warm up in the background while the loading screen stays visible for at least two seconds before the main interface fades in.

### Direct APK Updates

- **In-app updates:** Updates can now be downloaded and installed directly inside Flambo from the latest stable GitHub release.
- **Right APK automatically:** The build that matches your device is selected for you, with no manual downloading or file handling.
- **Informative update sheet:** A single sheet shows what's changed, your device's ABI, live download progress, and a one-tap **Install** action.
- **How to update — Step 1:** Open **Settings > Updates** and turn on automatic checks, or tap **Check for updates now**.
- **How to update — Step 2:** When an update is found, tap **Download** on the update sheet.
- **How to update — Step 3:** Allow installation from this app when prompted, then tap **Install**.

### About & Settings

- **Redesigned About screen:** Version and build details, source links, and legal links are now grouped into clean, expressive cards.
- **Animated update check:** Checking, up to date, update available, and error states are shown clearly, with a **What's changed** changelog sheet.
- **Settings by category:** Settings are organized into **Personalization**, **Recording & Audio**, **Data & Reliability**, and **System & About**, with existing options keeping their previous behavior.
- **Values at a glance:** Category subtitles show your current settings so you can scan without opening each screen.

### Remote Control & Announcements

- **Opt-in remote control:** Available under **Settings > Advanced > Remote control** and off by default; Flambo fetches a bundled or GitHub-hosted config only when you enable it.
- **Safe apply and rollback:** A backup is taken before any remote change is applied, and **Self Recover** restores the last safe backup when needed.
- **Remote announcements:** Version-matched announcements can appear once when remote control is enabled.
- **Flexible config source:** Choose between GitHub `main` (stable), `2.0` (beta), or the bundled asset, and reset the seen-announcement marker to test again.

## Enhancements

- **Smaller downloads:** Release builds now ship separate `arm64-v8a` and `armeabi-v7a` APKs with R8 full mode and resource shrinking, so each device downloads only its own native libraries.
- **Faster startup:** Heavy preference, database, and folder work now runs off the main thread instead of blocking the first screen.
- **Legacy shortcuts kept working:** Manifest aliases keep pre-2.0 launcher and automation shortcuts resolving to the new screens.
- **Import existing recordings:** Choosing a default recordings folder now scans it and imports supported audio files you already have.
- **No skipped recording numbers:** The next recording name fills gaps instead of jumping ahead, starting at `User_001`.
- **Next title on the recorder:** Opening the recorder immediately shows the next recording name instead of a generic "Record" label.
- **Simpler Empty trash:** **Empty trash** is now a standard single-tap button with the same confirmation dialog.
- **Website demo:** A short in-action GIF of Flambo 2.0 is now shown on the project website.

## Issues Fixed

- **Startup crash with the update sheet:** On Android 8+, showing the adaptive launcher icon in the update sheet could crash Flambo on launch. The sheet now uses the rasterized app icon instead.
- **Offline and download errors:** Network loss, disk-full errors, and invalid APKs now show clear, retryable messages instead of raw technical errors.
- **Cancelled or stale downloads:** Cancelling a download can no longer overwrite a newer one, and cached APKs that are already installed are removed automatically.
- **Update permission return loop:** Returning from "Install unknown apps" settings now resumes the pending install once permission is granted and does not reopen settings if it is still denied.

## Considerations

- **Android 7.0 or later:** Flambo 2.1.0 requires Android 7.0 (API 24) or newer.
- **Install unknown apps:** Installing updates inside the app requires allowing this permission for Flambo.
- **Opt-in by default:** Remote control and automatic update checks are off until you turn them on.
- **ABI-specific APKs:** Install the `arm64-v8a` or `armeabi-v7a` release build that matches your device.
- **Links:** [Flambo website](https://mohamed-b-m.github.io/flambo/) · [GitHub repository](https://github.com/MoHamed-B-M/flambo).

## Known Issues

- **None reported at this time.**

## Limitations

- **Internet needed for updates:** In-app checks and downloads use GitHub releases, so an internet connection is required.
- **Announcement rules apply:** Remote announcements appear only when remote control is enabled, the announcement targets your app version, and it has not been dismissed before.
- **On-device by default:** Recording and transcription stay on your device; no cloud account is required.

## Supported Languages

- **English:** Default interface language.

## Acknowledgements

- **Built with:** Jetpack Compose and Material 3 Expressive (`material3` 1.5.0-alpha06), MaterialKolor, AndroidX Room and Media3, OkHttp, kotlinx.serialization, Coil, Compose Markdown, ColorPicker Compose, JAudioTagger, and bundled open-source FLAC/Vorbis encoders.
