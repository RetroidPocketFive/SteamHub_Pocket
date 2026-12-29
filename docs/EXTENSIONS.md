# StreamHub Pocket extensions

StreamHub Pocket 0.4.4 adds an Extensions screen with separate manifest installers for:

- **Stremio add-ons** — validates the add-on ID, name, declared resources, supported types and catalogue count.
- **StreamHub plugins** — validates the plugin name/version and scraper declarations, validates each provider filename as a safe relative path, and verifies that the provider source can be retrieved over HTTPS from the manifest's own origin. Provider source is size-limited and is not executed.

Installed manifest metadata and enabled/disabled state are stored locally on the device. Entries can be checked for manifest updates or uninstalled.

## Current compatibility boundary

This release provides manifest installation plus limited provider runtimes. Stremio catalogue and stream JSON requests are available from each installed add-on card: enter a media type and catalog ID, load catalog entries, request streams for an entry, and play direct HTTP(S) URLs in the native player. The Internet Archive provider declared by Retriod_Plugin has a native, constrained implementation: from a movie's details screen, run Check Internet Archive to see whether a title/year match was found, whether it passed the provider's Public Domain/Creative Commons eligibility check, and whether compatible media files were returned. Eligible direct files can be sent to the native player. Arbitrary downloaded plugin JavaScript is still deliberately not evaluated; other plugin scrapers require a sandboxed runtime and normalized provider-result adapter. The player reports connection, ready, playing, and playback-error states. Stremio add-ons that require extra catalog arguments, external-only links, torrent/hash-only streams, or provider-specific authentication may not work through this initial runtime. Installing a manifest must not be presented as proof that its streams are playable.

The \`Retriod_Plugin\` repository is an external plugin source. StreamHub Pocket reads its published manifest and provider file when a user installs that URL; it does not modify that repository.
