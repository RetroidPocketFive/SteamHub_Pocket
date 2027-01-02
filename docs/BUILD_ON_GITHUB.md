# Build the APK on GitHub

1. In repository Settings → Secrets and variables → Actions, configure the repository secret `TMDB_READ_ACCESS_TOKEN` with the TMDB v4 Read Access Token. A repository variable with the same name is also supported.
2. Optionally add `STREAMHUB_DEFAULT_ADDONS` as a repository secret (or variable) to preload your personal Stremio add-ons. Put one HTTPS add-on base URL or `/manifest.json` URL on each line. Do not include passwords or other credentials in these URLs.
3. Push changes to `feature/0.4.3` to build the isolated 0.4.3 test APK. Pushes to `main` and pull requests targeting `main` are also supported.
4. Open Actions and select the latest **Android debug APK** run for the feature branch.
5. Download the `StreamHub_Pocket_v<version>_build<run-number>` artifact from a successful run. The APK inside is named `StreamHub_Pocket_v<version>_#<run-number>.apk`.

The workflow runs unit tests before assembling the debug APK. For local development, add `TMDB_READ_ACCESS_TOKEN=your_v4_read_access_token` and optionally `STREAMHUB_DEFAULT_ADDONS=https://addon-one.example\\nhttps://addon-two.example` to an untracked project-root `local.properties` file. Never commit credentials or private configuration.

The default add-on list is applied to the device's Sources list once per URL. Users can still disable or remove an installed source. Adding new URLs to the build configuration adds those new URLs on the next app launch; removing a URL from the build configuration does not automatically remove an already-installed source.

TMDB v4 Read Access Tokens and add-on URLs compiled into an Android APK can be extracted by anyone who obtains it. GitHub Secrets protect values from being committed to the repository; they do not make values embedded in an APK confidential. Do not put passwords, private API keys, or sensitive account tokens in `STREAMHUB_DEFAULT_ADDONS`. Use a backend proxy or account-based authentication for genuinely private credentials.

Each run signs with a new debug key, so uninstall an older debug build before installing an APK signed by a different run.
