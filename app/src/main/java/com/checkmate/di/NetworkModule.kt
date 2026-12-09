package com.checkmate.di

import com.checkmate.BuildConfig
import com.checkmate.config.GeminiConfig
import com.checkmate.data.remote.ApiKeyInterceptor
import com.checkmate.data.remote.GeminiApi
import com.checkmate.data.remote.GeminiJson
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {

    @Provides
    @Singleton
    fun provideGeminiConfig(): GeminiConfig = GeminiConfig.fromBuildConfig()

    @Provides
    @Singleton
    fun provideJson(): Json = GeminiJson

    @Provides
    @Singleton
    fun provideOkHttpClient(config: GeminiConfig): OkHttpClient =
        OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(40, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            // Hard cap per call (a receipt normally takes 3-12 s). With the fallback attempt,
            // the user waits at most ~90 s before seeing an error.
            .callTimeout(45, TimeUnit.SECONDS)
            .addInterceptor(ApiKeyInterceptor { config.apiKey })
            .apply {
                if (BuildConfig.DEBUG) {
                    addInterceptor(
                        HttpLoggingInterceptor().apply {
                            level = HttpLoggingInterceptor.Level.HEADERS // never log image bodies
                            redactHeader(GeminiApi.API_KEY_HEADER) // never log the key
                        },
                    )
                }
            }
            .build()

    @Provides
    @Singleton
    fun provideGeminiApi(client: OkHttpClient, json: Json): GeminiApi =
        Retrofit.Builder()
            .baseUrl(GeminiApi.BASE_URL)
            .client(client)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(GeminiApi::class.java)
}
