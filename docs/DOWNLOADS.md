# Downloads

Status: the existing Media3 foundation remains unverified end to end on the Retroid Pocket 5. On feature/download-engine-expansion, engine-neutral contracts, fail-closed source policy, deterministic engine selection and coordinator routing have now been added. A first standalone progressive HTTP(S) engine now exists on the feature branch. It supports validator-gated Range resume, manual bounded redirects, transient retry/backoff and in-process pause/resume/cancel. It is not yet connected to the app's active download queue; durable job rehydration and end-to-end transfer tests remain outstanding. Site extraction is not implemented.

## Current implementation snapshot

The current code uses Media3 DownloadManager, a DownloadService and one cache per app-visible storage volume. The current start path rejects non-HTTPS URLs and uses Media3 adaptive download preparation. Stremio direct stream URLs now preserve their declared request headers into playback and the download preparation path. The player keeps its Download action visible when playback controls auto-hide; HTTP-only provider streams show why download is unavailable rather than silently failing. Internal app storage and a removable card's app-specific directory are detected by the current storage helper.

These statements describe source code, not verified device behaviour. Build, service lifecycle, storage, resume and airplane-mode playback still require testing.

## Target download capabilities

The approved expansion plan targets:

- Progressive HTTP/HTTPS media files, with plain HTTP requiring explicit user opt-in and a security warning.
- Resumable transfers when server Range and validator semantics make resume safe.
- Supported non-DRM HLS and DASH VOD through Media3.
- Bounded capture of supported, permitted, non-DRM live HLS/DASH resources (DASH live support is subject to technical validation).
- Audio-only downloads and format/quality selection.
- Site extraction for supported user-supplied page URLs through a separately maintained extraction adapter.
- One queue for progress, pause, resume, retry, cancel, delete and offline playback.
- Internal storage and user-selected removable storage using Android-supported APIs.
- Wi-Fi-only by default and bounded concurrency/storage policies.

A source that can stream an item does not necessarily permit or technically support downloading it. The app must use explicit source capability and authorization checks.

## Security and source policy

- Do not bypass DRM, licence checks, paywalls, authentication or provider download restrictions.
- Do not send cookies or credentials over plain HTTP.
- Never forward sensitive headers to a different host on redirect without an explicitly reviewed policy.
- Keep credentials out of logs, URLs, WorkManager payloads and crash reports.
- Treat manifests, metadata, filenames, headers and extracted results as untrusted input.
- Site extraction is limited to supported content the user is authorized to download. No remote script execution or access-control circumvention.
- Do not assume every URL, website, codec, manifest or add-on is supported.

## Architecture and implementation

See:
- [Download engine architecture](DOWNLOAD_ENGINE_ARCHITECTURE.md)
- [Download engine implementation plan](DOWNLOAD_ENGINE_IMPLEMENTATION_PLAN.md)

The Super Video Downloader repository is a feature/behaviour research reference only. Its checked-in source is GPL-3.0; StreamHub Pocket will preserve licensing flexibility and independently implement functionality. No code from that repository is to be copied or adapted under this plan.

## Retroid Pocket 5 verification checklist

- [ ] Build and install a known-good APK.
- [ ] Download a permitted HTTPS progressive test file.
- [ ] Verify pause, resume, cancel, retry and app-restart recovery.
- [ ] Test HLS VOD and DASH VOD separately.
- [ ] Test internal storage and a removable SD card.
- [ ] Remove/reinsert the card during a transfer.
- [ ] Verify completed downloads play in airplane mode after app restart.
- [ ] Verify low-storage and network-loss behaviour.
- [ ] Verify controller navigation throughout the download UI.

Target capabilities remain planned until their engines are implemented and tested. The contracts, policy, engine selection and initial HTTP Range parsing have JVM unit tests. CI runs unit tests before APK assembly; the latest DE-2 CI result is pending.
