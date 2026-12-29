package com.streamhub.pocket.data.repository

import com.streamhub.pocket.data.remote.TmdbApi
import com.streamhub.pocket.data.remote.TmdbClient
import com.streamhub.pocket.data.remote.TmdbMovieDto
import retrofit2.HttpException

/**
 * Keeps UI code independent from Retrofit and TMDB response details.
 */
class TmdbRepository(
    private val api: TmdbApi = TmdbClient.api
) {
    suspend fun popularMovies(
        page: Int = 1,
        language: String = "en-US"
    ): Result<List<TmdbMovieDto>> = runCatching {
        api.getPopularMovies(language = language, page = page).results
    }

    suspend fun searchMovies(
        query: String,
        page: Int = 1,
        language: String = "en-US"
    ): Result<List<TmdbMovieDto>> {
        if (query.isBlank()) return Result.success(emptyList())

        return runCatching {
            api.searchMovies(
                query = query.trim(),
                language = language,
                page = page
            ).results
        }
    }

    suspend fun movieImdbId(movieId: Int): Result<String?> = runCatching {
        api.getMovieExternalIds(movieId).imdbId?.takeIf { it.startsWith("tt") }
    }
}

/** Converts API failures into actionable messages for the discovery screens. */
fun tmdbErrorMessage(error: Throwable): String {
    val httpError = error as? HttpException
    return when (httpError?.code()) {
        401 -> "TMDB authentication failed (HTTP 401). Check that TMDB_READ_ACCESS_TOKEN is the valid v4 Read Access Token, then rebuild the app."
        403 -> "TMDB denied access (HTTP 403). Check the token permissions and account status."
        429 -> "TMDB rate limit reached. Wait a moment and try again."
        else -> error.message ?: "TMDB request failed. Check your internet connection and read access token."
    }
}
