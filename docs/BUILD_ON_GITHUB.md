# Build the APK on GitHub

1. In the repository's Settings → Secrets and variables → Actions, add a repository secret named `TMDB_API_KEY` containing your 32-character TMDB API Key (v3).
2. Push the project, including the `.github` folder, to the development branch.
3. Open Actions and wait for the Android debug APK / Build debug APK workflows.
4. Download the `StreamHubPocket-debug` artifact from the completed run and install the APK.

The CI workflows run unit tests before assembling the debug APK. For local development,
add `TMDB_API_KEY=your_32_character_v3_key` to an untracked project-root
`local.properties` file. Do not commit credentials.

TMDB v3 authenticates requests using the `api_key` query parameter over HTTPS. A key
compiled into an Android APK can be extracted by anyone who obtains it; a public release
that requires stronger credential protection should use a backend proxy.

Each run signs with a new debug key, so uninstall an older debug build before installing
an APK signed by a different run.
