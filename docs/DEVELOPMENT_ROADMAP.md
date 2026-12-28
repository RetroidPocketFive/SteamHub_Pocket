# StreamHub Pocket development roadmap

Primary target: Retroid Pocket 5. Android phones and tablets are secondary responsive targets.

Features not checked below are planned, not implemented. Hardware-dependent items require Retroid Pocket 5 verification.

## Milestone 1 — Project foundation
- [x] Kotlin / Jetpack Compose application module
- [x] Initial dark landing screen
- [x] Landscape-first manifest configuration
- [ ] Add and verify Gradle wrapper
- [ ] Restore a reproducible CI debug build
- [ ] Build and launch on Retroid Pocket 5 or Android emulator

## Milestone 2 — Handheld interface
- [ ] Landscape home screen with featured title and poster rows
- [ ] D-pad / analog focus navigation
- [ ] A / B / Start / Select behavior
- [x] TMDB movie search screen with debounced queries and detail navigation
- [ ] Settings screens
- [ ] Controller input diagnostic screen

## Milestone 3 — Metadata
- [ ] TMDB search and detail models
- [ ] Poster and backdrop loading with caching
- [ ] Local configuration for API credentials; no secrets committed

## Milestone 4 — Playback
- [ ] Media3 player screen
- [ ] Gamepad playback controls
- [ ] Subtitle and audio track selection
- [ ] Playback compatibility testing on device

## Milestone 5 — Providers and plugins
- [ ] Stable provider API and permission model
- [ ] Repository descriptor and validation
- [ ] Manual ZIP installation with archive safety checks
- [ ] Nuvio / Retroid compatibility adapters after formats are verified
- [ ] Complete a supported source workflow from installation to playback

## Milestone 6 — Download foundation and direct media
- [ ] Audit current Media3 download implementation and storage lifecycle
- [x] Define common download request, capability, job and engine contracts
- [x] Add deterministic engine registry and source permission checks
- [ ] Integrate the new progressive HTTP/HTTPS engine into the active app queue (engine class exists on the feature branch)
- [ ] Complete integration tests for Range resume, redirect policy, retry and lifecycle recovery (initial protocol validation and retry logic implemented)
- [ ] Reconcile queue persistence with existing Media3 download records

## Milestone 7 — Adaptive media and offline library
- [ ] Complete supported non-DRM HLS VOD downloads
- [ ] Complete supported non-DRM DASH VOD downloads
- [ ] Unified download queue and management UI
- [ ] Wi-Fi-only default and configurable network policy
- [ ] Configurable concurrent download count and storage limits
- [ ] Internal storage and user-selected removable SD-card storage
- [ ] Offline playback verification after app restart

## Milestone 8 — Advanced capture and site extraction
- [ ] Bounded capture of supported, permitted, non-DRM live HLS
- [ ] Evaluate and verify supported live DASH capture
- [ ] Audio-only downloads and format/quality selection
- [ ] Evaluate maintained Android-compatible site extraction options
- [ ] Implement isolated site extraction adapter for supported user-supplied URLs
- [ ] Publish supported-site and format compatibility matrix
- [ ] Verify unsupported/restricted/DRM resources fail safely

## Milestone 9 — Security, device QA and release
- [ ] Dependency and transitive licence audit
- [ ] Verify no GPL-3.0 source has been copied/adapted from the research reference
- [ ] Automated build, unit and integration tests (CI unit-test execution is enabled; DE-2 CI is pending and transfer integration tests remain outstanding)
- [ ] Retroid Pocket 5 hardware QA
- [ ] Internal and SD-card interruption/recovery tests
- [ ] Signed release APK / AAB
- [ ] Release notes and versioning

See [Download engine architecture](DOWNLOAD_ENGINE_ARCHITECTURE.md) and [Download engine implementation plan](DOWNLOAD_ENGINE_IMPLEMENTATION_PLAN.md) for detailed design and acceptance criteria.
