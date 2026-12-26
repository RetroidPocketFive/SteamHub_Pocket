package com.streamhub.pocket.data.repository

import com.streamhub.pocket.data.remote.TmdbApi
import com.streamhub.pocket.data.remote.TmdbClient
import com.streamhub.pocket.data.remote.TmdbMovieDto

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
}
