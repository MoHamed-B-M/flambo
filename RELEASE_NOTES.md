# Release Notes - Version 2.1.0

## Welcome / Introduction

Flambo 2.1.0 makes the app faster to open, easier to update, and simpler to navigate. It introduces in-app updates from GitHub releases, a refreshed onboarding and About experience, organized settings, and a smooth cold-start screen.

## What's New

### Onboarding & First Impressions

#### Redesigned Onboarding
A dark Material 3 Expressive five-step welcome flow is now shown on first launch, covering privacy, community links, permissions, and an all-set recap. Step progress, expressive buttons, and an opt-in automatic update check make setup clearer.

#### Expressive Cold-Start Loading
A full-screen loading indicator is now shown while Flambo prepares your library, with launch and splash backgrounds matched to the same dark theme so no white or gray flash appears. Startup work runs in parallel, and the loading screen stays visible for at least two seconds before the main interface fades in.

### Direct APK Updates

#### In-App Updates from GitHub
Updates can now be downloaded and installed directly inside Flambo from the latest stable GitHub release. The correct APK for your device is selected automatically, and an update sheet shows what's changed, download progress, and a one-tap install action.

**How to use:**
1. Open **Settings > Updates** and turn on automatic checks, or tap **Check for updates now**.
2. When an update is found, tap **Download** on the update sheet.
3. Allow installation from this app when prompted, then tap **Install**.

### About & Settings

#### Redesigned About Screen
A new About screen presents Flambo's version, build details, and links in grouped cards, plus an animated **Check for updates** flow with a changelog sheet.

#### Category-Based Settings
Settings are now organized into **Personalization**, **Recording & Audio**, **Data & Reliability**, and **System & About**, with subtitles that show current values. Existing options keep their previous behavior.

### Remote Control & Announcements

#### Opt-In Remote Control
Remote control is now available under **Settings > Advanced > Remote control** and is off by default. When enabled, Flambo can fetch a bundled or GitHub-hosted config, takes a safe backup before applying changes, and offers **Self Recover** to roll back.

#### Remote Announcements
Version-matched announcements can now appear once when remote control is enabled. The config source can be switched between GitHub `main` (stable), `2.0` (beta), and the bundled asset, and the seen-announcement marker can be reset for testing.

## Enhancements

- **Smaller downloads:** Release builds now ship separate `arm64-v8a` and `armeabi-v7a` APKs with R8 full mode and resource shrinking, so each device downloads only its own native libraries.
- **Faster startup:** Font and theme preferences, the recording database, and folder indexing now warm up in the background instead of blocking the first screen.
- **Beta feedback improvements:** Legacy shortcut aliases keep old launcher and automation shortcuts working; selecting a recordings folder imports existing audio files; recording numbers fill gaps instead of skipping; the recorder shows the next title immediately; and **Empty trash** is now a single-tap button.
- **Website demo:** A short in-action GIF of Flambo 2.0 is now shown on the project website.

## Issues Fixed

- **Startup crash with the update sheet:** When an update was available, showing the launcher icon could crash Flambo on Android 8+. The update sheet now uses the rasterized app icon instead of the adaptive launcher icon.
- **Offline and download errors:** Network loss, disk-full errors, and invalid APKs now show clear, retryable messages instead of raw technical errors.
- **Cancelled or stale downloads:** Cancelling a download can no longer overwrite a newer one, and cached APKs that are already installed are removed automatically.
- **Update permission return loop:** Returning from "Install unknown apps" settings now resumes the pending install once permission is granted and does not reopen settings if it is still denied.

## Considerations

- Requires Android 7.0 (API 24) or later.
- Installing updates inside the app requires allowing **Install unknown apps** for Flambo.
- Remote control and automatic update checks are opt-in and off by default.
- Release APKs are ABI-specific; install the `arm64-v8a` or `armeabi-v7a` build that matches your device.
- Documentation and source: [Flambo website](https://mohamed-b-m.github.io/flambo/) · [GitHub repository](https://github.com/MoHamed-B-M/flambo).

## Known Issues

- None reported at this time.

## Limitations

- In-app updates check GitHub releases only; an internet connection is required to check for and download updates.
- Remote announcements appear only when remote control is enabled, the announcement targets your app version, and it has not been dismissed before.
- Recording and transcription stay on your device; no cloud account is required.

## Supported Languages

- English (default interface language).

## Acknowledgements

Built with Jetpack Compose and Material 3 Expressive (`material3` 1.5.0-alpha06), MaterialKolor, AndroidX Room and Media3, OkHttp, kotlinx.serialization, Coil, Compose Markdown, ColorPicker Compose, JAudioTagger, and bundled open-source FLAC/Vorbis encoders.
