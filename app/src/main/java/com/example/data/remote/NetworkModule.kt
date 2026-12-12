package com.example.data.remote

import com.example.Config
import com.example.data.model.ApiErrorBody
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.HttpException
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.io.IOException
import java.util.concurrent.TimeUnit

class TokenHolder {
    @Volatile
    var token: String? = null
}

class ApiException(
    val code: String,
    override val message: String,
    val httpStatus: Int = 0
) : Exception(message)

object NetworkModule {
    val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    fun createOkHttpClient(tokenHolder: TokenHolder): OkHttpClient {
        val authInterceptor = Interceptor { chain ->
            val original = chain.request()
            val token = tokenHolder.token
            val request = if (!token.isNullOrBlank()) {
                original.newBuilder()
                    .header("Authorization", "Bearer $token")
                    .build()
            } else {
                original
            }
            chain.proceed(request)
        }

        val logging = HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.BASIC
        }

        return OkHttpClient.Builder()
            .addInterceptor(authInterceptor)
            .addInterceptor(logging)
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .build()
    }

    fun createApiService(okHttpClient: OkHttpClient): WaApiService {
        return Retrofit.Builder()
            .baseUrl(Config.apiBaseUrl())
            .client(okHttpClient)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(WaApiService::class.java)
    }

    fun parseException(throwable: Throwable): ApiException {
        if (throwable is ApiException) return throwable
        if (throwable is HttpException) {
            val raw = runCatching { throwable.response()?.errorBody()?.string() }.getOrNull()
            if (!raw.isNullOrBlank()) {
                val parsed = runCatching {
                    moshi.adapter(ApiErrorBody::class.java).fromJson(raw)
                }.getOrNull()
                val err = parsed?.error
                if (err != null) {
                    return ApiException(
                        code = err.code ?: "HTTP_${throwable.code()}",
                        message = err.message ?: throwable.message(),
                        httpStatus = throwable.code()
                    )
                }
            }
            return ApiException(
                code = when (throwable.code()) {
                    401 -> "UNAUTHORIZED"
                    403 -> "FORBIDDEN"
                    404 -> "NOT_FOUND"
                    else -> "HTTP_${throwable.code()}"
                },
                message = throwable.message(),
                httpStatus = throwable.code()
            )
        }
        if (throwable is IOException) {
            return ApiException(
                code = "NETWORK_ERROR",
                message = throwable.message ?: "Network error"
            )
        }
        return ApiException(
            code = "UNKNOWN",
            message = throwable.message ?: "Unexpected error"
        )
    }
}
