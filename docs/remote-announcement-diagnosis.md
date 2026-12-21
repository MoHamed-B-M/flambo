# Remote announcement popup — final diagnostic findings

This is the Phase 4 report for the "version 1 is fetched but the announcement popup does not appear" investigation. Phases 1–3 added logging only; no behaviour changed.

## Where the popup can be stopped

The announcement travels through these stages. Each stage has a log line so a logcat capture identifies the exact failure point.

| Stage | Code | Success log / failure log | Tag |
| --- | --- | --- | --- |
| 1. Fetch | `RemoteConfigJson.fetchOrNull()` | `Fetched from <source>` + raw JSON + parsed config | `RemoteConfigJson` |
| 2. Parse | `RemoteConfigJson.fromJson()` | `Announcement key check: ...` when the object is missing or disabled | `RemoteAnnouncement` |
| 3. Startup gate | `MainActivity` `LaunchedEffect` | `Startup announcement check: ...` | `RemoteAnnouncementStartup` |
| 4. Apply | `RemoteConfigManager.apply()` | `Apply skipped: ...`, `Apply failed after backup` | `RemoteConfigManager` |
| 5. Version gate | `RemoteAnnouncement.matchesAppVersion()` | `logVersionGate` result and matched token | `RemoteAnnouncement` |
| 6. showOnce gate | `RemoteAnnouncement.shouldShow()` | `logShowDecision` with result and reason | `RemoteAnnouncement` |
| 7. Queue | `MainActivity` | `Announcement queued for display: id='...'` | `RemoteAnnouncementStartup` |
| 8. UI render | `MainActivity` `LaunchedEffect` | `RemoteAnnouncementDialog rendered` / `NOT rendered ... blockedBy=[...]` | `RemoteAnnouncementStartup` |

Filter a run with:

```sh
adb logcat -s RemoteConfigJson:* RemoteConfigManager:* RemoteAnnouncement:* RemoteAnnouncementStartup:* RemoteConfig:*
```

## Findings

### 1. The bundled asset is not the remote source (most likely cause)

`RemoteConfigSource` fetches from GitHub raw URLs: `main` by default, or `2.0` when the beta toggle is on. `RemoteConfigJson.fromAsset()` is only used as a fallback when creating a safe backup — never for the popup. Therefore editing `app/src/main/assets/remote_config.json` in your local checkout does not change what the app fetches. The fetched config must contain the `announcement` object on the selected GitHub branch. Confirm with the `Fetched from ...` raw JSON log: if it has no `announcement`, this is the cause.

### 2. Manual "Check for remote updates now" never shows the popup

`settingsSections.kt` fetches the config, stamps fetch time/version, and shows a snackbar. It does not update `pendingRemoteAnnouncement` or call `shouldShow()`. The announcement is evaluated only in `MainActivity`'s startup `LaunchedEffect`. A manual check that reports version `1` is therefore not evidence that the popup path ran.

### 3. Startup skips the whole flow unless Home is the start destination

`shouldRunRemoteStartup()` requires `remoteControlEnabled == true` and `startDestination == "Home"`. If onboarding is still required (fresh install or an older `lastRunVersion`), startup returns before fetching and no announcement is evaluated. The 2.0 welcome dialog is also a UI-level blocker for a queued announcement.

### 4. A failed apply returns before the announcement gate

`MainActivity` stamps `lastRemoteConfigVersion` as soon as the fetch succeeds, then calls `apply()`. If apply fails (safe backup unavailable/failed, or an exception), the coroutine returns at the `RemoteApplyResult.Failed` branch *before* the announcement gate. This produces exactly the reported symptom: version `1` visible in settings, no popup. Look for `Remote update skipped: ...` or `Apply failed after backup`.

### 5. `showOnce` suppresses a previously dismissed id

`shouldShow()` rejects the announcement when `showOnce` is true and `id` equals `lastSeenRemoteAnnouncementId`. The marker is written only in `dismissRemoteAnnouncement()` after the dialog is dismissed. The bundled id `beta-popup-001` will not reappear once dismissed. Use a new `id` to re-test.

### 6. Version matching is exact, not semantic

`targetAppVersions` is tokenised on commas, semicolons, spaces and newlines; a token matches only `*`, `all` (case-insensitive), or an exact `BuildConfig.VERSION_NAME`. `2.0` does not match `2.0.1`. The log prints the current version, raw target, tokens and matched token.

### 7. JSON keys are case-sensitive and required fields must be non-blank

`id`, `title`, `message`, `buttonText`, `actionUrl`, `showOnce` and `targetAppVersions` are read with those exact lowercase names. A missing `announcement` object, wrong casing, or a blank `id`/`title`/`message` drops the announcement during parsing — the config still parses and version `1` still displays.

### 8. A queued announcement can still be held back by the UI

`RemoteAnnouncementDialog` renders only when `!showAnnouncementDialog && recoverySession == null`. Phase 3 logs the blockers. This is usually transient (welcome dialog or crash recovery open) rather than a permanent suppression.

## Recommended follow-ups (not part of the diagnostics)

1. Let the manual Settings check surface the announcement too, using the same `shouldShow()` gate.
2. Move the announcement gate before the apply result check, or continue to it when apply fails, so a backup failure cannot silently hide the popup.
3. Add a selectable "bundled asset" remote source for local testing, or document that testing requires pushing the asset to the chosen GitHub branch.
4. Consider a debug "reset seen announcement id" action for re-testing `showOnce` ids.
