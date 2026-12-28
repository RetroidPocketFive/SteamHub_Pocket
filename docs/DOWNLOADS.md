# Downloads (0.3.0, not yet built or tested)

- Media3 DownloadManager in a foreground service, one cache per volume.
- Internal storage or the SD card's app folder. This replaces the earlier folder-picker (SAF)
  and WorkManager plan, because Media3's cache needs a normal file path.
- Wi-Fi (unmetered) only by default; 1 to 5 simultaneous downloads, default 3.
- Files play inside the app and are removed on uninstall. No DRM or live streams.
- Android 15 limits this service type to about 6 hours a day.

## Test on the Retroid Pocket 5
1. Settings > Play test video, press Y, save to internal storage, then SD.
2. Play both from Downloads in airplane mode.
3. Pause, resume, delete. Reach each button with the D-pad.
4. Remove and reinsert the card with the app open.
