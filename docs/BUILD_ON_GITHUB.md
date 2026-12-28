# Build the APK on GitHub

1. In repository Settings → Secrets and variables → Actions, configure the repository secret `TMDB_READ_ACCESS_TOKEN` with the TMDB v4 Read Access Token. A repository variable with the same name is also supported.
2. Push changes to `feature/0.4.3` to build the isolated 0.4.3 test APK. Pushes to `main` and pull requests targeting `main` are also supported.
3. Open Actions and select the latest **Android debug APK** run for the feature branch.
4. Download the `StreamHubPocket-debug-apk` artifact from a successful run.

The workflow runs unit tests before assembling the debug APK. For local development, add `TMDB_READ_ACCESS_TOKEN=your_v4_read_access_token` to an untracked project-root `local.properties` file. Never commit credentials.

TMDB v4 Read Access Tokens are sent in the HTTPS Authorization header using Bearer authentication. A token compiled into an Android APK can be extracted by anyone who obtains it; a public release that requires stronger credential protection should use a backend proxy.

Each run signs with a new debug key, so uninstall an older debug build before installing an APK signed by a different run.
