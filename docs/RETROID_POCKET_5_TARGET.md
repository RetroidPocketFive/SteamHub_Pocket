# Retroid Pocket 5 target profile

StreamHub Pocket is being designed first for the Retroid Pocket 5.

## Hardware baseline

Retroid's product listing specifies an Android 13 device with a 5.5-inch 1920x1080 60 Hz AMOLED display, Snapdragon 865-class CPU, Adreno 650 GPU, Wi-Fi 6, Bluetooth 5.1, 128 GB internal storage and a TF/microSD expansion slot. It has built-in D-pad, dual analog sticks, ABXY buttons, shoulder buttons and analog triggers.

Source: [Retroid Pocket 5 official product listing](https://www.goretroid.com/collections/frontpage/products/retroid-pocket-5-handheld).

## UX priorities

- Landscape-first 16:9 presentation.
- Controller-first navigation; touchscreen remains supported.
- Every interactive screen must expose a clear initial focus target.
- D-pad and left stick move focus predictably through controls.
- A / Enter activates the focused item; B / Escape navigates back where appropriate.
- Focus indication must be visually obvious on poster cards, tabs, dialogs and settings.
- Avoid hover-only interactions and tiny touch targets.
- Use overscan-safe spacing and readable text on a 5.5-inch display.
- Playback controls must be reachable by gamepad and touch.

## Input implementation notes

Use Android key and motion events / Compose focus APIs rather than assuming a specific vendor key layout. Validate the actual Retroid firmware's button mapping on hardware. Support common Android game-controller key codes and provide an input test screen before finalizing custom mappings.

## Performance and media

- Prefer hardware-accelerated Media3 playback where supported by the stream and device decoder.
- Keep poster artwork appropriately sized and use image caching.
- Avoid decoding full-resolution artwork for small poster tiles.
- Test H.264 / HEVC and audio compatibility on the actual device; do not promise codec support solely from chipset specifications.
- Downloads must respect source permissions, DRM and service terms.

## Storage

The TF/microSD slot is a target requirement. Use Android's Storage Access Framework for user-selected removable-storage locations rather than hard-coded filesystem paths. Confirm the selected document tree remains writable before a download begins.

## Acceptance checks

1. App launches in landscape on the Retroid Pocket 5.
2. All primary navigation can be completed without touch.
3. Focus is always visible and never gets trapped.
4. Back navigation behaves consistently.
5. Playback controls work with physical buttons and touchscreen.
6. SD-card folder selection and write access are verified on device.
7. UI remains usable at the device's 1920x1080 output resolution and when Android display scaling changes.
