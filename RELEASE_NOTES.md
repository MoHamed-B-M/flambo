# Flambo 2.0.1

A fresh 2.0.1 update focused on personalization and smoother recording controls.

## What's new

- **Choose your launcher name:** Pick **Flambo** (default) or **Recorder** from **Settings → Appearance → App name**. The launcher icon name updates without restarting the app (`DONT_KILL_APP` alias switch).
- **Expressive paused-recording actions:** **Resume recording** and **Save & exit** now use the same shape-morphing press animation as the main Record button (bouncy corner-radius morph + content scale), with independent press states for each button.
- **Version bump:** App version updated to `2.0.1` (`versionCode` 3).

## Details

### Customization
- Added launcher app-name selection backed by two `activity-alias` entries (`.AliasFlambo` / `.AliasRecorder`) targeting `MainActivity`.
- Persisted app-name choice in preferences and applied it via `PackageManager.setComponentEnabledSetting()`.

### Recording UI
- Added `ExpressiveActionButton` for paused-take actions to match the Record button's expressive motion language.
- Kept existing Resume/Save behavior and colors while improving press feedback.

## Notes
- Launcher label changes can take a moment to appear on some home screens.
- This release builds on Flambo 2.0 (redesigned UI, editor, Whisper transcription, recording/backup improvements, and more).
