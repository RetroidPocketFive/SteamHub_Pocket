# VLC playback engine test

This branch adds an optional LibVLC playback path for device testing. It does not replace Media3.

## Build verification\n\nThe CI workflow runs the Android debug build and unit tests for this pull request. The generated APK should be treated as a device-test build, not a release build.\n\n## How to test

1. Install the debug APK built from this branch on the Retroid Pocket 5.
2. Open a movie or series stream from Sources, or use Settings > Play test video.
3. Start playback with the normal Media3 player.
4. Select **Try VLC engine** in the upper-left corner.
5. Compare playback, video rendering, audio, seeking and stability.
6. Select **Switch to Media3** to return to the existing player.

The VLC test player currently includes:
- LibVLC 3.7.8 Android engine.
- Hardware-decoding request with software fallback.
- VLC network buffering.
- Provider request headers where the VLC HTTP access module supports them.
- General VLC codec and streaming-protocol support, including formats beyond Media3's built-in set.
- Play/pause, seek, playback speed and Retroid A/B/L2/R2 controls.
- Texture-backed video output to avoid forcing a SurfaceView overlay over the app UI.

## Current limitations

- VLC is an experimental online-stream player only. Offline downloads continue to use Media3.
- VLC's audio/subtitle track picker, aspect-ratio controls, audio passthrough and renderer/casting controls are not yet wired into StreamHub's UI.
- VLC's network protocol/codec support varies by stream, Android ABI and device decoder.
- The A/B switch resets the player when changing engines; playback position is not transferred.
- The LibVLC Android AAR is large (approximately 88 MB as published); APK size and install time must be measured on the actual build.

## Licensing and distribution

The Android LibVLC engine is published under LGPL 2.1. Before distributing a release build, review the exact dependency's licence and notices, provide required licence/source relinking information, and ensure the packaged native libraries and notices comply. The VLC Android application itself has different GPL obligations; this project uses the LibVLC library rather than copying the VLC app.

## Device test checklist

- [ ] MP4/H.264 progressive stream
- [ ] HLS stream
- [ ] DASH stream (where supported by the VLC build)
- [ ] RTSP stream
- [ ] MKV/HEVC file or stream
- [ ] Provider requiring User-Agent or Referer
- [ ] Provider requiring a custom HTTP header
- [ ] Audio track selection and language
- [ ] Embedded and external subtitles
- [ ] Hardware decode stability and thermal behaviour
- [ ] Retroid controller play/pause and seeking
- [ ] Return to Media3 after a failed VLC stream
- [ ] Compare APK size and app startup time
