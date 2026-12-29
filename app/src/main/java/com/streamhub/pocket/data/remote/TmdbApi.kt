package com.streamhub.pocket.data.remote

import retrofit2.http.GET
import retrofit2.http.Query

/**
 * Read-only endpoints used by StreamHub Pocket's discovery experience.
 * Authentication is added by the OkHttp interceptor in TmdbClient.
 */
interface TmdbApi {
    @GET("movie/popular")
    suspend fun getPopularMovies(
        @Query("language") language: String = "en-US",
        @Query("page") page: Int = 1
    ): TmdbMoviePageDto

    @GET("search/movie")
    suspend fun searchMovies(
        @Query("query") query: String,
        @Query("include_adult") includeAdult: Boolean = false,
        @Query("language") language: String = "en-US",
        @Query("page") page: Int = 1
    ): TmdbMoviePageDto
    @GET("movie/{movie_id}/external_ids")
    suspend fun getMovieExternalIds(
        @retrofit2.http.Path("movie_id") movieId: Int
    ): TmdbExternalIdsDto
}
