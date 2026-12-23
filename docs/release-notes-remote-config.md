# Release notes formatting via Remote Config

Update-sheet release notes are controlled entirely by `app/src/main/assets/remote_config.json` (or the selected remote source). No new APK is needed to change how notes render or to replace the notes for one release.

## Fields

| Field | Type | Default | Effect |
| --- | --- | --- | --- |
| `releaseNotesMode` | `clean_text` / `raw` / `markdown` | `clean_text` | `clean_text` strips Markdown syntax and renders readable paragraphs with hanging bullets; `raw` shows GitHub notes verbatim; `markdown` uses the existing Markdown renderer. |
| `releaseNotesCleanupRules` | `[{ "regex": "...", "replacement": "..." }]` | `[]` | Regex replacements applied to notes before mode rendering. Invalid regexes are ignored. |
| `releaseNotesOverrides` | `{ "v2.1.0": "Plain text notes" }` | `{}` | Per-version plain-text notes that take priority over `releaseNotesMode` and GitHub notes. Key must match the release `tag_name` (e.g. `v2.1.0`). |

Resolution order in `ReleaseNotesResolver`: per-version override → cleanup rules → mode.

## Verifying the remote path

1. Fetch the live config served to the app:
   `https://raw.githubusercontent.com/MoHamed-B-M/flambo/2.0/app/src/main/assets/remote_config.json`
   (HTTP 200 with `releaseNotesMode`, `releaseNotesCleanupRules`, `releaseNotesOverrides` confirms the remote path carries the new fields).
2. Push a change to `releaseNotesMode` or add an entry to `releaseNotesOverrides` on that branch.
3. In the app, enable Remote Config, pick the **2.0 (beta)** or **Bundled asset (local)** source if needed, then tap **Apply remote config now** under Settings → Remote control (or allow the startup fetch). `MainActivity` observes `activeRemoteConfigJsonFlow`, so the next opened update sheet renders the new notes immediately.
4. To test without pushing to GitHub, use **Test release notes formatting** in Settings → Remote control: pick a mode, optionally enter override text for the installed version, and tap **Apply preview**. **Reset** restores bundled defaults. This writes only the active config JSON, leaving feature flags and announcements untouched.

Note: the `main` source URL currently has no `remote_config.json` asset; use the `2.0` or `Bundled asset (local)` source for remote-config testing.
