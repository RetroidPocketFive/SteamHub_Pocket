# StreamHub Diagnostics

StreamHub Diagnostics is an opt-in local diagnostic recorder for investigating provider browser, add-on lookup, playback, and download problems.

## Enable it

1. Open **Settings** in StreamHub Pocket.
2. Find **StreamHub Diagnostics**.
3. Turn **Enable diagnostic logging** on.
4. Use the app normally and reproduce the issue.
5. Choose **Export log** and save `StreamHub-Diagnostics.txt`.
6. Share the exported report when asking for help.

The setting is stored locally and remains enabled after the app closes or the device restarts. It stays enabled until manually switched off. Logging is off on a fresh install.

## What is recorded

- App version, Android version, device model, and Android System WebView version.
- Provider page navigation, page load duration, main-frame and resource errors, HTTP status failures, SSL errors, JavaScript console errors, popup requests, and resources blocked by the built-in ad blocker.
- Stremio add-on catalogue, search, and stream lookup start/results/failures.
- Media3 player preparation, buffering/ready/ended state changes, playback start/stop changes, and player errors.
- VLC engine selection, preparation, playback start timeout, and exceptions.
- Download preparation, queueing, and failure events.
- Timestamps and a per-process session identifier to connect related events.

## Privacy and storage

- Logs are stored in the app's private internal storage.
- Nothing is uploaded automatically. Export only happens after the user chooses **Export log** and selects a destination.
- URL query strings and fragments are removed before logging.
- Cookie and authorization header values are not recorded; only header names are recorded when relevant.
- Common credential-like key/value fields are redacted.
- Logs are capped at approximately 1 MB per file, with one previous log retained.
- **Clear log** removes both retained diagnostic files.
- Turning diagnostics off stops new events but does not erase existing logs.

Diagnostic reports may still contain provider hostnames, page paths, titles, error messages, and device details. Review a report before sharing it.
