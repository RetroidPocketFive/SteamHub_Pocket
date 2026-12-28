package com.streamhub.pocket.data.remote

import com.streamhub.pocket.BuildConfig
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory

object TmdbClient {
    private const val BASE_URL = "https://api.themoviedb.org/3/"

    val api: TmdbApi by lazy {
        val readAccessToken = BuildConfig.TMDB_READ_ACCESS_TOKEN
        require(readAccessToken.isNotBlank()) {
            "TMDB is not configured. Add TMDB_READ_ACCESS_TOKEN to your local.properties file."
        }

        val httpClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val request = chain.request().newBuilder()
                    .header("Authorization", "Bearer $readAccessToken")
                    .header("accept", "application/json")
                    .build()
                chain.proceed(request)
            }
            .build()

        Retrofit.Builder()
            .baseUrl(BASE_URL)
            .client(httpClient)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(TmdbApi::class.java)
    }
}
