# StreamHub Pocket development roadmap

Primary target: Retroid Pocket 5. Android phones and tablets are secondary responsive targets.

## Milestone 1 — Project foundation
- [x] Kotlin / Jetpack Compose application module
- [x] Initial dark landing screen
- [x] Landscape-first manifest configuration
- [ ] Add and verify Gradle wrapper
- [ ] Build and launch on Retroid Pocket 5 or Android emulator

## Milestone 2 — Handheld interface
- [ ] Landscape home screen with featured title and poster rows
- [ ] D-pad / analog focus navigation
- [ ] A / B / Start / Select behavior
- [ ] Search and settings screens
- [ ] Controller input diagnostic screen

## Milestone 3 — Metadata
- [x] Popular movies and details view
- [ ] TMDB search screen (API layer exists)
- [x] Poster loading with Coil
- [ ] Local configuration for API credentials; no secrets committed

## Milestone 4 — Playback
- [x] Media3 player screen (not yet tested on device)
- [x] Gamepad playback controls (not yet tested on device)
- [ ] Subtitle and audio track selection
- [ ] Playback compatibility testing on device

## Milestone 5 — Providers and plugins
- [ ] Stable provider API and permission model
- [ ] Repository descriptor and validation
- [ ] Manual ZIP installation with archive safety checks
- [ ] Nuvio / Retroid compatibility adapters after formats are verified

## Milestone 6 — Offline library
- [ ] WorkManager background downloads
- [ ] Wi-Fi-only default and configurable network policy
- [ ] Configurable concurrent download count
- [ ] Internal storage and SAF-selected SD-card storage
- [ ] Resume support where the server supports HTTP range requests
- [ ] Media3 offline playback integration where supported

## Milestone 7 — Release
- [ ] Automated build and tests
- [ ] Retroid Pocket 5 hardware QA
- [ ] Signed release APK / AAB
- [ ] Release notes and versioning

Features not checked above are planned, not implemented.
