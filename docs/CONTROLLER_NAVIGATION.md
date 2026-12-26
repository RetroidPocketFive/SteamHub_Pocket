# Controller navigation

## Current implementation

- The Home tab receives initial keyboard/controller focus when the home screen opens.
- Navigation tabs are Material 3 buttons and participate in Compose focus traversal.
- Directional navigation is delegated to Android/Compose focus search.
- Touch interaction remains available.
- The app does not hard-code Xbox or Retro face-button labels or positions.

## Retroid Pocket 5 validation checklist

Test on the device in both system controller layouts:

1. Open StreamHub Pocket and confirm Home is visibly focused.
2. Use the D-pad to move across Home, Search, Sources and Settings.
3. Press the system-mapped confirm button to open the focused section.
4. Use the system-mapped Back button to return or leave the section.
5. Repeat with the other Retroid controller layout selected.
6. Repeat with touchscreen input.

## Current limitations

- Search, Sources and Settings are placeholder screens.
- Content tiles are informational and are not yet selectable.
- Analog-stick focus navigation and long-press behavior have not been verified on hardware.
- No Retroid Pocket 5 build or input test has been run yet.

The active Retroid system mapping remains the source of truth. Avoid adding a second app-level A/B swap unless device testing reveals a concrete compatibility issue.
