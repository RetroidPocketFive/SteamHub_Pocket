# Build the APK on GitHub

1. Push the project, including the `.github` folder, to the development branch.
2. Open Actions and wait for the Android debug APK / Build debug APK workflows.
3. Download the `StreamHubPocket-debug` artifact from the completed run and install the APK.

The CI workflows run unit tests before assembling the debug APK. Keep
`TMDB_READ_ACCESS_TOKEN` out of public build secrets: values compiled into an APK can be
extracted by anyone who obtains it. For local development, use an untracked
`local.properties` file and do not commit credentials.

Each run signs with a new debug key, so uninstall an older debug build before installing
an APK signed by a different run.
