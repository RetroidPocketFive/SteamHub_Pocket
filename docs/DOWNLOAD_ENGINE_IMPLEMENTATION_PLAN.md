# Download engine expansion — implementation plan

Status: DE-1 contracts/policy and a first DE-2 progressive HTTP engine implementation are present on the feature branch. CI validation and lifecycle/persistence integration remain in progress.

Target: Retroid Pocket 5 / Android. All implementation remains isolated on feature/download-engine-expansion; main is unchanged.

## Decisions

- Preserve StreamHub Pocket's licensing flexibility.
- Independently implement architecture and behaviour; do not copy or adapt GPL-3.0 source from [Super Video Downloader](https://github.com/alexch33/super-video-downloader).
- Full target scope: direct files, HLS, DASH, bounded live capture, audio-only downloads, resumable transfers and supported-site extraction.
- Retain Media3 for supported adaptive VOD downloads and offline playback.
- Use a common coordinator and engine contracts; keep source adapters independent from transfer engines.
- Respect source permissions and user authorisation. No DRM, licence, paywall, authentication or provider-control circumvention.
- Implement on this feature branch; do not commit feature work directly to main.

## Entry conditions

Before implementation:

1. Restore a reproducible Android build on canonical main.
2. Capture exact Gradle/compiler diagnostics and fix the baseline separately.
3. Add/verify the Gradle wrapper and ensure one authoritative CI build workflow.
4. Confirm the baseline APK can be assembled in CI.
5. Review current download code and distinguish verified behaviour from code merely present.

Do not mix build repair with downloader feature changes. Build fixes should be separate, reviewable commits or PRs.

## Work packages

### DE-0 — Baseline and code audit (P0)

- [ ] Verify branch baseline and CI status.
- [ ] Reproduce and record current build failure.
- [ ] Review Downloads.kt, StartDownload.kt, DownloadsScreen.kt and VideoDownloadService.kt.
- [ ] Identify Media3 cache/index semantics and migration requirements.
- [ ] Inventory current storage behaviour on internal and removable volumes.
- [ ] Identify lifecycle, concurrency, notification and Android foreground-service constraints.
- [ ] Record existing tests and gaps.

Exit: clean baseline build; current behaviour and constraints documented; no feature implementation mixed into build repair.

### DE-1 — Contracts, policy and persistence (P1)

- [x] Define typed DownloadRequest, DownloadCapability, DownloadFormat, DownloadJob, DownloadProgress and terminal/error states.
- [x] Define DownloadEngine and DownloadEngineRegistry contracts.
- [x] Implement deterministic engine selection and explicit unsupported results.
- [x] Add source capability and user-authorisation checks before enqueue.
- [x] Define opaque credential references and reject credentials over HTTP; never place raw credentials in worker input.
- [ ] Define queue persistence implementation and migration from existing Media3 download records (repository interface only so far).
- [x] Add unit tests for engine selection and policy enforcement; state-transition tests remain pending.

Exit: contracts, registry and policy compile; unit-test CI is being enabled. Existing Media3 records are not yet migrated into the common repository.

### DE-2 — Direct HTTP/HTTPS engine (P1)

- [x] Add an isolated progressive HTTP(S) engine with hashed job filenames, sanitized titles and HTML-response rejection; MIME/extension policy still needs expansion.
- [x] Implement validator-gated Range resume with If-Range and strict 206 Content-Range offset validation.
- [x] Persist ETag/Last-Modified sidecar metadata and validate response length where supplied.
- [x] Handle bounded redirects manually; reject HTTPS downgrade and do not forward credential headers.
- [x] Require explicit allowInsecureHttp in engine selection; credential references are rejected by this engine.
- [ ] Add retry/backoff, cancellation, pause/resume and process-restart recovery. (Transient retries and in-process pause/resume/cancel are implemented; durable rehydration is pending.)
- [ ] Add integrity checks where a trusted checksum is supplied.
- [ ] Test malformed URLs, redirect chains, servers without range support, expired signed URLs and interrupted transfers.

Current status: initial engine and protocol unit tests are added. It is not yet wired into application composition or the user-facing queue, and process-restart recovery, integration tests and a green CI run for this code are still pending. Do not treat DE-2 as complete.

### DE-3 — Media3 adaptive VOD engine (P1)

- [ ] Wrap the existing Media3 DownloadManager/DownloadService rather than creating a competing cache.
- [ ] Support permitted, non-DRM HLS and DASH VOD manifests.
- [ ] Expose selectable tracks/quality and estimated size when Media3 can determine them.
- [ ] Preserve request headers securely and scope them to the source host.
- [ ] Reconcile engine state with the common queue and offline player.
- [ ] Test manifest/segment failures, expired credentials, cancellation, app restart and airplane-mode playback.

Exit: supported HLS/DASH VOD can be downloaded, resumed where Media3 supports it, and played offline.

### DE-4 — Live capture (P2)

- [ ] Define explicit live-capture capability and source-permission checks.
- [ ] Implement bounded capture for supported, non-DRM HLS live resources first.
- [ ] Investigate DASH live support separately; do not promise it until tested.
- [ ] Require duration and/or maximum-size limits, free-space checks and user confirmation.
- [ ] Handle sliding manifests, discontinuities, missing segments, network loss and graceful finalization.
- [ ] Evaluate muxing/remuxing needs and maintained Android-compatible libraries; review licences before selection.
- [ ] Test partial recordings, storage exhaustion, process death and offline playback.

Exit: a permitted test live stream can be captured within configured limits and finalized into a playable local asset. No DRM handling.

### DE-5 — Site extraction adapter (P2)

- [ ] Evaluate yt-dlp-based and other maintained extraction options for Android packaging, ABI coverage, app size, update strategy, security and licences.
- [ ] Keep extraction separate from transfer engines.
- [ ] Accept only user-supplied page URLs and supported extractor targets.
- [ ] Return normalized title, duration, thumbnails and selectable format descriptors.
- [ ] Require explicit format selection where multiple qualities or audio/video combinations exist.
- [ ] Route only permitted, non-DRM resolved media URLs to direct or adaptive engines.
- [ ] Do not execute remote scripts, bypass login/paywall/DRM controls or defeat provider restrictions.
- [ ] Add extractor version pinning, update review, diagnostics redaction and a site compatibility test matrix.

Exit: at least one explicitly supported, legally downloadable test site resolves and downloads an authorized sample through the normal coordinator; unsupported sites fail clearly.

### DE-6 — Storage, queue and UX integration (P1/P2)

- [ ] Unify progress, pause, resume, cancel, retry, delete and completed states.
- [ ] Retain Wi-Fi-only as default, with configurable network policy.
- [ ] Configure bounded concurrency and per-job/global storage limits.
- [ ] Support app-private internal storage and user-selected removable storage with persisted SAF access where needed.
- [ ] Handle card removal/reinsertion and revoked permissions without losing job metadata.
- [ ] Show source, selected format, quality, estimated/actual size, destination and failure reason.
- [ ] Keep D-pad/controller focus and accessible status feedback.
- [ ] Verify queue recovery after force-stop/restart and offline playback in airplane mode.

Exit: all engines use one queue and downloads UI; internal and SD-card workflows pass device QA.

### DE-7 — Security, licensing and release verification (P0 before release)

- [ ] Complete dependency and transitive licence inventory.
- [ ] Confirm no GPL-3.0 source has been copied/adapted from the research reference.
- [ ] Add required third-party notices for accepted dependencies.
- [ ] Review URL validation, redirect policy, header/cookie scoping and secret storage.
- [ ] Review logs/crash reports for token, cookie and signed-URL leakage.
- [ ] Run unit, integration and instrumentation tests.
- [ ] Run static analysis and dependency vulnerability checks.
- [ ] Test on Retroid Pocket 5 with internal and removable storage.
- [ ] Update user documentation with supported formats, source limitations and legal boundaries.

Exit: CI passes, licence/security reviews are recorded, and hardware QA is complete.

## Proposed delivery sequence

| Increment | Scope | Deliverable |
|---|---|---|
| 0.4.2 | Existing build repair (separate baseline work) | Reproducible debug APK |
| 0.5.0 | DE-1 + DE-2 | Common contracts and reliable direct-file downloads |
| 0.5.x | DE-3 + DE-6 foundations | Unified queue with supported HLS/DASH VOD |
| 0.6.0 | DE-4 | Bounded live HLS capture |
| 0.6.x | DE-5 | Site extraction adapter and supported-site matrix |
| 0.7.0 | DE-6 + DE-7 | Unified downloads, storage and offline QA |

Version labels are planning targets, not release commitments.

## Acceptance matrix

| Scenario | Expected result |
|---|---|
| Permitted HTTPS MP4 with Range support | Download, pause, resume and complete |
| Permitted HTTP media URL | Explicit warning/opt-in; no credentials sent |
| Server does not support Range | Clear restart-from-zero behaviour; no corrupt append |
| HLS VOD, non-DRM | Media3 offline download and playback |
| DASH VOD, non-DRM | Media3 offline download and playback where supported |
| Supported live HLS, non-DRM | Bounded capture, graceful stop and playable output |
| Supported website page | Extract formats; download only authorized media |
| DRM-protected or restricted source | Refuse download; do not attempt circumvention |
| Cross-origin redirect | Sensitive headers are not leaked |
| SD card removed during transfer | Job remains recoverable and reports unavailable storage |
| App restarted during transfer | Queue state reconciles and resumes safely |
| Airplane mode after completion | Completed item plays without network |

## Risks and mitigations

- Build instability: resolve the existing baseline before feature code.
- Media3 cache/index conflicts: preserve one authoritative Media3 manager and define migration before changing storage.
- Site extractor churn: pin versions, isolate behind an adapter and maintain a compatibility matrix.
- Android background restrictions: validate foreground-service types/limits and test long-running tasks on target Android versions.
- SD-card variability: use Android storage APIs and persisted permissions rather than assuming stable filesystem paths.
- Legal/licensing drift: review every dependency and version; do not import GPL-3.0 source.
- Source policy differences: require explicit capabilities and refuse unsupported or unauthorized downloads.

## Branch and merge policy

- Working branch: feature/download-engine-expansion.
- Base: current main commit at branch creation.
- Keep main unchanged while planning and implementation are reviewed.
- Use focused commits and keep CI green.
- Open a draft PR for the plan first; implementation PRs should include tests and evidence.
- Merge only after review, successful CI and acceptance criteria for the relevant increment are met.
