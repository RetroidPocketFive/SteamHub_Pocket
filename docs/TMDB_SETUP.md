# TMDB setup

StreamHub Pocket uses TMDB for movie and TV metadata. This first integration increment adds the read-only popular-movies and movie-search API layer.

## Configure a local development token

1. Create or sign in to a TMDB account.
2. Open your account settings and request API access.
3. Copy the **API Read Access Token** (the long Bearer token, not the shorter v3 API key).
4. In the project root, create or edit `local.properties`.
5. Add this line:

```properties
TMDB_READ_ACCESS_TOKEN=your_api_read_access_token
```

6. Sync Gradle and build the app.

Do not commit `local.properties`, the token, screenshots containing it, or generated secrets.

## Important credential note

A token placed in an Android app's BuildConfig is embedded in the built application and can be extracted from an APK. Keeping it in local.properties prevents accidental source-control disclosure, but it does **not** make it secret in a distributed app.

For a public release, use a small backend/proxy that stores the TMDB credential server-side, applies rate limits, and exposes only the metadata operations the app needs. Do not put a private TMDB Read Access Token in a publicly distributed APK.

## Current API coverage

- Popular movies: `GET /3/movie/popular`
- Movie search: `GET /3/search/movie`
- Poster and backdrop URL helpers for the standard TMDB image CDN.

The current implementation uses English-US metadata by default. Language selection, TV endpoints, image configuration retrieval, caching, loading/error UI and attribution UI are planned follow-up work.

## Attribution

The app must prominently display the TMDB-required notice:

"This product uses the TMDB API but is not endorsed or certified by TMDB."

Place the notice in an About or Credits section, and follow TMDB's current logo and attribution guidance before release.
