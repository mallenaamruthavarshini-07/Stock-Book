package com.example.data.remote

import com.example.domain.InventoryMath
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.util.concurrent.TimeUnit

object ApiClientFactory {

    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    fun create(
        baseUrl: String,
        accessTokenProvider: () -> String?,
        deviceId: String
    ): FastApiService? {
        val normalized = baseUrl.trim().trimEnd('/')
        if (normalized.isEmpty()) return null
        if (!InventoryMath.isValidServerUrl(normalized)) return null
        val finalUrl = if (normalized.endsWith("/")) normalized else "$normalized/"

        val logging = HttpLoggingInterceptor().apply {
            // Never log Authorization headers or token bodies
            level = HttpLoggingInterceptor.Level.BASIC
            redactHeader("Authorization")
        }

        val client = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .writeTimeout(25, TimeUnit.SECONDS)
            .addInterceptor { chain ->
                val reqBuilder = chain.request().newBuilder()
                    .header("X-Device-Id", deviceId)
                    .header("Accept", "application/json")
                val token = accessTokenProvider()
                if (!token.isNullOrBlank()) {
                    reqBuilder.header("Authorization", "Bearer $token")
                }
                chain.proceed(reqBuilder.build())
            }
            .addInterceptor(logging)
            .build()

        return runCatching {
            Retrofit.Builder()
                .baseUrl(finalUrl)
                .client(client)
                .addConverterFactory(MoshiConverterFactory.create(moshi))
                .build()
                .create(FastApiService::class.java)
        }.getOrNull()
    }
}
