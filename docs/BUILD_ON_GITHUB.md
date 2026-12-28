# Build the APK on GitHub

1. In the repository's Settings → Secrets and variables → Actions, add a repository secret named `TMDB_READ_ACCESS_TOKEN` containing your TMDB API Read Access Token (v4). A repository variable with the same name is also supported.
2. Push the project, including the `.github` folder, to the development branch.
3. Open Actions and wait for the Android debug APK / Build debug APK workflows.
4. Download the `StreamHubPocket-debug` artifact from the completed run and install the APK.

The CI workflows run unit tests before assembling the debug APK. For local development,
add `TMDB_READ_ACCESS_TOKEN=your_v4_read_access_token` to an untracked project-root
`local.properties` file. Do not commit credentials.

TMDB v4 Read Access Tokens are sent in the HTTPS Authorization header using Bearer
authentication. A token compiled into an Android APK can be extracted by anyone who
obtains it; a public release that requires stronger credential protection should use
a backend proxy.

Each run signs with a new debug key, so uninstall an older debug build before installing
an APK signed by a different run.
