# StreamHub Pocket

Native Android streaming companion built with Kotlin and Jetpack Compose, primarily targeted at the Retroid Pocket 5.

## Included in the 0.4.1 integration archive

- Media3 playback foundation for supported direct media streams.
- TMDB metadata and artwork lookup.
- Source browsing and source search UI.
- Offline download management foundation.
- Landscape-first handheld interface and controller support.
- GitHub Actions build workflow.

## Build status

This is an in-development project. Features in the archive require compilation, API review and device testing before they should be considered production-ready. Plugin adapters and source-specific playback integrations are not yet complete.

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
TMDB_READ_ACCESS_TOKEN=your_api_read_access_token
```

Do not commit credentials. A token embedded in an APK can be extracted; a public release should use a backend credential proxy.

## Legal and source policy

Only integrate sources and download content where the user is authorized and the provider permits it. Do not bypass DRM, paywalls, authentication or download restrictions.
