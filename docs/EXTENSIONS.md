# StreamHub Pocket extensions

StreamHub Pocket 0.4.4 adds an Extensions screen with separate manifest installers for:

- **Stremio add-ons** — validates the add-on ID, name, declared resources, supported types and catalogue count.
- **StreamHub plugins** — validates the plugin name/version and scraper declarations, validates each provider filename as a safe relative path, and verifies that the provider source can be retrieved over HTTPS from the manifest's own origin. Provider source is size-limited and is not executed.

Installed manifest metadata and enabled/disabled state are stored locally on the device. Entries can be checked for manifest updates or uninstalled.

## Current compatibility boundary

This release provides manifest installation and management, not full runtime compatibility. Stremio catalogue/meta/stream requests are not yet wired into the movie discovery and playback pipeline. StreamHub plugin JavaScript is deliberately not evaluated; a sandboxed plugin runtime and a normalized provider-result adapter are still required before plugin scrapers can supply playback sources. Installing a manifest must not be presented as proof that its streams are playable.

The \`Retriod_Plugin\` repository is an external plugin source. StreamHub Pocket reads its published manifest and provider file when a user installs that URL; it does not modify that repository.
