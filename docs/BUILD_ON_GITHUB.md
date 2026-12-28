# Build the APK on GitHub

1. Push the project, including the `.github` folder.
2. Open the Actions tab and wait for "Build debug APK".
3. Download the `StreamHubPocket-debug` file from the finished run and install the APK.

No TMDB token is used in this build, so Home and Search show a setup message. This is deliberate:
a token built into an APK can be extracted by anyone who downloads it.
Each run signs with a new debug key, so uninstall the old build before installing a new one.
