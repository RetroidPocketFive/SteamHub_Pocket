package com.streamhub.pocket.data.remote

import com.streamhub.pocket.BuildConfig
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory

object TmdbClient {
    private const val BASE_URL = "https://api.themoviedb.org/3/"

    val api: TmdbApi by lazy {
        val apiKey = BuildConfig.TMDB_API_KEY
        require(apiKey.isNotBlank()) {
            "TMDB is not configured. Add TMDB_API_KEY to your local.properties file."
        }

        val httpClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val url = chain.request().url.newBuilder()
                    .setQueryParameter("api_key", apiKey)
                    .build()
                val request = chain.request().newBuilder()
                    .url(url)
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
