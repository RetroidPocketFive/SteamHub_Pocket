package com.streamhub.pocket.data.remote

import com.google.gson.annotations.SerializedName

data class TmdbMoviePageDto(
    val page: Int = 1,
    val results: List<TmdbMovieDto> = emptyList(),
    @SerializedName("total_pages") val totalPages: Int = 0,
    @SerializedName("total_results") val totalResults: Int = 0
)

data class TmdbMovieDto(
    val id: Int,
    val title: String? = null,
    val overview: String? = null,
    @SerializedName("poster_path") val posterPath: String? = null,
    @SerializedName("backdrop_path") val backdropPath: String? = null,
    @SerializedName("release_date") val releaseDate: String? = null,
    @SerializedName("vote_average") val voteAverage: Double? = null,
    @SerializedName("original_language") val originalLanguage: String? = null
) {
    fun posterUrl(): String? = posterPath?.let {
        "https://image.tmdb.org/t/p/w500$it"
    }

    fun backdropUrl(): String? = backdropPath?.let {
        "https://image.tmdb.org/t/p/w1280$it"
    }
}

data class TmdbExternalIdsDto(
    @SerializedName("imdb_id") val imdbId: String? = null
)
