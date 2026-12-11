# Release Notes - Flambo 2.0

**Branch:** `2.0`  
**Commit range:** `v1.7.4+14..origin/2.0` (149 commits)  
**Note:** Tag `1.7.4` does not exist in this repo; `v1.7.4+14` is used as the previous release reference.

## What's new

* **Brand-new UI:** Flambo 2.0 gets a redesigned, modern interface with cleaner navigation, smoother motion, and a refreshed home/recording experience. (`9af4402`, `14b8b13`, `5f2a841`, `f95cdc7`, `aa543b5`, `2345922`, `ce62740`, `dcd8ecf`, `fd1435b`, `4b9995d`, `7cb48f2`)
* **Built-in audio editor:** Trim, cut, insert, merge, adjust speed/volume, add cover art, and export edited recordings without touching the original file. (`751aa3d`, `c50ef9c`, `08fd95d`, `0677ea2`, `7faa42b`)
* **Open audio in Flambo:** Open audio files from other apps directly in Flambo’s editor (“Open with”). (`7faa42b`)
* **Offline speech-to-text (Whisper):** Transcribe recordings on-device with Whisper, including model download/import management, language selection, cancellation, and transcription fixes. (`73a3fbd`, `843104a`, `96a8a8e`, `cda1b4a`, `3963efb`, `6df03d4`, `0ef4da9`, `4784c0b`, `cd05e3b`, `b836964`, `dad0922`, `1936c3e`, `b30918e`, `02ef8e4`, `e827af6`)
* **More recording formats & codec support:** Added recording format options and final encoding support for M4A/AAC, WAV, FLAC, OGG/Vorbis, Opus, and related capture/planning fixes. (`99e74a6`, `c153060`, `f31ec66`, `78ad554`, `c200f7f`, `d833ffc`, `b1755c7`, `74484a2`, `da4bf2e`, `f178034`, `4b9d84b`, `3075174`, `26c08fa`)
* **Microphone & input controls:** Pick a specific microphone input, handle live input changes, deduplicate inputs, and improve Bluetooth headset routing. (`b22ed2d`, `78e08e9`, `dd6f971`, `bef2007`, `da4bf2e`)
* **Location tagging:** Optionally tag recordings with one-shot location coordinates (with permission handling). (`4c6a24d`, `f3af4f0`)
* **Bookmarks & playback improvements:** Add bookmarks during recording/playback/review, scrub by chunks, and improve playback behavior. (`f1288fb`, `01ac73e`, `2e174a5`, `2555ca4`)
* **Organization & library tools:** Sort/filter recordings, organize recordings into folders (including cleaned/favorite/tagged flows), edit recording details, and configure file naming. (`ee3f314`, `e827af6`, `fa7af6e`, `d6f9d7c`, `f7414b7`, `d5a31f1`, `a9cfedd`, `fb4b9f0`)
* **Auto-backup & crash recovery:** Save long recordings in chunks, choose an auto-backup interval, and recover interrupted/staged takes after interruptions/crashes. (`fdc94fb`, `53b36c2`, `9596591`, `2a8816d`, `cab81cd`)
* **Storage & file handling:** Support exact save folder/default Recorder location and make cleaned audio copies visible/playable. (`1b0596d`, `d5a31f1`)
* **Personalization & appearance:** New appearance options including app fonts (font picker/catalog, custom font import, Google Sans Rounded), black-and-white mode, AMOLED-friendly styling, and motion/accessibility controls. (`c87e4b8`, `01918a4`, `1c7194c`, `4dc3526`, `9189659`, `c5c4e99`, `094adbf`, `b40aaab`, `8711c96`, `7cb48f2`, `9555962`)
* **2.0 welcome / version announcement:** Added version tracking and a Material 3 welcome sheet for the 2.0 release, with a debug rerun trigger in settings. (`52a6769`, `9aabb24`, `edebd90`, `10e4c11`)
* **Automation & shortcuts:** Added automation triggers (Key Mapper/Tasker) and fixed recorder shortcut/start behavior. (`2555ca4` era follow-ups, `e65ee42`, `c9621a1`)
* **Customizable app name in launcher:** Choose between "Flambo" (default) and "Recorder" in Settings → Appearance → App name. Implemented via activity-aliases toggled through PackageManager, without killing the app process. (`bfcca17`)
* **Expressive paused-take actions:** The "Resume recording" and "Save & exit" buttons on the paused recording screen now share the same bouncy shape-morphing press animation (corner-radius morph + content scale) as the main Record button, using independent interaction sources per button. (`bfcca17`)
* **Reliability & fixes:** Improved recording interruption handling, permission/lint/build fixes, notification/playback fixes, UI fixes, and general stability improvements across the 2.0 branch.
* **Project/docs/build updates:** README refresh, screenshots placeholder, launcher icon update, Dependabot, CI/build updates, and contact/security doc updates. (`3754bac`, `a52672c`, `2704b18`, `4177b8d`, `5e79d41`, `11beb5e`, `fd435e0`, `f913e84`, `9a9630a`, `a1ea54b`, `906d354`, `2e174a5`, `eb7e022`)

## Detailed changes (by area)

### Editor (new)
- `751aa3d` feat(editor): add non-destructive timeline core (#85)
- `c50ef9c` feat(editor): add AAC export and explicit encoder mapping (#87)
- `08fd95d` feat(editor): render PCM timelines and validate exports (#88)
- `0677ea2` feat(editor): decode external audio and extract waveform peaks (#89)
- `7faa42b` feat(editor): add integrated editor UI and Open With entry (#91)

### Recording formats / codecs / capture
- `99e74a6` feat(recording): add format options model, preferences and capability checks
- `c153060` build: switch bundled codecs to resolvable LGPL libraries
- `f31ec66` fix(recording): gate audio device address access by SDK
- `78ad554` fix(recording): use AndroidX RequiresApi annotation
- `c200f7f` feat(record): wire recording config into capture and merge planning
- `d833ffc` fix(record): declare recorder permission guard for lint
- `b1755c7` feat(settings): expose recording format and capture preferences
- `74484a2` feat(codecs): wire FLAC, Vorbis and Opus final encoding
- `da4bf2e` feat(codecs): wire planner, controller and settings for final encoding
- `f178034` fix(codecs): write Opus input PCM through a short view
- `4b9d84b` test(codecs): correct WAV reader fixture values
- `3075174` Update expected value in WavPcmReaderTest
- `26c08fa` Update output array size in WavPcmReaderTest

### Microphone / routing / location
- `b22ed2d` feat(recording): support explicit and live microphone selection
- `78e08e9` fix(microphone): deduplicate inputs and route Bluetooth headsets
- `dd6f971` fix(microphone): copy platform input array to stable type
- `bef2007` fix(microphone): build concrete platform input array
- `4c6a24d` feat(location): tag recordings with one-shot coordinates
- `f3af4f0` fix(location): declare coarse location permission for fine location requests

### Speech-to-text / Whisper
- `73a3fbd` refactor(stt): drop Vosk and scaffold whisper.cpp JNI build
- `843104a` feat(stt): add whisper JNI bridge (Phase 2)
- `96a8a8e` feat(stt): add WhisperModelManager and wire model loading (Phase 3)
- `cda1b4a` feat(stt): add WhisperTranscriptionService with AudioRecord (Phase 4)
- `3963efb` manifest: register WhisperTranscriptionService
- `6df03d4` fix(stt): suppress MissingPermission lint for AudioRecord
- `0ef4da9` feat(stt): wire AudioRecord to JNI with ring buffer and states (Phase 5)
- `4784c0b` feat(settings): add Whisper speech settings with language selector (Phase 6)
- `cd05e3b` fix: use existing icons/tiles in settings
- `b836964` fix: restore settingsSections to working state with Whisper speech section
- `b30918e` fix(stt): make whisper transcription return text (#18)
- `dad0922` feat(stt): add importable speech-model manager
- `1936c3e` fix(ui): show each model's size before download
- `02ef8e4` feat(stt): allow cancelling in-progress transcription
- `e827af6` feat(library): add sorting and filtering for recordings (includes STT-related library work in merged stream)
- `6aef1f5` feat(stt): polish speech model manager screen

### Bookmarks / playback / review
- `f1288fb` feat(bookmarks): add Room bookmark entity and relationship model
- `01ac73e` feat(bookmarks): add playback, recording, review, and chunked scrub
- `2555ca4` build: bump media3 to 1.11.1 for notification icon fix
- `b4696fa` fix: contain Media3 opt-in to PlaybackService
- `3db350f` fix: resolve lint API and Media3 opt-in errors
- `739b08c` fix: guard microphone FGS type to API 30
- `fd1435b` fix: ignore waveform cancellation on playback screen
- `ce62740` feat: flatten row progress wave while paused
- `aa543b5` feat: add elastic expressive transport controls
- `2345922` fix: spring transport controls back after tap

### Organization / metadata / naming / storage
- `ee3f314` feat(data): add recording metadata fields and db migration
- `e827af6` feat(library): add sorting and filtering for recordings
- `a9cfedd` feat(recording): add configurable file naming pattern
- `fb4b9f0` fix(recording): resolve phase 3 naming pattern build errors
- `2782ee2` feat(metadata): tag audio files with title and author metadata
- `fa7af6e` feat(metadata): add edit details sheet for recordings
- `d6f9d7c` fix(metadata): resolve sample rate metadata compile error
- `f7414b7` feat(recordings): organize cleaned, favorite, and tagged recordings into folders
- `d5a31f1` fix(recordings): make cleaned copies visible and playable
- `1b0596d` feat(storage): support exact save folder and default Recorder location

### Auto-backup / interruption / recovery
- `fdc94fb` feat(record): pause active take on audio focus loss
- `53b36c2` feat(settings): add auto-backup interval settings
- `9596591` feat(record): rotate recording chunks for auto-backup intervals
- `2a8816d` feat(recovery): offer crash recovery for staged recording chunks
- `cab81cd` fix(audio): map extractor sample flags to muxer buffer flags

### Appearance / fonts / motion / settings
- `c87e4b8` feat(fonts): add font catalog and preferences foundation
- `01918a4` feat(fonts): add app font picker and theme wiring
- `1c7194c` feat(fonts): resolve selected font at theme root
- `4dc3526` feat(fonts): support imported custom font files
- `9189659` feat(fonts): add bundled Google Sans Rounded font assets
- `c5c4e99` feat(fonts): wire bundled Google Sans Rounded into typography
- `094adbf` feat(fonts): preview fonts in the App looks picker
- `b40aaab` feat(fonts): restore saved font without cold-start flash
- `8711c96` feat(theme): add black-and-white and AMOLED toggles
- `9555962` feat(settings): split settings into grouped category screens
- `7cb48f2` feat(settings): add accessibility motion controls and app-wide motion polish
- `4b9995d` feat(ui): add expressive motion, switches and hold-to-confirm deletes

### Welcome / announcement
- `52a6769` feat(announcement): track version state for 2.0 welcome dialog
- `9aabb24` feat(announcement): add M3 2.0 welcome sheet
- `edebd90` feat(announcement): wire welcome sheet state and preferences
- `10e4c11` feat(announcement): add debug rerun trigger in settings

### Automation / shortcuts / UX fixes
- `e65ee42` feat: automation triggers (Key Mapper / Tasker) (#15)
- `c9621a1` fix: open the recorder page when a shortcut starts a take (#16)
- `2beadd0` fix(ui): stop the 140dp void between month sections (#19)
- `e235886` fix(recording): adapt paused-take actions to narrow widths

### Customization / launcher
- `bfcca17` feat(settings): add customizable app name in launcher (Flambo / Recorder) via activity-aliases
- `bfcca17` feat(recording): add ExpressiveActionButton with shape-morphing press animation to paused-take actions

### Docs / branding / maintenance / CI
- `fd435e0` chore: point contact email at benmohamedm715@gmail.com (#20)
- `11beb5e` Revise SECURITY.md for version support and reporting
- `5e79d41` Add Dependabot configuration for dependencies
- `3754bac` docs: refresh README for 2.0
- `a52672c` docs: replace screenshots with coming-soon placeholder
- `2704b18` docs: use big shield badge for screenshots placeholder
- `4177b8d` chore: update launcher icon to IconKitchen set
- `f913e84` ci: make 2.0 the live dev branch
- `9a9630a` ci: keep 2.0 builds as artifacts only
- `a1ea54b` ci: trigger build
- `906d354` chore: trigger build
- `2e174a5` ci: retrigger 2.0 build
- `eb7e022` ci: trigger 2.0 build
- `721927b` ci: trigger build for phase 3 verification

### Community

We are excited to share that **Flambo** was recently featured by **@git.mate** on Instagram. A sincere thank you to **@git.mate** for the mention and support.

* **Watch the Instagram Reel:** [https://www.instagram.com/reel/DgoV89cix5E/](https://www.instagram.com/reel/DgoV89cix5E/)
* **Watch the Flambo video:** [screenshots/flambov.mp4](https://github.com/MoHamed-B-M/flambo/blob/2.0/screenshots/flambov.mp4)

