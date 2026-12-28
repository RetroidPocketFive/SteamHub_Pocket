# Download engine architecture

Status: proposed architecture only. This planning change does not implement any download engine.

## Goals and principles

Build a modular download subsystem for SteamHub Pocket that supports a broad range of user-authorised media resources without coupling the UI, source adapters, or player to one downloader. Preserve Kotlin, Android, Jetpack Compose and Media3, and support the Retroid Pocket 5, internal storage, removable SD cards, reliable background work and offline playback.

1. Capability-driven routing: a source must explicitly report whether a resource is playable, downloadable, live, DRM-protected, or restricted. Streaming support does not imply download permission.
2. Separate extraction from transfer: site extraction resolves a user-supplied page URL into metadata and selectable formats. A selected permitted format is handed to a transfer engine. Extraction is not permission to bypass provider controls.
3. Independent engines: protocol-specific implementations use common contracts.
4. Media3 remains the adaptive-media foundation for supported HLS/DASH offline downloads.
5. No arbitrary remote code execution: never execute scripts or binaries supplied by a remote page or add-on.
6. Security and source policy are defaults: do not bypass DRM, licences, paywalls, authentication or provider access controls.

## Proposed components

- DownloadCoordinator: validates requests, checks capabilities and policy, chooses an engine, and owns the job lifecycle.
- DownloadEngine: common contract for support inspection, enqueue, pause, resume, cancel, retry and progress.
- DownloadEngineRegistry: deterministic engine selection.
- DirectHttpEngine: progressive HTTP/HTTPS file transfers, range-aware resume and redirect handling.
- Media3AdaptiveEngine: supported HLS/DASH VOD downloads using Media3 offline APIs.
- LiveCaptureEngine: bounded capture of supported, permitted, non-DRM live HLS/DASH where technically feasible.
- SiteExtractionAdapter: resolves supported user-supplied website URLs into metadata and format descriptors. It is an extraction adapter, not an unrestricted downloader.
- DownloadStorage: abstracts internal app storage and user-selected removable storage, including persisted SAF permissions where required.
- DownloadRepository: persists jobs, source identity, format, destination, progress and completion.
- OfflineMediaResolver: exposes completed downloads to the player without network access.

Suggested package layout (adapt to the existing tree; avoid duplicate layers):

```text
downloads/
  api/                 # request, result, capability and engine contracts
  coordinator/          # routing, policy and lifecycle
  engines/
    direct/             # progressive HTTP/HTTPS
    media3/             # HLS/DASH VOD
    live/               # bounded live capture
  extraction/            # website URL extraction and format mapping
  storage/               # internal and SAF/removable storage
  persistence/           # queue and download metadata
  playback/              # offline media resolution
```

## Common request and capability model

The internal request should carry a stable job ID and source ID; title and optional metadata identifiers; resolved media URI and media type (progressive, HLS, DASH, audio-only, live); selected format/quality and known size/duration; references to headers/credentials (never plaintext secrets in worker input or logs); source-reported download capability and applicable user/source policy; destination storage ID and available-space estimate; and optional live-capture duration/size limits.

Capability results should distinguish playable, downloadable, live, DRM-protected, authentication-required, range-supported and offline-segment-supported. Unknown capability must not be treated as permission.

## Engine routing

1. Validate URI scheme and parse the resource.
2. Validate source capability, user authorisation and download policy.
3. Refuse DRM-protected or otherwise prohibited resources; never attempt decryption or licence circumvention.
4. Ask registered engines whether they support the resource and protocol.
5. Present quality/format choices where multiple safe formats exist.
6. Check storage availability and limits.
7. Enqueue through the selected engine and persist a recoverable job.
8. Route progress, pause/resume/cancel/retry and terminal state through the coordinator.
9. Verify completion and register the asset for offline playback.

An engine must return a typed unsupported result rather than silently falling back to an unrelated protocol.

## Protocol and format scope

- Progressive files: HTTP and HTTPS. HTTPS is preferred. Plain HTTP may be offered only as explicit user opt-in with an insecure-transport warning; never send credentials or cookies over HTTP.
- HLS VOD: Media3 offline downloads where manifest and segments are supported and not DRM-protected.
- DASH VOD: Media3 offline downloads where supported and not DRM-protected.
- Live HLS/DASH: bounded capture only when technically supported and permitted by the source. Require duration/size ceilings, free-space checks and clear recording state. A live manifest is not automatically a downloadable VOD asset.
- Audio-only: direct audio and supported audio renditions exposed by the source.
- Site extraction: evaluate maintained Android-compatible options, including yt-dlp-based options. Pin versions, audit transitive dependencies and licences, and expose only formats resolvable without bypassing access controls.
- Other protocols: do not enable arbitrary schemes by default. Add a protocol only after implementation, security and tests are reviewed.

## Authentication and network security

- Keep credentials out of URLs, logs, analytics, crash reports and WorkManager input payloads.
- Store reusable secrets only in an encrypted credential store backed by Android Keystore; workers receive opaque credential references.
- Scope cookies and headers to the originating host. Strip authorization and cookies on cross-origin redirects unless an explicitly reviewed policy permits forwarding.
- Never downgrade an authenticated HTTPS request to HTTP.
- Validate redirect chains, response content types, declared sizes and destination filenames.
- Treat extracted metadata, manifests, filenames and headers as untrusted input.
- Redact signed query strings and credentials from diagnostics.
- Enforce per-job and global storage/concurrency limits.

## Storage and offline playback

Support app-private internal storage and removable SD cards using Android-supported APIs. Prefer persisted SAF tree permissions for user-selected locations when broad filesystem paths are unavailable. A removed card must pause/fail gracefully without losing the job record; when it returns, revalidate the destination before resuming.

Keep Media3's offline index/cache consistent with the queue repository. Completed cached media must use a network-disabled source and be verified in airplane mode after an app restart.

## Super Video Downloader reference and licensing

The repository at https://github.com/alexch33/super-video-downloader is a research reference only. Its checked-in LICENSE is GNU GPL version 3. StreamHub Pocket has chosen to preserve licensing flexibility and independently implement compatible functionality.

- Do not copy, port, translate or adapt GPL-covered source files into StreamHub Pocket under this plan.
- Do not copy its assets, names, UI or distinctive implementation.
- Use it only to understand feature categories and public protocol behaviour.
- Independently design and implement contracts and adapters.
- Audit every proposed dependency's licence, transitive dependencies, Android compatibility, maintenance status and redistribution terms before adoption.
- Record notices and source obligations for each accepted dependency.

## Non-goals and hard boundaries

No DRM decryption, licence bypass, key extraction, Widevine circumvention, paywall bypass, credential theft or circumvention of provider download controls. No arbitrary JavaScript from remote pages or add-ons. No downloading from sources the user is not authorised to access or where the source does not permit it. No promise of universal website, codec, manifest or add-on compatibility.

## Verification

Every engine needs unit tests for routing, malformed inputs, state transitions, redirect/header policy, cancellation and retry. Integration tests must cover permitted resources, interrupted transfers, storage removal, low space, app restart and offline playback. Hardware QA must include the Retroid Pocket 5 and removable SD storage.

This document describes intended architecture, not existing functionality.
