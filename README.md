# StreamHub Pocket

Native Android streaming companion built with Kotlin and Jetpack Compose, primarily targeted at the Retroid Pocket 5.

## Included in the 0.4.2 integration

- Media3 playback foundation for supported direct media streams.
- TMDB metadata and artwork lookup.
- Source browsing and source search UI.
- Offline download management foundation.
- Landscape-first handheld interface and controller support.
- GitHub Actions build workflow.

## Build status

This is an in-development project. Features require compilation, API review and device testing before they should be considered production-ready. Plugin adapters and source-specific playback integrations are not yet complete.

## Requirements

- Android Studio (current stable release)
- JDK 17
- Android SDK 35

## Build

Open the repository in Android Studio and sync Gradle. Build with:

```bash
./gradlew assembleDebug
```

The Gradle wrapper is not included in this archive; generate it with the Gradle version compatible with the Android Gradle Plugin before using the command above.

## TMDB configuration

Add the following to the untracked project-root `local.properties`:

```properties
TMDB_API_KEY=your_32_character_v3_api_key
```

The app uses TMDB v3 API-key query authentication over HTTPS. Do not commit credentials. A key embedded in an APK can be extracted; a public release should use a backend credential proxy.

## Download architecture

The current Media3 download foundation is not yet verified end to end. The approved expansion plan covers direct media downloads, supported HLS/DASH VOD, bounded live capture, audio-only formats and supported-site extraction. These capabilities are planned and must not be represented as implemented until built and tested.

- [Download engine architecture](docs/DOWNLOAD_ENGINE_ARCHITECTURE.md)
- [Download engine implementation plan](docs/DOWNLOAD_ENGINE_IMPLEMENTATION_PLAN.md)
- [Current download status and test checklist](docs/DOWNLOADS.md)

## Legal and source policy

Only integrate sources and download content where the user is authorized and the provider permits it. Do not bypass DRM, paywalls, authentication or download restrictions. Site extraction is limited to supported, authorized resources; it does not imply universal website compatibility.

The Super Video Downloader repository is a GPL-3.0 research reference only. StreamHub Pocket's plan is to preserve licensing flexibility and independently implement compatible functionality; no GPL-covered source is to be copied or adapted. Review every dependency and its transitive licences before adoption.
